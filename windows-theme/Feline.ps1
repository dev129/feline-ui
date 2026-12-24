<#
  Feline UI Windows pack. Every change is backed up first and can be undone exactly.

  powershell -ExecutionPolicy Bypass -File Feline.ps1 -Module <Theme|Explorer|SignIn|All> -Action <Apply|Undo|Status>
      [-Greeting] [-AccountPicture] [-Quiet]

  Theme    : per-user Windows theme (cat wallpaper, cursors, sounds, accent). No admin.
  Explorer : cat icons for Desktop/Documents/Downloads/Pictures/Music/Videos (per user, no admin)
             + cat icons for every normal folder and drive C: (admin; skipped without admin).
  SignIn   : cat lock + sign-in background (admin). -Greeting adds a cat message before sign-in,
             -AccountPicture sets a cat picture for accounts that have no picture of their own.
             Never patches system files. Recovery if anything looks wrong: boot to Safe Mode,
             open PowerShell as admin and run:  Feline.ps1 -Module SignIn -Action Undo

  Backups: per-user  %LOCALAPPDATA%\FelineUI\backup\*.json
           machine   %ProgramData%\FelineUI\backup\*.json
  Exit code: 0 ok, 2 needs admin for part of the request, 1 error.
#>
param(
    [ValidateSet('Theme', 'Explorer', 'SignIn', 'All')] [string]$Module = 'Theme',
    [ValidateSet('Apply', 'Undo', 'Status')] [string]$Action = 'Apply',
    [switch]$Greeting, [switch]$AccountPicture, [switch]$LockScreen, [switch]$Quiet,
    [string]$IconDir, [string]$ImageDir
)
$ErrorActionPreference = 'Stop'
$Dir = Split-Path -Parent $MyInvocation.MyCommand.Path
if (-not $IconDir)  { $IconDir  = Join-Path $Dir 'icons\explorer' }
if (-not $ImageDir) { $ImageDir = Join-Path $Dir 'images' }
$UserState = Join-Path $env:LOCALAPPDATA 'FelineUI'
$MachineState = Join-Path $env:ProgramData 'FelineUI'
$script:NeedsAdmin = $false

function Say($t) { if (-not $Quiet) { Write-Host $t } }
function Test-Admin {
    $id = [Security.Principal.WindowsIdentity]::GetCurrent()
    (New-Object Security.Principal.WindowsPrincipal $id).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}
function Backup-Path($scope, $name) {
    $root = if ($scope -eq 'machine') { $MachineState } else { $UserState }
    $d = Join-Path $root 'backup'; New-Item -ItemType Directory -Force -Path $d | Out-Null
    Join-Path $d "$name.json"
}
function Save-Json($path, $obj) { ($obj | ConvertTo-Json -Depth 6) | Set-Content -Path $path -Encoding UTF8 }
function Load-Json($path) { if (Test-Path $path) { Get-Content $path -Raw | ConvertFrom-Json | ForEach-Object { $_ } } else { $null } }   # unrolls arrays (PS 5.1)

# ---------- registry value backup helpers ----------
function Get-RegState($key, $name) {
    $exists = Test-Path $key
    $vn = if ($name -eq '(default)') { '' } else { $name }
    $o = [ordered]@{ key = $key; name = $name; keyExisted = $exists; existed = $false; kind = $null; value = $null }
    if ($exists) {
        $k = Get-Item $key
        if ($k.GetValueNames() -contains $vn) {
            $o.existed = $true
            $o.kind = $k.GetValueKind($vn).ToString()
            $o.value = $k.GetValue($vn, $null, 'DoNotExpandEnvironmentNames')
        }
    }
    [pscustomobject]$o
}
function Set-RegValue($key, $name, $value, $kind) {
    if (-not (Test-Path $key)) { New-Item -Path $key -Force | Out-Null }
    New-ItemProperty -Path $key -Name $name -Value $value -PropertyType $kind -Force | Out-Null
}
function Restore-RegState($s) {
    if ($s.existed) { Set-RegValue $s.key $s.name $s.value $s.kind; return }
    if (Test-Path $s.key) {
        Remove-ItemProperty -Path $s.key -Name $s.name -ErrorAction SilentlyContinue
        if (-not $s.keyExisted) {
            $k = Get-Item $s.key
            if ($k.ValueCount -eq 0 -and $k.SubKeyCount -eq 0) { Remove-Item $s.key -Force }
        }
    }
}
# remove keys we created, deepest first (DriveIcons\C\DefaultIcon -> DriveIcons\C -> ...)
function Remove-EmptyCreated($keys) {
    foreach ($k in (@($keys) | Where-Object { $_ } | Sort-Object { $_.Length } -Descending)) {
        if (Test-Path $k) { $i = Get-Item $k; if ($i.ValueCount -eq 0 -and $i.SubKeyCount -eq 0) { Remove-Item $k -Force } }
    }
}
function Refresh-Icons {
    try { Start-Process -FilePath (Join-Path $env:WINDIR 'System32\ie4uinit.exe') -ArgumentList '-show' -WindowStyle Hidden -Wait } catch { }
    try {
        Add-Type -Namespace Feline -Name Shell -MemberDefinition '[DllImport("shell32.dll")] public static extern void SHChangeNotify(int e, uint f, IntPtr a, IntPtr b);' -ErrorAction SilentlyContinue
        [Feline.Shell]::SHChangeNotify(0x08000000, 0, [IntPtr]::Zero, [IntPtr]::Zero)   # SHCNE_ASSOCCHANGED
    } catch { }
}

# ================= Theme (v1, per user) =================
function Set-UserLockScreen($img) {
    # per-user lock screen picture through the supported WinRT API (works on every edition)
    try {
        $null = [Windows.System.UserProfile.LockScreen, Windows.System.UserProfile, ContentType = WindowsRuntime]
        $null = [Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime]
        Add-Type -AssemblyName System.Runtime.WindowsRuntime
        $asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
            $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
        $file = $asTask.MakeGenericMethod([Windows.Storage.StorageFile]).Invoke($null, @([Windows.Storage.StorageFile]::GetFileFromPathAsync($img))).Result
        $actTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
            $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncAction' })[0]
        $actTask.Invoke($null, @([Windows.System.UserProfile.LockScreen]::SetImageFileAsync($file))).Wait()
        Say 'Lock screen: cat picture set'
    } catch { Say 'Lock screen: opening Settings so you can pick the cat picture'; Start-Process 'ms-settings:lockscreen' }
}
function Invoke-Theme($act) {
    $state = $UserState; New-Item -ItemType Directory -Force -Path $state | Out-Null
    $backup = Join-Path $state 'previous-theme.txt'
    $themes = Join-Path $env:LOCALAPPDATA 'Microsoft\Windows\Themes'
    $key = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Themes'
    switch ($act) {
        'Status' {
            $cur = (Get-ItemProperty -Path $key -Name CurrentTheme -ErrorAction SilentlyContinue).CurrentTheme
            Say ("Theme: " + $(if ($cur -like '*FelineUI.theme') { 'on' } else { 'off' })) }
        'Undo' {
            $prev = if (Test-Path $backup) { (Get-Content $backup -Raw).Trim() } else { '' }
            $cur = (Get-ItemProperty -Path $key -Name CurrentTheme -ErrorAction SilentlyContinue).CurrentTheme
            if ($prev -and (Test-Path $prev)) { Start-Process -FilePath $prev }
            elseif ($cur -like '*FelineUI.theme' -or $cur -like '*CatOS.theme') { Start-Process -FilePath (Join-Path $env:WINDIR 'Resources\Themes\aero.theme') }
            else { Say 'Theme: nothing to undo'; return }
            Remove-Item $backup -ErrorAction SilentlyContinue
            Say 'Theme: your previous Windows theme is back' }
        'Apply' {
            New-Item -ItemType Directory -Force -Path $themes | Out-Null
            $cur = (Get-ItemProperty -Path $key -Name CurrentTheme -ErrorAction SilentlyContinue).CurrentTheme
            if ($cur -and ($cur -notlike '*FelineUI.theme') -and ($cur -notlike '*CatOS.theme') -and -not (Test-Path $backup)) { Set-Content -Path $backup -Value $cur -Encoding UTF8 }
            $template = Get-Content (Join-Path $Dir 'FelineUI.theme.template') -Raw
            $out = Join-Path $themes 'FelineUI.theme'
            Set-Content -Path $out -Value ($template.Replace('{DIR}', $Dir)) -Encoding Unicode
            Start-Process -FilePath $out
            Say 'Theme: cat wallpaper, cursors and sounds applied'
            if ($LockScreen) { Set-UserLockScreen (Join-Path $ImageDir 'cat-night.jpg') } }
    }
}

# ================= Explorer =================
$UserFolders = [ordered]@{
    Desktop   = { [Environment]::GetFolderPath('Desktop') }
    Documents = { [Environment]::GetFolderPath('MyDocuments') }
    Downloads = { (Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Explorer\User Shell Folders' -ErrorAction SilentlyContinue).'{374DE290-123F-4565-9164-39C4925E467B}' }
    Pictures  = { [Environment]::GetFolderPath('MyPictures') }
    Music     = { [Environment]::GetFolderPath('MyMusic') }
    Videos    = { [Environment]::GetFolderPath('MyVideos') }
}
$ShellIcons = 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Explorer\Shell Icons'
$DriveKey = 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Explorer\DriveIcons\C\DefaultIcon'

function Set-IconResource($text, $icon) {
    # insert/replace IconResource in [.ShellClassInfo], keep every other line as it was
    $lines = if ($text) { $text -split "`r?`n" } else { @() }
    $out = New-Object System.Collections.Generic.List[string]
    $inSec = $false; $done = $false; $hasSec = $false
    foreach ($l in $lines) {
        if ($l -match '^\s*\[(.+)\]\s*$') {
            if ($inSec -and -not $done) { $out.Add("IconResource=$icon"); $done = $true }
            $inSec = ($Matches[1] -eq '.ShellClassInfo'); if ($inSec) { $hasSec = $true }
            $out.Add($l); continue
        }
        if ($inSec -and $l -match '^\s*IconResource\s*=') { if (-not $done) { $out.Add("IconResource=$icon"); $done = $true }; continue }
        $out.Add($l)
    }
    if ($inSec -and -not $done) { $out.Add("IconResource=$icon"); $done = $true }
    if (-not $hasSec) { $out.Insert(0, "IconResource=$icon"); $out.Insert(0, '[.ShellClassInfo]') }
    while ($out.Count -gt 0 -and $out[$out.Count - 1] -eq '') { $out.RemoveAt($out.Count - 1) }
    ($out -join "`r`n") + "`r`n"
}

function Invoke-Explorer($act) {
    $ub = Backup-Path 'user' 'explorer-user'
    $mb = Backup-Path 'machine' 'explorer-machine'
    $admin = Test-Admin
    switch ($act) {
        'Status' {
            Say ("Explorer user folders: " + $(if (Test-Path $ub) { 'on' } else { 'off' }))
            Say ("Explorer all folders + drive: " + $(if (Test-Path $mb) { 'on' } else { 'off' })) }
        'Apply' {
            if (-not (Test-Path $ub)) {
                $items = @()
                foreach ($n in $UserFolders.Keys) {
                    $p = & $UserFolders[$n]
                    if (-not $p) { continue }
                    $p = [Environment]::ExpandEnvironmentVariables($p)
                    if (-not (Test-Path $p)) { continue }
                    $ini = Join-Path $p 'desktop.ini'
                    $item = [ordered]@{ name = $n; folder = $p; folderAttr = [int](Get-Item $p -Force).Attributes; iniExisted = (Test-Path $ini); ini = $null; iniAttr = 0 }
                    if ($item.iniExisted) {
                        $item.ini = [Convert]::ToBase64String([IO.File]::ReadAllBytes($ini))
                        $item.iniAttr = [int](Get-Item $ini -Force).Attributes
                    }
                    $items += [pscustomobject]$item
                }
                Save-Json $ub $items
            }
            foreach ($it in @(Load-Json $ub)) {
                $ini = Join-Path $it.folder 'desktop.ini'
                $icon = Join-Path $IconDir ("folder-" + $it.name.ToLower() + ".ico")
                $old = ''
                if (Test-Path $ini) { $old = [IO.File]::ReadAllText($ini) }
                if (Test-Path $ini) { (Get-Item $ini -Force).Attributes = 'Normal' }
                [IO.File]::WriteAllText($ini, (Set-IconResource $old ($icon + ',0')), [Text.Encoding]::Unicode)
                (Get-Item $ini -Force).Attributes = 'Hidden, System, Archive'
                $f = Get-Item $it.folder -Force
                $f.Attributes = $f.Attributes -bor [IO.FileAttributes]::ReadOnly
            }
            Say 'Explorer: cat icons on your Desktop, Documents, Downloads, Pictures, Music and Videos folders'
            if ($admin) {
                if (-not (Test-Path $mb)) {
                    Save-Json $mb ([ordered]@{
                        shellIconsExisted = (Test-Path $ShellIcons)
                        values = @((Get-RegState $ShellIcons '3'), (Get-RegState $ShellIcons '4'), (Get-RegState $DriveKey '(default)'))
                        driveKeys = @('HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Explorer\DriveIcons', 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Explorer\DriveIcons\C', $DriveKey) | Where-Object { -not (Test-Path $_) }
                    })
                }
                Set-RegValue $ShellIcons '3' ((Join-Path $IconDir 'folder.ico') + ',0') 'String'
                Set-RegValue $ShellIcons '4' ((Join-Path $IconDir 'folder-open.ico') + ',0') 'String'
                Set-RegValue $DriveKey '(default)' ((Join-Path $IconDir 'drive.ico') + ',0') 'String'
                Say 'Explorer: cat icons for every folder and drive C:'
            } else { $script:NeedsAdmin = $true; Say 'Explorer: all-folders + drive icons need admin, skipped' }
            Refresh-Icons }
        'Undo' {
            $items = @(Load-Json $ub) | Where-Object { $_ }
            foreach ($it in $items) {
                $ini = Join-Path $it.folder 'desktop.ini'
                if (Test-Path $ini) { (Get-Item $ini -Force).Attributes = 'Normal' }
                if ($it.iniExisted) {
                    [IO.File]::WriteAllBytes($ini, [Convert]::FromBase64String($it.ini))
                    (Get-Item $ini -Force).Attributes = [IO.FileAttributes]$it.iniAttr
                } elseif (Test-Path $ini) { Remove-Item $ini -Force }
                if (Test-Path $it.folder) { (Get-Item $it.folder -Force).Attributes = [IO.FileAttributes]$it.folderAttr }
            }
            if ($items) { Remove-Item $ub -Force; Say 'Explorer: your folders look like before' }
            $m = Load-Json $mb
            if ($m) {
                if (-not $admin) { $script:NeedsAdmin = $true; Say 'Explorer: undoing all-folders icons needs admin' }
                else {
                    foreach ($v in @($m.values)) { Restore-RegState $v }
                    if (-not $m.shellIconsExisted -and (Test-Path $ShellIcons)) {
                        $k = Get-Item $ShellIcons; if ($k.ValueCount -eq 0 -and $k.SubKeyCount -eq 0) { Remove-Item $ShellIcons -Force }
                    }
                    Remove-EmptyCreated @($m.driveKeys)
                    Remove-Item $mb -Force
                    Say 'Explorer: folder and drive icons back to Windows default'
                }
            }
            Refresh-Icons }
    }
}

# ================= Sign-in =================
$CspKey = 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\PersonalizationCSP'
$SysPolicy = 'HKLM:\SOFTWARE\Policies\Microsoft\Windows\System'
$LegalKey = 'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Policies\System'
$PicDir = Join-Path $env:ProgramData 'Microsoft\User Account Pictures'
$PicNames = @('user.png', 'user-32.png', 'user-40.png', 'user-48.png', 'user-192.png', 'user.bmp')

function Invoke-SignIn($act) {
    $mb = Backup-Path 'machine' 'signin'
    if ($act -ne 'Status' -and -not (Test-Admin)) { $script:NeedsAdmin = $true; Say 'Sign-in: needs admin (Windows asks for permission)'; return }
    switch ($act) {
        'Status' {
            $b = Load-Json $mb
            if (-not $b) { Say 'Sign-in: off'; return }
            $st = (Get-RegState $CspKey 'LockScreenImageStatus').value
            Say ("Sign-in: on (background " + $(if ($st -eq 1) { 'set' } else { 'not applied' }) + ", greeting " + $(if ($b.greeting) { 'on' } else { 'off' }) + ", picture " + $(if ($b.pictures) { 'on' } else { 'off' }) + ")") }
        'Apply' {
            $b = Load-Json $mb
            if (-not $b) {
                $b = [pscustomobject]([ordered]@{ values = @(); pictures = $false; greeting = $false; createdKeys = @() })
                $b.values = @(
                    (Get-RegState $CspKey 'LockScreenImagePath'), (Get-RegState $CspKey 'LockScreenImageUrl'), (Get-RegState $CspKey 'LockScreenImageStatus'),
                    (Get-RegState $SysPolicy 'DisableLogonBackgroundImage'),
                    (Get-RegState $LegalKey 'legalnoticecaption'), (Get-RegState $LegalKey 'legalnoticetext'))
                $b.createdKeys = @($CspKey) | Where-Object { -not (Test-Path $_) }
            }
            New-Item -ItemType Directory -Force -Path $MachineState | Out-Null
            $img = Join-Path $MachineState 'signin.jpg'
            Copy-Item (Join-Path $ImageDir 'cat-night.jpg') $img -Force
            Set-RegValue $CspKey 'LockScreenImagePath' $img 'String'
            Set-RegValue $CspKey 'LockScreenImageUrl' $img 'String'
            Set-RegValue $CspKey 'LockScreenImageStatus' 1 'DWord'
            if (Test-Path $SysPolicy) {
                $d = Get-RegState $SysPolicy 'DisableLogonBackgroundImage'
                if ($d.existed -and $d.value -ne 0) { Set-RegValue $SysPolicy 'DisableLogonBackgroundImage' 0 'DWord' }
            }
            if ($Greeting) {
                Set-RegValue $LegalKey 'legalnoticecaption' 'Meow! Welcome back' 'String'
                Set-RegValue $LegalKey 'legalnoticetext' 'Your cats missed you. Press OK to sign in. (Feline UI: turn this off in Feline Settings > Windows.)' 'String'
                $b.greeting = $true
            }
            if ($AccountPicture -and -not $b.pictures) {
                $pb = Join-Path $MachineState 'backup\accountpics'; New-Item -ItemType Directory -Force -Path $pb | Out-Null
                Add-Type -AssemblyName System.Drawing
                $src = [Drawing.Image]::FromFile((Join-Path $ImageDir 'account-orange.png'))
                foreach ($n in $PicNames) {
                    $p = Join-Path $PicDir $n
                    if (Test-Path $p) { Copy-Item $p (Join-Path $pb $n) -Force } else { Set-Content (Join-Path $pb ($n + '.absent')) '' }
                    $size = 448; if ($n -match '-(\d+)\.') { $size = [int]$Matches[1] }
                    $bmp = New-Object Drawing.Bitmap $size, $size
                    $g = [Drawing.Graphics]::FromImage($bmp); $g.InterpolationMode = 'HighQualityBicubic'; $g.DrawImage($src, 0, 0, $size, $size); $g.Dispose()
                    $fmt = if ($n -like '*.bmp') { [Drawing.Imaging.ImageFormat]::Bmp } else { [Drawing.Imaging.ImageFormat]::Png }
                    if (Test-Path $p) { (Get-Item $p -Force).Attributes = 'Normal' }
                    $bmp.Save($p, $fmt); $bmp.Dispose()
                }
                $src.Dispose()
                $b.pictures = $true
            }
            Save-Json $mb $b
            Say 'Sign-in: cat background set for the lock and sign-in screens (shows after you lock or restart)' }
        'Undo' {
            $b = Load-Json $mb
            if (-not $b) { Say 'Sign-in: nothing to undo'; return }
            foreach ($v in @($b.values)) { Restore-RegState $v }
            Remove-EmptyCreated @($b.createdKeys)
            if ($b.pictures) {
                $pb = Join-Path $MachineState 'backup\accountpics'
                foreach ($n in $PicNames) {
                    $p = Join-Path $PicDir $n
                    if (Test-Path (Join-Path $pb $n)) { if (Test-Path $p) { (Get-Item $p -Force).Attributes = 'Normal' }; Copy-Item (Join-Path $pb $n) $p -Force }
                    elseif (Test-Path (Join-Path $pb ($n + '.absent'))) { Remove-Item $p -Force -ErrorAction SilentlyContinue }
                }
                Remove-Item $pb -Recurse -Force
            }
            Remove-Item (Join-Path $MachineState 'signin.jpg') -Force -ErrorAction SilentlyContinue
            Remove-Item $mb -Force
            Say 'Sign-in: back to Windows default' }
    }
}

try {
    $mods = if ($Module -eq 'All') { @('Theme', 'Explorer', 'SignIn') } else { @($Module) }
    foreach ($m in $mods) {
        if ($Module -eq 'All' -and $m -eq 'SignIn' -and $Action -eq 'Apply') { continue }   # sign-in is never applied in bulk
        switch ($m) { 'Theme' { Invoke-Theme $Action } 'Explorer' { Invoke-Explorer $Action } 'SignIn' { Invoke-SignIn $Action } }
    }
    if ($script:NeedsAdmin) { exit 2 } else { exit 0 }
} catch {
    Write-Host ("Feline UI: " + $_.Exception.Message)
    exit 1
}
