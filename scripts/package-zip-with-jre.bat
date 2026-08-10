@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0.."

REM Build jpackage app-image (bundled runtime) then zip the whole folder for distribution.

if "%JAVA_HOME%"=="" (
    echo [ERROR] Set JAVA_HOME to a JDK with jpackage.
    exit /b 1
)

echo [1/2] Build app-image with bundled JRE...
call "%~dp0package-exe.bat"
if errorlevel 1 exit /b 1

if not exist "dist\NettySocks5Proxy\NettySocks5Proxy.exe" (
    echo [ERROR] dist\NettySocks5Proxy\NettySocks5Proxy.exe missing after jpackage.
    exit /b 1
)

set "ZIP_NAME=NettySocks5Proxy-1.0.0-windows-with-jre.zip"
set "ZIP_PATH=dist\%ZIP_NAME%"
if exist "%ZIP_PATH%" del /f /q "%ZIP_PATH%"

echo [2/2] Compressing dist\NettySocks5Proxy -^> %ZIP_PATH% ...
powershell -NoProfile -Command ^
  "Compress-Archive -Path 'dist\NettySocks5Proxy' -DestinationPath '%ZIP_PATH%' -Force"
if errorlevel 1 (
    echo [ERROR] Compress-Archive failed.
    exit /b 1
)

echo.
echo Done.
echo   Zip: %ZIP_PATH%
echo   Unzip and run NettySocks5Proxy\NettySocks5Proxy.exe ^(no separate JRE install needed^).
exit /b 0
