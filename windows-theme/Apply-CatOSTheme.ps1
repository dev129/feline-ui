# Applies the Cat OS Windows theme for the CURRENT USER only. No admin needed.
# Usage: powershell -ExecutionPolicy Bypass -File Apply-CatOSTheme.ps1 [-Undo] [-LockScreen]
param([switch]$Undo, [switch]$LockScreen)
$ErrorActionPreference = 'Stop'
$dir     = Split-Path -Parent $MyInvocation.MyCommand.Path
$state   = Join-Path $env:LOCALAPPDATA 'CatOS'
$backup  = Join-Path $state 'previous-theme.txt'
$themes  = Join-Path $env:LOCALAPPDATA 'Microsoft\Windows\Themes'
New-Item -ItemType Directory -Force -Path $state, $themes | Out-Null
$key = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Themes'

if ($Undo) {
    if (Test-Path $backup) {
        $prev = (Get-Content $backup -Raw).Trim()
        if ($prev -and (Test-Path $prev)) { Start-Process -FilePath $prev; Write-Host "Restored: $prev"; exit 0 }
    }
    # fallback: Windows default theme
    Start-Process -FilePath (Join-Path $env:WINDIR 'Resources\Themes\aero.theme')
    Write-Host 'Restored Windows default theme'
    exit 0
}

# remember the user's current theme once (don't overwrite it with our own on re-apply)
$current = (Get-ItemProperty -Path $key -Name CurrentTheme -ErrorAction SilentlyContinue).CurrentTheme
if ($current -and ($current -notlike '*CatOS.theme') -and -not (Test-Path $backup)) {
    Set-Content -Path $backup -Value $current -Encoding UTF8
}
$template = Get-Content (Join-Path $dir 'CatOS.theme.template') -Raw
$out = Join-Path $themes 'CatOS.theme'
Set-Content -Path $out -Value ($template.Replace('{DIR}', $dir)) -Encoding Unicode
Start-Process -FilePath $out   # Windows applies the theme (opens Settings > Personalization)

if ($LockScreen) {
    $img = Join-Path $dir 'images\cat-night.jpg'
    try {
        $null = [Windows.System.UserProfile.LockScreen, Windows.System.UserProfile, ContentType = WindowsRuntime]
        $null = [Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime]
        Add-Type -AssemblyName System.Runtime.WindowsRuntime
        $asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
            $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
        $fileOp = [Windows.Storage.StorageFile]::GetFileFromPathAsync($img)
        $file = $asTask.MakeGenericMethod([Windows.Storage.StorageFile]).Invoke($null, @($fileOp)).Result
        $actTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
            $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncAction' })[0]
        $actTask.Invoke($null, @([Windows.System.UserProfile.LockScreen]::SetImageFileAsync($file))).Wait()
        Write-Host 'Lock screen set to the Cat OS image'
    } catch {
        Write-Host "Could not set lock screen automatically ($($_.Exception.Message)). Opening Settings; pick $img"
        Start-Process 'ms-settings:lockscreen'
    }
}
Write-Host "Cat OS theme applied. Undo any time: Apply-CatOSTheme.ps1 -Undo"
