param(
  [Parameter(Mandatory=$true)][string]$Clip,
  [Parameter(Mandatory=$true)][double]$Dur,
  [Parameter(Mandatory=$true)][string]$ActionsFile
)

$ErrorActionPreference = 'Stop'
$base = 'E:\严浩睿的珍藏学习资料\java企业级应用\实验五\video_work'
$clipDir = Join-Path $base 'clips'
New-Item -ItemType Directory -Force -Path $clipDir | Out-Null

Add-Type @"
using System;
using System.Runtime.InteropServices;
public class Inp {
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern void mouse_event(uint dwFlags, int dx, int dy, int dwData, IntPtr dwExtraInfo);
  [DllImport("user32.dll")] public static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, IntPtr dwExtraInfo);
  [DllImport("user32.dll")] public static extern uint SendInput(uint nInputs, INPUT[] pInputs, int cbSize);

  [StructLayout(LayoutKind.Sequential)]
  public struct INPUT { public uint type; public InputUnion U; }

  [StructLayout(LayoutKind.Explicit)]
  public struct InputUnion {
    [FieldOffset(0)] public MOUSEINPUT mi;
    [FieldOffset(0)] public KEYBDINPUT ki;
  }

  [StructLayout(LayoutKind.Sequential)]
  public struct MOUSEINPUT { public int dx; public int dy; public uint mouseData; public uint dwFlags; public uint time; public IntPtr dwExtraInfo; }

  [StructLayout(LayoutKind.Sequential)]
  public struct KEYBDINPUT { public ushort wVk; public ushort wScan; public uint dwFlags; public uint time; public IntPtr dwExtraInfo; }

  public static void Move(int x, int y) { SetCursorPos(x, y); }

  public static void LeftClick() {
    mouse_event(0x0002, 0, 0, 0, IntPtr.Zero);   // LEFTDOWN
    System.Threading.Thread.Sleep(60);
    mouse_event(0x0004, 0, 0, 0, IntPtr.Zero);   // LEFTUP
  }

  public static void Wheel(int delta) { mouse_event(0x0800, 0, 0, delta, IntPtr.Zero); }

  public static void Key(byte vk) {
    keybd_event(vk, 0, 0x0000, IntPtr.Zero);
    System.Threading.Thread.Sleep(40);
    keybd_event(vk, 0, 0x0002, IntPtr.Zero);
  }

  public static void TypeUnicode(string text) {
    foreach (char c in text) {
      var down = new INPUT { type = 1 };
      down.U.ki.wVk = 0; down.U.ki.wScan = (ushort)c; down.U.ki.dwFlags = 0x0004; down.U.ki.time = 0; down.U.ki.dwExtraInfo = IntPtr.Zero;
      var up = new INPUT { type = 1 };
      up.U.ki.wVk = 0; up.U.ki.wScan = (ushort)c; up.U.ki.dwFlags = 0x0004 | 0x0002; up.U.ki.time = 0; up.U.ki.dwExtraInfo = IntPtr.Zero;
      SendInput(1, new INPUT[]{ down }, System.Runtime.InteropServices.Marshal.SizeOf(typeof(INPUT)));
      System.Threading.Thread.Sleep(30);
      SendInput(1, new INPUT[]{ up }, System.Runtime.InteropServices.Marshal.SizeOf(typeof(INPUT)));
      System.Threading.Thread.Sleep(40);
    }
  }
}
"@

$actions = Get-Content -LiteralPath $ActionsFile -Raw -Encoding UTF8 | ConvertFrom-Json

# ---- 启动 ffmpeg 录屏 ----
$ff = 'C:\Users\yanha\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.0-full_build\bin\ffmpeg.exe'
$out = Join-Path $clipDir "$Clip.mp4"
if (Test-Path -LiteralPath $out) { Remove-Item -LiteralPath $out -Force }

$ffArgs = @(
  '-y', '-loglevel', 'error',
  '-f', 'gdigrab', '-framerate', '30',
  '-video_size', '2560x1440', '-offset_x', '0', '-offset_y', '0',
  '-draw_mouse', '1',
  '-i', 'desktop',
  '-t', ('{0:F3}' -f $Dur),
  '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '14',
  '-pix_fmt', 'yuv420p',
  $out
)
$proc = Start-Process -FilePath $ff -ArgumentList $ffArgs -WindowStyle Hidden -PassThru
$sw = [System.Diagnostics.Stopwatch]::StartNew()
Write-Output "REC START $Clip dur=$Dur pid=$($proc.Id)"

$VK = @{ 'Escape' = 0x1B; 'Enter' = 0x0D; 'Tab' = 0x09; 'Backspace' = 0x08; 'Delete' = 0x2E; 'Space' = 0x20; 'Home' = 0x24; 'End' = 0x23 }

foreach ($a in $actions) {
  $t = [double]$a.t
  $wait = $t - $sw.Elapsed.TotalSeconds
  if ($wait -gt 0) { Start-Sleep -Milliseconds ([int]($wait * 1000)) }

  switch ($a.op) {
    'point' { [Inp]::Move([int]$a.x, [int]$a.y) }
    'click' { [Inp]::Move([int]$a.x, [int]$a.y); Start-Sleep -Milliseconds 120; [Inp]::LeftClick() }
    'scroll' { [Inp]::Wheel([int]$a.dy) }
    'key'   { [Inp]::Key([byte]$VK[$a.key]) }
    'type'  { [Inp]::TypeUnicode([string]$a.text) }
    'wait'  { }
    default { Write-Output "未知动作 $($a.op)" }
  }
  Write-Output ("  t={0,6:F2}  {1}" -f $sw.Elapsed.TotalSeconds, $a.op)
}

$remain = $Dur - $sw.Elapsed.TotalSeconds
if ($remain -gt 0) { Start-Sleep -Milliseconds ([int]($remain * 1000)) }

if (-not $proc.HasExited) { $proc.WaitForExit(15000) | Out-Null }
Write-Output ("REC END   $Clip  elapsed={0:F2}s" -f $sw.Elapsed.TotalSeconds)
