@echo off
chcp 65001 >nul
REM ============================================================
REM  V2 MSI 安装包构建脚本
REM  依赖: JDK 17 (jpackage) + WiX Toolset 3.x
REM ============================================================
setlocal

set "JAVA_HOME=C:\Program Files\Zulu\zulu-17"
set "PATH=%JAVA_HOME%\bin;%PATH%"

echo === Step 1: 构建 Fat JAR ===
call mvnw.cmd package -DskipTests -q
if errorlevel 1 (
    echo ERROR: Maven build failed
    exit /b 1
)

echo === Step 2: 准备 jpackage 输入 ===
set "INPUT_DIR=dist\jpackage-input"
if exist "%INPUT_DIR%" rmdir /s /q "%INPUT_DIR%"
mkdir "%INPUT_DIR%"
copy /Y "target\fatigue-detection-camera-1.0-SNAPSHOT.jar" "%INPUT_DIR%\"

echo === Step 3: 生成 MSI ===
jpackage ^
    --type msi ^
    --name "FatigueDetection" ^
    --app-version 2.0.0 ^
    --input "%INPUT_DIR%" ^
    --main-jar "fatigue-detection-camera-1.0-SNAPSHOT.jar" ^
    --main-class "com.fatigue.Launcher" ^
    --dest "dist\v2-msi" ^
    --icon "dist\icon.ico" ^
    --win-menu ^
    --win-shortcut ^
    --win-dir-chooser ^
    --win-upgrade-uuid "B4E8F6A2-3C5D-4E8F-9A1B-2C3D4E5F6A7B" ^
    --java-options "-Dfile.encoding=UTF-8"

if errorlevel 1 (
    echo ERROR: jpackage failed
    rmdir /s /q "%INPUT_DIR%" 2>nul
    exit /b 1
)

REM 清理临时输入目录
rmdir /s /q "%INPUT_DIR%" 2>nul

echo === 构建完成 ===
dir "dist\v2-msi\*.msi"
echo Done!

endlocal
