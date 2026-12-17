@echo off
setlocal

set DIGITAL_JAR=C:/Users/dclin/Documents/Logic Simulator/Digital/Digital.jar
set OUT_DIR=build\classes
set JAR_NAME=digital-debug-probe.jar

if exist build rmdir /s /q build
mkdir %OUT_DIR%

javac -source 1.8 -target 1.8 -cp "%DIGITAL_JAR%" -d "%OUT_DIR%" src\com\customcpu\debug\*.java
if %errorlevel% neq 0 (
    echo Compilation failed!
    exit /b %errorlevel%
)

jar cfm "%JAR_NAME%" MANIFEST.MF -C "%OUT_DIR%" .
if %errorlevel% neq 0 (
    echo JAR packaging failed!
    exit /b %errorlevel%
)

echo Built %JAR_NAME% successfully!
