@echo off
setlocal enabledelayedexpansion

set "OUT_DIR=build\classes"
set "JAR_NAME=digital-debug-probe.jar"

:: 1. Respect DIGITAL_JAR if already set in the environment
if defined DIGITAL_JAR if exist "%DIGITAL_JAR%" goto :found

:: 2. Check if Digital.exe or Digital.jar is on system PATH
for %%I in (Digital.jar Digital.exe) do (
    if not "%%~$PATH:I"=="" (
        set "CANDIDATE=%%~dp$PATH:I\Digital.jar"
        if exist "!CANDIDATE!" (
            set "DIGITAL_JAR=!CANDIDATE!"
            goto :found
        )
    )
)

:: 3. Check common installation folders
for %%D in (
    "%ProgramFiles%\Digital"
    "%ProgramFiles(x86)%\Digital"
    "%LOCALAPPDATA%\Digital"
    "%USERPROFILE%\Digital"
    "%USERPROFILE%\Documents\Digital"
    "%USERPROFILE%\Documents\Logic Simulator\Digital"
) do (
    if exist "%%~D\Digital.jar" (
        set "DIGITAL_JAR=%%~D\Digital.jar"
        goto :found
    )
)

:: 4. Fallback: Search user's Documents and Downloads folders for Digital.jar
for %%R in ("%USERPROFILE%\Documents" "%USERPROFILE%\Downloads") do (
    if exist "%%~R" (
        for /f "delims=" %%F in ('dir /b /s "%%~R\Digital.jar" 2^>nul') do (
            set "DIGITAL_JAR=%%F"
            goto :found
        )
    )
)

echo Error: Could not locate Digital.jar automatically.
echo Please set DIGITAL_JAR before running build.bat, e.g.:
echo   set "DIGITAL_JAR=C:\Path\To\Digital\Digital.jar"
exit /b 1

:found
echo Using Digital.jar: %DIGITAL_JAR%

if not exist lib mkdir lib
copy /y "%DIGITAL_JAR%" "lib\Digital.jar" >nul

if exist build rmdir /s /q build
mkdir "%OUT_DIR%"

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
