# ============================================================
# webgrade 冒烟回归矩阵（PowerShell）
# ============================================================
$base = 'http://localhost:8080/webgrade'
$pass = 0; $fail = 0
function Check($name, $cond, $detail) {
    if ($cond) { $script:pass++; Write-Output ("[PASS] " + $name) }
    else { $script:fail++; Write-Output ("[FAIL] " + $name + "  <-- " + $detail) }
}

# 1. 登录页 200
$r = Invoke-WebRequest -UseBasicParsing -Uri "$base/login" -TimeoutSec 10
Check "GET /login -> 200" ($r.StatusCode -eq 200) $r.StatusCode

# 2. 验证码图片
$r = Invoke-WebRequest -UseBasicParsing -Uri "$base/captcha" -TimeoutSec 10
Check "GET /captcha -> 200 image" ($r.StatusCode -eq 200 -and $r.Headers['Content-Type'] -match 'image') $r.Headers['Content-Type']

# 3. 未登录访问受保护页 -> 302 /login
try {
    $r = Invoke-WebRequest -UseBasicParsing -Uri "$base/students" -MaximumRedirection 0 -TimeoutSec 10 -ErrorAction Stop
    Check "GET /students(未登录) -> 302" ($r.StatusCode -eq 302) $r.StatusCode
} catch {
    $resp = $_.Exception.Response
    Check "GET /students(未登录) -> 302" ($resp -and [int]$resp.StatusCode -eq 302) "no redirect"
}

# 4. POST /login 无 CSRF token -> 403（CsrfTokenFilter）
try {
    $r = Invoke-WebRequest -UseBasicParsing -Uri "$base/login" -Method POST -Body @{act='login';username='admin';password='Admin@123'} -MaximumRedirection 0 -TimeoutSec 10
    Check "POST /login 无CSRF -> 403" ($r.StatusCode -eq 403) $r.StatusCode
} catch {
    $resp = $_.Exception.Response
    Check "POST /login 无CSRF -> 403" ($resp -and [int]$resp.StatusCode -eq 403) "status=$([int]$resp.StatusCode)"
}

# 5. 静态资源
$r = Invoke-WebRequest -UseBasicParsing -Uri "$base/static/css/app.css" -TimeoutSec 10
Check "GET /static/css/app.css -> 200" ($r.StatusCode -eq 200) $r.StatusCode

# 6. 带 CSRF 的错误验证码登录 -> 302 回登录页（验证码拦截生效）
$sess = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$r0 = Invoke-WebRequest -UseBasicParsing -Uri "$base/login" -WebSession $sess -TimeoutSec 10
$csrf = ($r0.Content | Select-String -Pattern 'name="_csrf" content="([^"]+)"').Matches[0].Groups[1].Value
try {
    $r = Invoke-WebRequest -UseBasicParsing -Uri "$base/login" -Method POST -WebSession $sess `
        -Body @{act='login';username='admin';password='Admin@123';captcha='zzzz';_csrf=$csrf} `
        -MaximumRedirection 0 -TimeoutSec 10
    Check "错误验证码登录 -> 302 拒绝" ($r.StatusCode -eq 302) $r.StatusCode
} catch {
    $resp = $_.Exception.Response
    $code = if ($resp) { [int]$resp.StatusCode } else { 0 }
    Check "错误验证码登录 -> 302 拒绝" ($code -eq 302) "status=$code"
}

# 7. 未登录 AJAX /api/ -> 401
try {
    $r = Invoke-WebRequest -UseBasicParsing -Uri "$base/api/notify/unread" -MaximumRedirection 0 -TimeoutSec 10
    Check "GET /api/notify(未登录) -> 401" ($r.StatusCode -eq 401) $r.StatusCode
} catch {
    $resp = $_.Exception.Response
    $code = if ($resp) { [int]$resp.StatusCode } else { 0 }
    Check "GET /api/notify(未登录) -> 401" ($code -eq 401) "status=$code"
}

Write-Output ("====== SMOKE RESULT: PASS=" + $pass + " FAIL=" + $fail + " ======")
