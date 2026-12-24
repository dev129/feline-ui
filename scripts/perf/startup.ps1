# Startup probe (CI only): starts the app the way Windows does at logon (its logon scheduled task)
# and measures when the first and last shell windows appear, when the cat appears, and how much
# CPU time and disk reading the app's processes cost in the first -Seconds.
param([Parameter(Mandatory)][string]$TaskLike, [Parameter(Mandatory)][string]$OutFile, [string]$Label = 'startup', [int]$Seconds = 60, [string]$Exe)
Add-Type -TypeDefinition @'
using System; using System.Collections.Generic; using System.Runtime.InteropServices;
public static class Wins {
  delegate bool EnumProc(IntPtr h, IntPtr l);
  [DllImport("user32.dll")] static extern bool EnumWindows(EnumProc f, IntPtr l);
  [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
  [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr h);
  public static int Count(HashSet<uint> pids) { int n = 0; EnumWindows((h, l) => { uint p; GetWindowThreadProcessId(h, out p); if (pids.Contains(p) && IsWindowVisible(h)) n++; return true; }, IntPtr.Zero); return n; }
}
'@
$task = Get-ScheduledTask | Where-Object { $_.TaskName -like $TaskLike } | Select-Object -First 1
if ($task) { Write-Host "logon task: $($task.TaskPath)$($task.TaskName) -> $($task.Actions.Execute) $($task.Actions.Arguments)" }
elseif ($Exe) { Write-Host "no logon task like $TaskLike, starting $Exe directly" }
else { throw "no logon task like $TaskLike" }
$names = 'feline-ui', 'seelen-ui', 'slu-service', 'CatPet', 'feline-cat'
function Tree {
  $ps = Get-CimInstance Win32_Process -Property ProcessId,ParentProcessId,Name,KernelModeTime,UserModeTime,ReadTransferCount
  $roots = @($ps | Where-Object { $names -contains [IO.Path]::GetFileNameWithoutExtension($_.Name) })
  $set = @{}; foreach ($r in $roots) { $set[[int]$r.ProcessId] = $r }
  do { $added = $false; foreach ($x in $ps) { if (-not $set[[int]$x.ProcessId] -and $set[[int]$x.ParentProcessId]) { $set[[int]$x.ProcessId] = $x; $added = $true } } } while ($added)
  $set.Values
}
$before = @(Tree)
if ($before.Count) { Write-Host "already running before start: $(($before | ForEach-Object Name) -join ', ')" }
$sw = [Diagnostics.Stopwatch]::StartNew()
if ($task) { Start-ScheduledTask -TaskPath $task.TaskPath -TaskName $task.TaskName } else { Start-Process $Exe }
$firstWin = $null; $catWin = $null; $lastChange = 0; $prevCount = 0; $maxWin = 0; $maxProcs = 0; $cpu = 0; $read = 0
while ($sw.Elapsed.TotalSeconds -lt $Seconds) {
  Start-Sleep -Milliseconds 200
  $t = [math]::Round($sw.Elapsed.TotalSeconds, 1)
  $tree = @(Tree)
  $maxProcs = [math]::Max($maxProcs, $tree.Count)
  $shellPids = New-Object 'System.Collections.Generic.HashSet[uint32]'; $catPids = New-Object 'System.Collections.Generic.HashSet[uint32]'
  foreach ($p in $tree) { if ($p.Name -match '^(feline-ui|seelen-ui)\.exe$') { [void]$shellPids.Add([uint32]$p.ProcessId) } elseif ($p.Name -match '^(CatPet|feline-cat)\.exe$') { [void]$catPids.Add([uint32]$p.ProcessId) } }
  $n = if ($shellPids.Count) { [Wins]::Count($shellPids) } else { 0 }
  if ($n -gt 0 -and -not $firstWin) { $firstWin = $t }
  if ($n -ne $prevCount) { $lastChange = $t; $prevCount = $n }
  $maxWin = [math]::Max($maxWin, $n)
  if (-not $catWin -and $catPids.Count -and [Wins]::Count($catPids) -gt 0) { $catWin = $t }
  $cpu = ($tree | ForEach-Object { [double]$_.KernelModeTime + [double]$_.UserModeTime } | Measure-Object -Sum).Sum / 1e7
  $read = ($tree | ForEach-Object { [double]$_.ReadTransferCount } | Measure-Object -Sum).Sum / 1MB
}
$res = [ordered]@{
  label = $Label; runningBefore = $before.Count; via = if ($task) { 'logon task' } else { 'exe' }; firstShellWindowSec = $firstWin; allShellWindowsSec = if ($firstWin) { $lastChange } else { $null }
  shellWindows = $maxWin; catWindowSec = $catWin; processes = $maxProcs
  cpuSecondsFirstWindow = [math]::Round($cpu, 1); diskReadMB = [math]::Round($read, 1); windowSec = $Seconds
}
$res | ConvertTo-Json | Set-Content $OutFile -Encoding utf8
Write-Host ($res | ConvertTo-Json -Compress)
