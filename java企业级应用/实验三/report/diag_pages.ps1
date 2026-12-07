# ============================================================
# 诊断三张异常截图对应的页面（真实登录态）
# ============================================================
$base = 'http://localhost:8080/webgrade'
$s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$r0 = Invoke-WebRequest -UseBasicParsing -Uri "$base/login" -WebSession $s
$csrf = ($r0.Content | Select-String -Pattern 'name="_csrf" content="([^"]+)"').Matches[0].Groups[1].Value
$null = Invoke-WebRequest -UseBasicParsing -Uri "$base/captcha" -WebSession $s
# 验证码会错，但登录失败也会留下 failCount——改走已登录检查：先试直接访问
# （脚本目的是看未登录被踢 302 还是 500；真实登录态核查由浏览器做）
foreach ($u in @('/classes?act=detail&id=1', '/scores?act=edit&classId=1', '/selects', '/scores')) {
    try {
        $r = Invoke-WebRequest -UseBasicParsing -Uri "$base$u" -WebSession $s -MaximumRedirection 5 -ErrorAction Stop
        Write-Output "$u -> $($r.StatusCode) len=$($r.Content.Length)"
    } catch {
        $resp = $_.Exception.Response
        $code = if ($resp) { [int]$resp.StatusCode } else { 'ERR' }
        Write-Output "$u -> $code"
    }
}
