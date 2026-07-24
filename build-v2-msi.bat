@echo off
chcp 65001 >nul
REM ============================================================
REM  V2 MSI 安装包构建脚本
REM  
REM  V2 特性：启动时自动搜索系统中已有的模型文件，
REM           找到后创建 .lnk 快捷方式链接，避免重复下载大文件。
REM  
REM  依赖:
REM    - JDK 17 (jpackage 用于生成 MSI)
REM    - WiX Toolset 3.x (jpackage 的 MSI 后端，需在 PATH 中)
REM    - Maven (通过 mvnw.cmd 调用)
REM  
REM  输出: dist/v2-msi/FatigueDetection-2.0.0.msi
REM ============================================================
setlocal

set "JAVA_HOME=C:\Program Files\Zulu\zulu-17"
set "PATH=%JAVA_HOME%\bin;%PATH%"

echo === Step 1: 构建 Fat JAR（包含所有依赖的可执行 JAR） ===
call mvnw.cmd package -DskipTests -q
if errorlevel 1 (
    echo ERROR: Maven build failed
    exit /b 1
)

echo === Step 2: 准备 jpackage 输入目录（仅放入 fat JAR） ===
set "INPUT_DIR=dist\jpackage-input"
if exist "%INPUT_DIR%" rmdir /s /q "%INPUT_DIR%"
mkdir "%INPUT_DIR%"
copy /Y "target\fatigue-detection-camera-3.0-SNAPSHOT.jar" "%INPUT_DIR%\"

echo === Step 3: 调用 jpackage 生成 MSI 安装包 ===
REM --win-menu: 添加开始菜单快捷方式
REM --win-shortcut: 添加桌面快捷方式
REM --win-dir-chooser: 安装时允许用户选择安装目录
REM --win-upgrade-uuid: 升级码，相同 UUID 的安装包可覆盖升级而非重复安装
jpackage ^
    --type msi ^
    --name "FatigueDetection" ^
    --app-version 2.0.0 ^
    --input "%INPUT_DIR%" ^
    --main-jar "fatigue-detection-camera-3.0-SNAPSHOT.jar" ^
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

REM 清理临时输入目录（jpackage 已完成，不再需要）
rmdir /s /q "%INPUT_DIR%" 2>nul

echo === 构建完成 ===
dir "dist\v2-msi\*.msi"
echo Done! MSI 安装包已生成在 dist\v2-msi\ 目录下

endlocal
