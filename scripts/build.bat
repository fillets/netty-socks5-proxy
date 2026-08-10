@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0.."

if not "%MVN_CMD%"=="" (
    set "MVN_EXE=%MVN_CMD%"
    goto :mvn_ok
)
where mvn >nul 2>&1
if not errorlevel 1 (
    set "MVN_EXE=mvn"
    goto :mvn_ok
)
echo [ERROR] Maven ^(mvn^) not found. Add Maven to PATH, or set MVN_CMD to mvn.cmd full path.
echo Example: set "MVN_CMD=C:\Program Files\JetBrains\IntelliJ IDEA 2025.3.4\plugins\maven\lib\maven3\bin\mvn.cmd"
exit /b 1

:mvn_ok
echo Building netty-socks5-proxy-1.0.0...
call "%MVN_EXE%" -q -DskipTests package
if errorlevel 1 exit /b 1

echo.
echo OK: target\netty-socks5-proxy-1.0.0.jar
exit /b 0
