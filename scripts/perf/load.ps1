# Simulated user activity for the perf probe: moves the pointer in a slow circle (~60 Hz) and
# types into Notepad, for -Seconds.
param([int]$Seconds = 60)
Add-Type -Name M -Namespace P -MemberDefinition '[DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);'
$np = Start-Process notepad -PassThru; Start-Sleep 2
$sh = New-Object -ComObject WScript.Shell
$sw = [Diagnostics.Stopwatch]::StartNew(); $i = 0
while ($sw.Elapsed.TotalSeconds -lt $Seconds) {
  $a = $sw.Elapsed.TotalSeconds * 0.8
  [P.M]::SetCursorPos([int](700 + 450 * [math]::Cos($a)), [int](500 + 250 * [math]::Sin($a))) | Out-Null
  if (($i++ % 6) -eq 0) { [void]$sh.AppActivate($np.Id); $sh.SendKeys('meow ') }
  Start-Sleep -Milliseconds 16
}
Stop-Process -Id $np.Id -Force -ErrorAction SilentlyContinue
