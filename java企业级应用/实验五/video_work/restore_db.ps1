param([switch]$NoRestart)

$ErrorActionPreference = 'Stop'
$root = 'E:\严浩睿的珍藏学习资料\java企业级应用\实验五'
$be   = Join-Path $root 'news-crawler-backend'
$h2   = Join-Path $root 'video_work\h2\h2-2.2.224.jar'
$snap = Join-Path $root 'video_work\db_snapshot.json'
$java = 'C:\Program Files\Zulu\zulu-21\bin\java.exe'

# 1. 停后端
$c = Get-NetTCPConnection -LocalPort 8085 -State Listen -ErrorAction SilentlyContinue
if ($c) {
  Stop-Process -Id $c[0].OwningProcess -Force
  Start-Sleep -Seconds 5
  Write-Output "后端已停止"
}

# 2. 生成还原 SQL
$rows = Get-Content -LiteralPath $snap -Raw -Encoding UTF8 | ConvertFrom-Json
$lines = New-Object System.Collections.Generic.List[string]
foreach ($r in $rows) {
  $star = if ($r.starred) { 'TRUE' } else { 'FALSE' }
  $lines.Add("UPDATE NEWS_ARTICLE SET VIEW_COUNT=$($r.viewCount), LIKED_COUNT=$($r.likedCount), STARRED=$star WHERE ID=$($r.id);")
}
$sql = ($lines -join "`n")
$sqlFile = Join-Path $root 'video_work\restore.sql'
$sql | Out-File -LiteralPath $sqlFile -Encoding ASCII
Write-Output "已生成 $($lines.Count) 条还原语句"

# 3. 执行
Push-Location $be
$out = & $java -cp $h2 org.h2.tools.RunScript -url 'jdbc:h2:file:./data/newspulse_db' -user sa -script $sqlFile 2>&1
Pop-Location
Write-Output ($out | Select-Object -Last 3 | Out-String).Trim()

# 4. 重启后端（关闭定时爬虫）
if (-not $NoRestart) {
  $log = Join-Path $be 'run-backend.log'
  Start-Process -FilePath $java -ArgumentList @(
    '-Dapp.crawler.schedule-enabled=false',
    '-jar', 'target\news-crawler-backend-1.0.0.jar'
  ) -WorkingDirectory $be -RedirectStandardOutput $log -RedirectStandardError "$log.err" -WindowStyle Hidden
  Start-Sleep -Seconds 22
  $ok = Get-NetTCPConnection -LocalPort 8085 -State Listen -ErrorAction SilentlyContinue
  if ($ok) { Write-Output "后端已重启" } else { Write-Output "后端启动失败"; Get-Content "$log.err" -Tail 10 }
}

# 5. 校验
try {
  $s = Invoke-RestMethod -Uri 'http://localhost:8085/api/news/stats' -TimeoutSec 20
  Write-Output "校验: 文章=$($s.data.totalArticles) 阅读=$($s.data.totalViews) 点赞=$($s.data.totalLikes) 收藏=$($s.data.totalStarred) 栏目=$($s.data.activeSources)"
} catch { Write-Output "校验失败: $($_.Exception.Message)" }
