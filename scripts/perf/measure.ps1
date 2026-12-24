# Feline UI performance probe (CI only). Samples every process for -Seconds, groups them by
# which app they belong to (shell, its WebView2 children, service, cat, DWM, other) and writes
# averages + peaks to <Out>\<Label>.json. CPU % = share of the whole machine (all cores).
param(
  [Parameter(Mandatory)][string]$Label,
  [int]$Seconds = 90,
  [int]$Every = 2,
  [Parameter(Mandatory)][string]$Out,
  [switch]$Bench
)
$ErrorActionPreference = 'Continue'
New-Item -ItemType Directory -Force $Out | Out-Null
$cores = [Environment]::ProcessorCount

function Group-Of($p, $byId) {
  $seen = @{}; $cur = $p; $hops = 0
  while ($cur -and $hops -lt 12 -and -not $seen[$cur.ProcessId]) {
    $seen[$cur.ProcessId] = $true
    switch -Regex ($cur.Name) {
      '^(feline-ui|seelen-ui)\.exe$' { if ($cur -eq $p) { return 'shell' } else { return 'shell-webview2' } }
      '^slu-service\.exe$'           { return 'service' }
      '^(CatPet|feline-cat)\.exe$'   { if ($cur -eq $p) { return 'cat' } else { return 'cat-webview2' } }
    }
    $cur = $byId[[int]$cur.ParentProcessId]; $hops++
  }
  switch -Regex ($p.Name) {
    '^dwm\.exe$' { return 'dwm' }
    '^(MsMpEng|MpDefenderCoreService|NisSrv)\.exe$' { return 'defender' }
    '^msedgewebview2\.exe$' { return 'webview2-unowned' }
  }
  return 'other'
}

function Snap {
  $ps = Get-CimInstance Win32_Process -Property ProcessId,ParentProcessId,Name,KernelModeTime,UserModeTime,PrivatePageCount,WorkingSetSize,HandleCount,ThreadCount
  $byId = @{}; foreach ($x in $ps) { $byId[[int]$x.ProcessId] = $x }
  $r = @{}
  foreach ($x in $ps) {
    $r[[int]$x.ProcessId] = [pscustomobject]@{
      Name = $x.Name; Group = (Group-Of $x $byId)
      Cpu = [double]$x.KernelModeTime + [double]$x.UserModeTime   # 100 ns units
      Priv = [double]$x.PrivatePageCount; Ws = [double]$x.WorkingSetSize
      Handles = [int]$x.HandleCount; Threads = [int]$x.ThreadCount
    }
  }
  $r
}

$gpuOk = $true
try { $null = Get-Counter '\GPU Engine(*)\Utilization Percentage' -ErrorAction Stop } catch { $gpuOk = $false }

$samples = @(); $tot = @(); $gpu = @(); $byName = @{}
$prev = Snap; $t0 = [Diagnostics.Stopwatch]::StartNew(); $last = 0.0
$benchJob = $null
if ($Bench) {
  # same fixed workload in every scenario: one thread hashing 64 MB buffers for ~the whole window
  $benchJob = Start-Job -ScriptBlock {
    $buf = New-Object byte[] (64MB); (New-Object Random 1).NextBytes($buf)
    $sw = [Diagnostics.Stopwatch]::StartNew(); $n = 0
    while ($sw.Elapsed.TotalSeconds -lt 40) { $null = [Security.Cryptography.SHA256]::HashData($buf); $n++ }
    $n / $sw.Elapsed.TotalSeconds
  }
}
while ($t0.Elapsed.TotalSeconds -lt $Seconds) {
  Start-Sleep -Seconds $Every
  $now = $t0.Elapsed.TotalSeconds; $dt = $now - $last; $last = $now
  $cur = Snap
  $g = @{}
  foreach ($id in $cur.Keys) {
    $c = $cur[$id]; $p = $prev[$id]
    $d = if ($p -and $p.Name -eq $c.Name) { [math]::Max(0, $c.Cpu - $p.Cpu) } else { 0 }
    $pct = $d / 1e7 / $dt / $cores * 100
    if (-not $g[$c.Group]) { $g[$c.Group] = [ordered]@{ cpu = 0.0; privMB = 0.0; wsMB = 0.0; handles = 0; threads = 0; procs = 0 } }
    $e = $g[$c.Group]; $e.cpu += $pct; $e.privMB += $c.Priv / 1MB; $e.wsMB += $c.Ws / 1MB
    $e.handles += $c.Handles; $e.threads += $c.Threads; $e.procs++
  }
  foreach ($k in @($g.Keys)) { $g[$k] = [pscustomobject]$g[$k] }
  $samples += ,$g
  foreach ($id in $cur.Keys) { $c = $cur[$id]; $p = $prev[$id]; if ($p -and $p.Name -eq $c.Name) { $byName[$c.Name] = [double]$byName[$c.Name] + [math]::Max(0, $c.Cpu - $p.Cpu) } }
  $prev = $cur
  try { $tot += (Get-Counter '\Processor(_Total)\% Processor Time' -ErrorAction Stop).CounterSamples[0].CookedValue } catch {}
  if ($gpuOk) { try { $gpu += ((Get-Counter '\GPU Engine(*)\Utilization Percentage' -ErrorAction Stop).CounterSamples | Measure-Object CookedValue -Sum).Sum } catch {} }
}

$groups = $samples | ForEach-Object { $_.Keys } | Sort-Object -Unique
$res = [ordered]@{ label = $Label; seconds = $Seconds; cores = $cores; samples = $samples.Count; groups = [ordered]@{} }
foreach ($k in $groups) {
  $vals = $samples | ForEach-Object { $_[$k] } | Where-Object { $_ }
  $res.groups[$k] = [ordered]@{
    cpuAvg   = [math]::Round(($vals | Measure-Object cpu -Average).Average, 2)
    cpuPeak  = [math]::Round(($vals | Measure-Object cpu -Maximum).Maximum, 2)
    privMB   = [math]::Round(($vals | Measure-Object privMB -Average).Average, 1)
    wsMB     = [math]::Round(($vals | Measure-Object wsMB -Average).Average, 1)
    handles  = ($vals | Measure-Object handles -Maximum).Maximum
    threads  = ($vals | Measure-Object threads -Maximum).Maximum
    procs    = ($vals | Measure-Object procs -Maximum).Maximum
  }
}
$res.totalCpuAvg = if ($tot) { [math]::Round(($tot | Measure-Object -Average).Average, 2) } else { $null }
$res.gpu = if ($gpuOk -and $gpu) { [math]::Round(($gpu | Measure-Object -Average).Average, 2) } else { 'no GPU counters (VM)' }
if ($benchJob) { $res.benchHashesPerSec = [math]::Round((Receive-Job $benchJob -Wait), 2); Remove-Job $benchJob }
# top processes by CPU over the whole window (% of machine) and by memory at the end
$res.topCpu = $byName.GetEnumerator() | Sort-Object Value -Descending | Select-Object -First 10 | ForEach-Object { [ordered]@{ name = $_.Key; cpuAvg = [math]::Round($_.Value / 1e7 / $last / $cores * 100, 2) } }
$res.topMem = $cur.Values | Sort-Object Priv -Descending | Select-Object -First 12 Name, Group, @{n='privMB';e={[math]::Round($_.Priv/1MB,1)}}, Handles
$res | ConvertTo-Json -Depth 6 | Set-Content (Join-Path $Out "$Label.json") -Encoding utf8
Write-Host "== $Label (total CPU avg $($res.totalCpuAvg)%) =="
foreach ($k in $res.groups.Keys) { $v = $res.groups[$k]; Write-Host ("{0,-18} cpu avg {1,6}%  peak {2,6}%  priv {3,7} MB  procs {4}" -f $k, $v.cpuAvg, $v.cpuPeak, $v.privMB, $v.procs) }
if ($res.benchHashesPerSec) { Write-Host "bench: $($res.benchHashesPerSec) hashes/s" }
Write-Host ("top cpu: " + (($res.topCpu | ForEach-Object { "$($_.name) $($_.cpuAvg)%" }) -join ', '))
