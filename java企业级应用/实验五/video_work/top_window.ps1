# 列出可见窗口；并把 CQU NewsPulse 主窗口置顶铺满工作区
Add-Type @"
using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Text;
public class WinTop2 {
  [DllImport("user32.dll")] static extern bool EnumWindows(EnumWindowsProc lpEnumFunc, IntPtr lParam);
  [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr hWnd);
  [DllImport("user32.dll")] static extern int GetWindowText(IntPtr hWnd, StringBuilder s, int n);
  [DllImport("user32.dll")] static extern bool GetWindowRect(IntPtr hWnd, out RECT r);
  [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint pid);
  [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr hWnd, IntPtr hAfter, int x, int y, int cx, int cy, uint flags);
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr hWnd);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr hWnd, int cmd);
  [DllImport("user32.dll")] public static extern bool SystemParametersInfo(uint action, uint param, out RECT r, uint winIni);
  delegate bool EnumWindowsProc(IntPtr hWnd, IntPtr lParam);
  public struct RECT { public int L,T,R,B; }

  public static List<string> All() {
    var list = new List<string>();
    EnumWindows((h, l) => {
      if (!IsWindowVisible(h)) return true;
      var sb = new StringBuilder(512); GetWindowText(h, sb, 512);
      var t = sb.ToString();
      if (string.IsNullOrWhiteSpace(t)) return true;
      RECT r; GetWindowRect(h, out r); uint pid; GetWindowThreadProcessId(h, out pid);
      list.Add(string.Format("{0}|{1}|{2}|{3}|{4}|{5}|{6}", h.ToInt64(), pid, r.R-r.L, r.B-r.T, r.L, r.T, t));
      return true;
    }, IntPtr.Zero);
    return list;
  }
  public static void Top(long hwnd, int x, int y, int w, int hh) {
    SetWindowPos((IntPtr)hwnd, (IntPtr)(-1), x, y, w, hh, 0x0040);
    SetForegroundWindow((IntPtr)hwnd);
  }
  public static RECT WorkArea() { RECT r; SystemParametersInfo(0x0030, 0, out r, 0); return r; }
}
"@

$rows = [WinTop2]::All()
Write-Output "=== 可见窗口 ==="
foreach ($r in $rows) {
  $p = $r -split '\|'
  "  hwnd={0,-10} pid={1,-6} {2,5}x{3,-5} @({4},{5})  {6}" -f $p[0],$p[1],$p[2],$p[3],$p[4],$p[5],$p[6]
}

$cand = $rows | Where-Object {
  $p = $_ -split '\|'
  ($p[6] -match 'CQU NewsPulse') -and [int]$p[2] -gt 200
} | ForEach-Object {
  $p = $_ -split '\|'
  [pscustomobject]@{ Hwnd=[long]$p[0]; W=[int]$p[2]; H=[int]$p[3]; Title=$p[6] }
} | Sort-Object -Property @{Expression={$_.W*$_.H}} -Descending

if (-not $cand) { Write-Output "未找到应用窗口"; exit 1 }

$target = $cand[0]
# kiosk 窗口铺满整屏（覆盖任务栏），保证录制画面干净
# 注意：不要调用 ShowWindow(SW_RESTORE)，会导致 kiosk 窗口退出全屏并被关闭
$W = 2560; $H = 1440
[WinTop2]::Top($target.Hwnd, 0, 0, $W, $H)
Start-Sleep -Milliseconds 800
Write-Output "=== 已置顶 ==="
Write-Output ("  hwnd={0}  {1}x{2}  {3}" -f $target.Hwnd, $W, $H, $target.Title)
