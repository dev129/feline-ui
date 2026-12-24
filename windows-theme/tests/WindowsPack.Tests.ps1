# Runs on a throw-away Windows VM (GitHub windows runner, admin). Proves that every Explorer and
# sign-in change is applied and then undone EXACTLY (registry values, desktop.ini bytes, attributes,
# account pictures). Exit 0 = all checks passed.
$ErrorActionPreference = 'Continue'
$pack = Join-Path (Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)) 'Feline.ps1'
$fails = 0
function Check($ok, $what) { if ($ok) { Write-Host "PASS $what" } else { Write-Host "FAIL $what"; $script:fails++ } }
function Run($m, $a, $extra) {
    $a2 = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $pack, '-Module', $m, '-Action', $a) + $extra
    $p = Start-Process powershell.exe -ArgumentList $a2 -Wait -PassThru -NoNewWindow
    return $p.ExitCode
}
$regs = @(
  'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Explorer\Shell Icons',
  'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Explorer\DriveIcons',
  'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\PersonalizationCSP',
  'HKLM:\SOFTWARE\Policies\Microsoft\Windows\System',
  'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Policies\System')
$folders = @([Environment]::GetFolderPath('Desktop'), [Environment]::GetFolderPath('MyDocuments'), [Environment]::GetFolderPath('MyPictures'),
             [Environment]::GetFolderPath('MyMusic'), [Environment]::GetFolderPath('MyVideos'),
             [Environment]::ExpandEnvironmentVariables((Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Explorer\User Shell Folders').'{374DE290-123F-4565-9164-39C4925E467B}'))
$pics = Join-Path $env:ProgramData 'Microsoft\User Account Pictures'
function Snapshot {
    $o = New-Object System.Text.StringBuilder
    foreach ($r in $regs) {
        if (Test-Path $r) {
            Get-ChildItem $r -Recurse -ErrorAction SilentlyContinue | ForEach-Object { [void]$o.AppendLine("K " + $_.Name) }
            foreach ($k in @(Get-Item $r) + @(Get-ChildItem $r -Recurse -ErrorAction SilentlyContinue)) {
                foreach ($n in $k.GetValueNames()) { [void]$o.AppendLine("V $($k.Name)|$n|$($k.GetValueKind($n))|$($k.GetValue($n, $null, 'DoNotExpandEnvironmentNames'))") }
            }
        } else { [void]$o.AppendLine("MISSING $r") }
    }
    foreach ($f in $folders) {
        [void]$o.AppendLine("F $f $([int](Get-Item $f -Force).Attributes)")
        $ini = Join-Path $f 'desktop.ini'
        if (Test-Path $ini) { [void]$o.AppendLine("I $ini $((Get-FileHash $ini).Hash) $([int](Get-Item $ini -Force).Attributes)") } else { [void]$o.AppendLine("I $ini none") }
    }
    Get-ChildItem $pics -File -ErrorAction SilentlyContinue | ForEach-Object { [void]$o.AppendLine("P $($_.Name) $((Get-FileHash $_.FullName).Hash)") }
    # registry enumeration order can change after a value is deleted and re-added, so compare sorted lines
    (($o.ToString() -split "`r?`n") | Where-Object { $_ } | Sort-Object -CaseSensitive) -join "`n"
}
function Show-SnapDiff($a, $b) {
    $la = @($a -split "`n"); $lb = @($b -split "`n")
    Write-Host "   lines before=$($la.Count) after=$($lb.Count) charsBefore=$($a.Length) charsAfter=$($b.Length)"
    $n = [Math]::Max($la.Count, $lb.Count); $shown = 0
    for ($i = 0; $i -lt $n -and $shown -lt 12; $i++) {
        $x = if ($i -lt $la.Count) { $la[$i] } else { '<none>' }; $y = if ($i -lt $lb.Count) { $lb[$i] } else { '<none>' }
        if ($x -cne $y) { Write-Host "   diff[$i] before: $x"; Write-Host "   diff[$i] after : $y"; $shown++ }
    }
}

$before = [string](Snapshot)
Write-Host "snapshot: $($before.Length) chars"

# ---- Explorer ----
Check ((Run 'Explorer' 'Apply' @()) -eq 0) 'Explorer apply exits 0'
$si = Get-ItemProperty 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Explorer\Shell Icons'
Check ($si.'3' -like '*folder.ico,0' -and $si.'4' -like '*folder-open.ico,0') 'Shell Icons 3/4 point to cat folder icons'
Check ((Get-ItemProperty 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Explorer\DriveIcons\C\DefaultIcon').'(default)' -like '*drive.ico,0') 'drive C: cat icon'
$docIni = Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'desktop.ini'
$txt = [IO.File]::ReadAllText($docIni)
Check ($txt -match 'IconResource=.*folder-documents\.ico,0') 'Documents desktop.ini has cat icon'
Check (Test-Path (Join-Path $env:ProgramData 'FelineUI\backup\explorer-machine.json')) 'machine backup written'
Check ((Run 'Explorer' 'Apply' @()) -eq 0) 'Explorer re-apply (idempotent)'
Check ((Run 'Explorer' 'Undo' @()) -eq 0) 'Explorer undo exits 0'
$after = [string](Snapshot)
Check ([string]::Equals($after, $before))  'Explorer undo restores everything exactly'
if (-not [string]::Equals($after, $before)) { Show-SnapDiff $before $after }

# ---- Sign-in ----
Check ((Run 'SignIn' 'Apply' @('-Greeting', '-AccountPicture')) -eq 0) 'Sign-in apply exits 0'
$csp = Get-ItemProperty 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\PersonalizationCSP'
Check ($csp.LockScreenImageStatus -eq 1 -and (Test-Path $csp.LockScreenImagePath)) 'lock/sign-in background set and image exists'
Check ((Get-ItemProperty 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Policies\System').legalnoticecaption -like 'Meow*') 'cat greeting set'
Check ((Get-FileHash (Join-Path $pics 'user.png')).Hash -ne (($before -split "`n" | Where-Object { $_ -like 'P user.png *' }) -replace '^P user.png ', '').Trim()) 'default account picture replaced'
Check ((Run 'SignIn' 'Apply' @()) -eq 0) 'Sign-in re-apply (idempotent)'
Check ((Run 'SignIn' 'Undo' @()) -eq 0) 'Sign-in undo exits 0'
$after2 = [string](Snapshot)
Check ([string]::Equals($after2, $before))  'Sign-in undo restores everything exactly'
if (-not [string]::Equals($after2, $before)) { Show-SnapDiff $before $after2 }

# ---- undo with nothing applied is harmless ----
Check ((Run 'Explorer' 'Undo' @('-Quiet')) -eq 0) 'Explorer undo with nothing applied'
Check ((Run 'SignIn' 'Undo' @('-Quiet')) -eq 0) 'Sign-in undo with nothing applied'
Check ([string]::Equals([string](Snapshot), $before)) 'still identical'

Write-Host $(if ($fails -eq 0) { 'WINDOWS PACK TESTS OK' } else { "WINDOWS PACK TESTS FAILED ($fails)" })
exit $fails
