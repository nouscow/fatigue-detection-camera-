@echo off
chcp 65001 >nul 2>&1
title Fatigue Detection Camera
cd /d "%~dp0"

echo ============================================
echo   Fatigue Detection Camera Starting...
echo ============================================
echo.

set "JAR="
for %%f in ("%~dp0fatigue-detection-camera-*.jar") do set "JAR=%%~f"

if "%JAR%"=="" (
    echo [ERROR] fatigue-detection-camera-*.jar not found.
    echo Please make sure this script is in the same directory as the jar file.
    echo.
    pause
    exit /b 1
)

java -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java not found. Please install JDK 17+ and add java to PATH.
    echo Download: https://learn.microsoft.com/java/openjdk/download
    echo.
    pause
    exit /b 1
)

echo JAR: %JAR%
echo.

java ^
  --enable-native-access=ALL-UNNAMED ^
  --add-opens java.base/java.lang=ALL-UNNAMED ^
  --add-opens java.base/java.lang.reflect=ALL-UNNAMED ^
  --add-opens jdk.unsupported/sun.misc=ALL-UNNAMED ^
  -Dfile.encoding=UTF-8 ^
  -Dstdout.encoding=UTF-8 ^
  -Dstderr.encoding=UTF-8 ^
  -jar "%JAR%"

echo.
echo ============================================
echo   Application exited.
echo ============================================
pause