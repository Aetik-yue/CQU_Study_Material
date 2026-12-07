@echo off
echo Stopping GradeCloud microservices on ports 8080, 8081, 8082, 8083, 8761 ...
powershell -NoProfile -Command "foreach($p in @(8080,8081,8082,8083,8761)){ Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.OwningProcess -Force -ErrorAction SilentlyContinue; Write-Host ('Stopped PID ' + $_.OwningProcess + ' on port ' + $p) } }"
echo [OK] All microservice processes stopped.
