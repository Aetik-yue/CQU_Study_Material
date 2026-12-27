# 记录配音片段：下载 + 测时长 + 写入 manifest.json
# 用法: .\rec.ps1 <段号> <URL>
param(
  [Parameter(Mandatory=$true)][int]$Seg,
  [Parameter(Mandatory=$true)][string]$Url
)
$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$audioDir = Join-Path $here 'audio'
New-Item -ItemType Directory -Path $audioDir -Force | Out-Null
$ff = 'C:\Users\yanha\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.0-full_build\bin\ffmpeg.exe'
$fp = 'C:\Users\yanha\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.0-full_build\bin\ffprobe.exe'

$raw = Join-Path $audioDir ("seg{0:D2}_raw" -f $Seg)
Invoke-WebRequest -Uri $Url -OutFile $raw -UseBasicParsing -TimeoutSec 120

# 统一转成 44.1kHz 双声道 PCM WAV，方便精确拼接
$wav = Join-Path $audioDir ("seg{0:D2}.wav" -f $Seg)
& $ff -y -v error -i $raw -ar 44100 -ac 2 -c:a pcm_s16le $wav
if ($LASTEXITCODE -ne 0) { throw "转换失败: seg$Seg" }

$dur = [double](& $fp -v error -show_entries format=duration -of csv=p=0 $wav)

$mf = Join-Path $here 'manifest.json'
if (Test-Path -LiteralPath $mf) { $m = Get-Content -LiteralPath $mf -Raw | ConvertFrom-Json }
else { $m = @{} }
if ($m -isnot [System.Collections.Hashtable]) {
  $h = @{}; $m.PSObject.Properties | ForEach-Object { $h[$_.Name] = $_.Value }; $m = $h
}
$m["seg$Seg"] = [ordered]@{ seg = $Seg; url = $Url; file = $wav; duration = [math]::Round($dur, 3) }
$m | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $mf -Encoding UTF8

Write-Output ("seg{0:D2}  {1,7:N3} 秒  {2:N0} 字节" -f $Seg, $dur, (Get-Item -LiteralPath $wav).Length)
Write-Output ("已完成: {0} 段" -f $m.Count)
