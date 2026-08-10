@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0.."

REM Requires JDK 17+ with jpackage (same JDK as JAVA_HOME)
if "%JAVA_HOME%"=="" (
    echo [ERROR] Set JAVA_HOME to a JDK installation ^(e.g. JDK 21^).
    exit /b 1
)
if not exist "%JAVA_HOME%\bin\jpackage.exe" (
    echo [ERROR] jpackage.exe not found under %%JAVA_HOME%%\bin
    echo         Install JDK 17 or newer ^(full JDK, not JRE-only^).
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
echo [ERROR] Maven ^(mvn^) not found. Add Maven to PATH, or set MVN_CMD to mvn.cmd full path.
exit /b 1

:mvn_ok
echo [1/3] Maven package...
call "%MVN_EXE%" -q -DskipTests package
if errorlevel 1 exit /b 1

if not exist "target\netty-socks5-proxy-1.0.0.jar" (
    echo [ERROR] target\netty-socks5-proxy-1.0.0.jar missing. Check pom finalName / shade plugin.
    exit /b 1
)

set "JPKG_IN=dist\jpackage-input"
if exist "dist\NettySocks5Proxy" rmdir /s /q "dist\NettySocks5Proxy"
if exist "%JPKG_IN%" rmdir /s /q "%JPKG_IN%"
mkdir "%JPKG_IN%"
copy /Y "target\netty-socks5-proxy-1.0.0.jar" "%JPKG_IN%\" >nul

echo [2/3] jpackage app-image ^(bundled runtime + .exe^)...
"%JAVA_HOME%\bin\jpackage.exe" ^
  --type app-image ^
  --input "%JPKG_IN%" ^
  --name NettySocks5Proxy ^
  --main-jar netty-socks5-proxy-1.0.0.jar ^
  --main-class com.nettyproxy.socks5.Socks5Proxy ^
  --dest dist ^
  --app-version 1.0.0 ^
  --vendor "nettyproxy" ^
  --copyright "Apache-2.0 style / project license" ^
  --win-console ^
  --java-options "-Xmx256m"

if errorlevel 1 (
    echo [ERROR] jpackage failed.
    exit /b 1
)

echo.
echo [3/3] Done.
echo   Launcher: dist\NettySocks5Proxy\NettySocks5Proxy.exe
echo   ^(Folder contains embedded runtime; distribute the whole NettySocks5Proxy directory.^)
exit /b 0
