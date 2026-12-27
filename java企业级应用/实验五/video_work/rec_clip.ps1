param(
  [Parameter(Mandatory=$true)][string]$Name,
  [Parameter(Mandatory=$true)][double]$Dur
)

$ErrorActionPreference = 'Stop'
$base = 'E:\严浩睿的珍藏学习资料\java企业级应用\实验五\video_work'
$clipDir = Join-Path $base 'clips'
New-Item -ItemType Directory -Force -Path $clipDir | Out-Null

$ff = 'C:\Users\yanha\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.0-full_build\bin\ffmpeg.exe'
$out = Join-Path $clipDir "$Name.mp4"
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

$p = Start-Process -FilePath $ff -ArgumentList $ffArgs -WindowStyle Hidden -PassThru
Write-Output "STARTED $Name  dur=$Dur  pid=$($p.Id)"
