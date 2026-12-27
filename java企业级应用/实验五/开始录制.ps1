# 实验五 讲解视频 —— 开始录制
# 用法：右键 → 使用 PowerShell 运行，或在终端里执行
#   .\开始录制.ps1            # 默认录 6 分钟，用 ROG PELTA 耳机麦
#   .\开始录制.ps1 -Seconds 420
#   .\开始录制.ps1 -Mic 2      # 1=ROG PELTA 耳机麦  2=Realtek 麦克风阵列  3=Baseus 耳机

param(
  [int]$Seconds = 360,
  [int]$Mic = 1,
  [string]$OutFile = ''
)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$ff = 'C:\Users\yanha\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.0-full_build\bin\ffmpeg.exe'

if (-not (Test-Path -LiteralPath $ff)) { throw "找不到 ffmpeg：$ff" }

# 麦克风设备别名（用别名避免中文名里的空格导致参数被拆开）
$mics = @(
  '@device_cm_{33D9A762-90C8-11D0-BD43-00A0C911CE86}\wave_{5F359A25-9C1F-473F-A9A9-66F7666B6453}',  # 1 ROG PELTA 耳机麦
  '@device_cm_{33D9A762-90C8-11D0-BD43-00A0C911CE86}\wave_{C397AF16-7B8C-43B1-821A-DD37FB721147}',  # 2 Realtek 麦克风阵列
  '@device_cm_{33D9A762-90C8-11D0-BD43-00A0C911CE86}\wave_{E7344777-FA4C-4C97-B91F-AEF8F12FD35D}'   # 3 Baseus 耳机
)
$micName = @{1='ROG PELTA 耳机麦'; 2='Realtek 麦克风阵列'; 3='Baseus 耳机'}[$Mic]
$mic = $mics[$Mic - 1]

if ([string]::IsNullOrWhiteSpace($OutFile)) {
  $OutFile = Join-Path $here ("原始录制_{0}.mp4" -f (Get-Date -Format 'MMdd_HHmmss'))
}

# 探测主屏分辨率
Add-Type -AssemblyName System.Windows.Forms
$scr = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
$size = "{0}x{1}" -f $scr.Width, $scr.Height

$args = @(
  '-y','-hide_banner','-loglevel','warning',
  '-f','gdigrab','-framerate','30','-video_size',$size,'-i','desktop',
  '-f','dshow','-i',"audio=$mic",
  '-t',"$Seconds",
  '-vf','scale=1920:1080:flags=lanczos',
  '-c:v','libx264','-preset','ultrafast','-crf','16','-pix_fmt','yuv420p',
  '-c:a','aac','-b:a','192k','-ar','48000','-ac','2',
  $OutFile
)

$errFile = "$OutFile.err"
$proc = Start-Process -FilePath $ff -ArgumentList $args -WindowStyle Hidden -PassThru -RedirectStandardError $errFile

Write-Host ""
Write-Host "  录制已启动" -ForegroundColor Green
Write-Host "  时长上限 : $Seconds 秒（到点自动停止）"
Write-Host "  麦克风   : $micName"
Write-Host "  画面     : $size  ->  1920x1080"
Write-Host "  输出     : $OutFile"
Write-Host "  进程 PID : $($proc.Id)"
Write-Host ""
Write-Host "  现在请切到浏览器，按 F11 全屏，然后开始照讲稿念。" -ForegroundColor Yellow
Write-Host "  录完不用管，到时间会自己停。想提前停就运行 停止录制.ps1" -ForegroundColor Yellow
Write-Host ""

# 把 PID 记下来，方便停止脚本用
Set-Content -LiteralPath (Join-Path $here '_rec_pid.txt') -Value $proc.Id
