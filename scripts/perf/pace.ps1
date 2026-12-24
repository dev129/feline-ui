# Frame pacing probe (CI only): polls the screen position of every visible window of one process
# about every 1 ms and reports how often and how far they move: steady small steps = smooth,
# uneven gaps or big jumps = "direct"/jerky motion.
param([Parameter(Mandatory)][int]$ProcessId, [int]$Seconds = 20, [Parameter(Mandatory)][string]$OutFile, [string]$Label = 'pace')
Add-Type -TypeDefinition @'
using System; using System.Collections.Generic; using System.Diagnostics; using System.Runtime.InteropServices;
public static class Pace {
  [StructLayout(LayoutKind.Sequential)] public struct R { public int L, T, Rr, B; }
  delegate bool EnumProc(IntPtr h, IntPtr l);
  [DllImport("user32.dll")] static extern bool EnumWindows(EnumProc f, IntPtr l);
  [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
  [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll")] static extern bool GetWindowRect(IntPtr h, out R r);
  [DllImport("winmm.dll")] static extern uint timeBeginPeriod(uint p);
  public static List<double[]> Run(int pid, int seconds) {
    timeBeginPeriod(1);
    var last = new Dictionary<IntPtr, R>(); var lastT = new Dictionary<IntPtr, double>();
    var outp = new List<double[]>(); var sw = Stopwatch.StartNew(); var wins = new List<IntPtr>(); double lastEnum = -1;
    while (sw.Elapsed.TotalSeconds < seconds) {
      double now = sw.Elapsed.TotalMilliseconds;
      if (now - lastEnum > 250) { wins.Clear(); EnumWindows((h, l) => { uint p; GetWindowThreadProcessId(h, out p); if (p == pid && IsWindowVisible(h)) wins.Add(h); return true; }, IntPtr.Zero); lastEnum = now; }
      foreach (var h in wins) {
        R r; if (!GetWindowRect(h, out r)) continue;
        R o; if (last.TryGetValue(h, out o)) {
          if (o.L != r.L || o.T != r.T) {
            double dt = now - lastT[h]; double dx = r.L - o.L, dy = r.T - o.T;
            outp.Add(new double[] { (double)h.ToInt64(), now, dt, Math.Sqrt(dx * dx + dy * dy) });
            lastT[h] = now;
          }
        } else lastT[h] = now;
        last[h] = r;
      }
      System.Threading.Thread.Sleep(1);
    }
    return outp;
  }
}
'@
$moves = [Pace]::Run($ProcessId, $Seconds)
# only gaps inside a continuous movement (< 250 ms) count as frame intervals
$iv = @($moves | Where-Object { $_[2] -lt 250 } | ForEach-Object { $_[2] }) | Sort-Object
$st = @($moves | Where-Object { $_[2] -lt 250 } | ForEach-Object { $_[3] }) | Sort-Object
function Q($a, $q) { if ($a.Count -eq 0) { return $null }; $a[[math]::Min($a.Count - 1, [int]([math]::Floor($a.Count * $q)))] }
$res = [ordered]@{
  label = $Label; moves = $moves.Count; frameIntervals = $iv.Count
  intervalMsMedian = Q $iv 0.5; intervalMsP95 = Q $iv 0.95; intervalMsMax = if ($iv) { $iv[-1] } else { $null }
  pctIntervalsOver40ms = if ($iv) { [math]::Round(100 * @($iv | Where-Object { $_ -gt 40 }).Count / $iv.Count, 1) } else { $null }
  fpsWhileMoving = if ($iv) { [math]::Round(1000 / (Q $iv 0.5), 1) } else { $null }
  stepPxMedian = Q $st 0.5; stepPxP95 = Q $st 0.95; stepPxMax = if ($st) { $st[-1] } else { $null }
}
$res | ConvertTo-Json | Set-Content $OutFile -Encoding utf8
$res | Format-List | Out-String | Write-Host
