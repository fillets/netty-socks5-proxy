@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0.."

REM jpackage --type exe on JDK 17+ uses WiX (candle.exe + light.exe), NOT Inno Setup.
REM For a single installer when you only have Inno: use scripts\package-inno-installer.bat

if "%JAVA_HOME%"=="" (
    echo [ERROR] Set JAVA_HOME to a JDK installation ^(e.g. JDK 21^).
    exit /b 1
)
if not exist "%JAVA_HOME%\bin\jpackage.exe" (
    echo [ERROR] jpackage.exe not found under %%JAVA_HOME%%\bin
    exit /b 1
)

if not "%WIX%"=="" (
    set "PATH=%WIX%;%PATH%"
)
if not "%WIX3%"=="" (
    set "PATH=%WIX3%;%PATH%"
)

REM Common WiX 3 install locations if not on PATH
if exist "C:\Program Files (x86)\WiX Toolset v3.14\bin\candle.exe" (
    set "PATH=C:\Program Files (x86)\WiX Toolset v3.14\bin;%PATH%"
)
if exist "C:\Program Files (x86)\WiX Toolset v3.11\bin\candle.exe" (
    set "PATH=C:\Program Files (x86)\WiX Toolset v3.11\bin;%PATH%"
)

where candle.exe >nul 2>&1
if errorlevel 1 (
    echo [ERROR] WiX not found ^(need candle.exe and light.exe on PATH^).
    echo Install WiX Toolset 3.11+ from https://wixtoolset.org/docs/wix3/ ^(or winget: WiXToolset.WiXToolset^)
    echo Then add the WiX \bin folder to PATH, or set WIX to that folder, e.g.:
    echo   set "WIX=C:\Program Files ^(x86^)\WiX Toolset v3.14\bin"
    echo.
    echo If you only have Inno Setup, use: scripts\package-inno-installer.bat
    exit /b 1
)
where light.exe >nul 2>&1
if errorlevel 1 (
    echo [ERROR] light.exe not on PATH ^(WiX incomplete install?^).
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
echo [ERROR] Maven ^(mvn^) not found. Set MVN_CMD or add mvn to PATH.
exit /b 1

:mvn_ok
echo [1/3] Maven package...
call "%MVN_EXE%" -q -DskipTests package
if errorlevel 1 exit /b 1

if not exist "target\netty-socks5-proxy-1.0.0.jar" (
    echo [ERROR] target\netty-socks5-proxy-1.0.0.jar missing.
    exit /b 1
)

set "JPKG_IN=dist\jpackage-input"
set "JPKG_OUT=dist\installer"
if exist "%JPKG_OUT%" rmdir /s /q "%JPKG_OUT%"
mkdir "%JPKG_IN%" 2>nul
copy /Y "target\netty-socks5-proxy-1.0.0.jar" "%JPKG_IN%\" >nul

echo [2/3] jpackage --type exe ^(WiX-based installer^)...
"%JAVA_HOME%\bin\jpackage.exe" ^
  --type exe ^
  --input "%JPKG_IN%" ^
  --name NettySocks5Proxy ^
  --main-jar netty-socks5-proxy-1.0.0.jar ^
  --main-class com.nettyproxy.socks5.Socks5Proxy ^
  --dest "%JPKG_OUT%" ^
  --app-version 1.0.0 ^
  --vendor nettyproxy ^
  --win-console ^
  --win-dir-chooser ^
  --java-options "-Xmx256m"

if errorlevel 1 (
    echo [ERROR] jpackage failed.
    exit /b 1
)

echo.
echo [3/3] Done. See dist\installer\ for the generated .exe installer.
exit /b 0
