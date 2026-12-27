# 实验五 讲解视频 —— 停止录制
# 提前结束时用。正常情况下录制会到点自动停止，不需要运行这个。

$ErrorActionPreference = 'SilentlyContinue'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$pidFile = Join-Path $here '_rec_pid.txt'

if (-not (Test-Path -LiteralPath $pidFile)) {
  Write-Host "  没有找到录制进程记录，可能已经录完了。" -ForegroundColor Yellow
  exit 0
}

$recPid = (Get-Content -LiteralPath $pidFile | Select-Object -First 1).Trim()
$proc = Get-Process -Id $recPid -ErrorAction SilentlyContinue

if (-not $proc) {
  Write-Host "  录制进程已经结束（PID $recPid）。" -ForegroundColor Green
  Remove-Item -LiteralPath $pidFile -Force -ErrorAction SilentlyContinue
  exit 0
}

# 发 Ctrl+C 让 ffmpeg 正常收尾，保证文件能写完整
$null = $proc.CloseMainWindow()
Start-Sleep -Milliseconds 800
if (-not $proc.HasExited) { $proc.Kill(); Start-Sleep -Seconds 2 }

Write-Host "  录制已停止。" -ForegroundColor Green
Remove-Item -LiteralPath $pidFile -Force -ErrorAction SilentlyContinue
Write-Host "  现在可以把原始文件发我了，我来对齐字幕并压到 20MB 以内。" -ForegroundColor Cyan
