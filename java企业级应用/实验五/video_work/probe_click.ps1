param([int]$X, [int]$Y, [string]$Shot = 'probe')

Add-Type @"
using System;
using System.Runtime.InteropServices;
public class Probe {
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern void mouse_event(uint dwFlags, int dx, int dy, int dwData, IntPtr dwExtraInfo);
  public static void Move(int x, int y) { SetCursorPos(x, y); }
  public static void LeftClick() {
    mouse_event(0x0002, 0, 0, 0, IntPtr.Zero);
    System.Threading.Thread.Sleep(60);
    mouse_event(0x0004, 0, 0, 0, IntPtr.Zero);
  }
  public static void Wheel(int d) { mouse_event(0x0800, 0, 0, d, IntPtr.Zero); }
}
"@

[Probe]::Move($X, $Y)
Start-Sleep -Milliseconds 250
[Probe]::LeftClick()
Start-Sleep -Seconds 3

$d = 'E:\严浩睿的珍藏学习资料\java企业级应用\实验五\video_work\clips'
$ff = 'C:\Users\yanha\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.0-full_build\bin\ffmpeg.exe'
& $ff -y -loglevel error -f gdigrab -video_size 2560x1440 -offset_x 0 -offset_y 0 -i desktop -frames:v 1 -vf scale=1600:-1 "$d\_$Shot.png"
Write-Output "已点击 ($X,$Y) 并抓屏 -> _$Shot.png"
