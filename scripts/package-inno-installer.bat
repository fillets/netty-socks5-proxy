@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0.."

REM One installer .exe using Inno Setup (no WiX). Builds app-image first, then ISCC packs dist\NettySocks5Proxy.

if not "%INNO_SETUP%"=="" (
    set "PATH=%INNO_SETUP%;%PATH%"
)

where iscc >nul 2>&1
if errorlevel 1 (
    echo [ERROR] ISCC.exe ^(Inno Setup^) not on PATH.
    echo Install Inno Setup 6+ and set:
    echo   set "INNO_SETUP=C:\Program Files ^(x86^)\Inno Setup 6"
    exit /b 1
)

if not "%MVN_CMD%"=="" (
    set "MVN_EXE=%MVN_CMD%"
    goto :mvn_ok
)
where mvn >nul 2>&1
if not errorlevel 1 (
    set "MVN_EXE=mvn"
    goto :mvn_ok
)
echo [ERROR] Maven not found. Set MVN_CMD or add mvn to PATH.
exit /b 1

:mvn_ok
if "%JAVA_HOME%"=="" (
    echo [ERROR] Set JAVA_HOME for jpackage ^(app-image step^).
    exit /b 1
)

echo [1/3] Build fat JAR + app-image ^(jpackage^)...
call "%~dp0package-exe.bat"
if errorlevel 1 exit /b 1

if not exist "dist\NettySocks5Proxy\NettySocks5Proxy.exe" (
    echo [ERROR] dist\NettySocks5Proxy\NettySocks5Proxy.exe missing after package-exe.bat
    exit /b 1
)

if not exist "dist\inno-installer" mkdir "dist\inno-installer"

echo [2/3] Inno Setup compile packaging\NettySocks5Proxy.iss ...
iscc "packaging\NettySocks5Proxy.iss"
if errorlevel 1 (
    echo [ERROR] ISCC failed.
    exit /b 1
)

echo.
echo [3/3] Done.
echo   Installer: dist\inno-installer\NettySocks5Proxy-Setup-1.0.0.exe
echo   ^(Exact filename matches AppVersion in packaging\NettySocks5Proxy.iss^)
exit /b 0
