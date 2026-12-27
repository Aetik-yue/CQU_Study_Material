param([string]$Url = 'http://localhost:5175/')

$ErrorActionPreference = 'Stop'
$root = 'E:\严浩睿的珍藏学习资料\java企业级应用\实验五'
$edge = 'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
$prof = Join-Path $root 'video_work\edge_kiosk_profile'

# 关掉旧的 kiosk Edge（只杀这个 profile 的）
Get-CimInstance Win32_Process -Filter "Name='msedge.exe'" |
  Where-Object { $_.CommandLine -like '*edge_kiosk_profile*' } |
  ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
Start-Sleep -Seconds 3

Start-Process -FilePath $edge -ArgumentList @(
  '--kiosk', $Url,
  "--user-data-dir=$prof",
  '--no-first-run',
  '--no-default-browser-check',
  '--disable-extensions',
  '--disable-features=TranslateUI,EdgeTranslate',
  '--disable-infobars',
  '--hide-scrollbars'
)
Start-Sleep -Seconds 18

# 铺满并置顶
& (Join-Path $root 'video_work\top_window.ps1') | Out-Null

$d  = Join-Path $root 'video_work\clips'
$ff = 'C:\Users\yanha\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.0-full_build\bin\ffmpeg.exe'
& $ff -y -loglevel error -f gdigrab -video_size 2560x1440 -offset_x 0 -offset_y 0 -i desktop -frames:v 1 -vf scale=1600:-1 "$d\_launch.png"
Write-Output 'kiosk 已启动并抓屏'
