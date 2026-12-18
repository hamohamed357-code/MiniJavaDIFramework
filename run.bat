@echo off
setlocal EnableExtensions EnableDelayedExpansion

cd /d "%~dp0"

if not exist "%JAVA_HOME%\bin\javac.exe" (
    if exist "C:\Program Files\Java\jdk-22\bin\javac.exe" (
        set "JAVA_HOME=C:\Program Files\Java\jdk-22"
    )
)

set "MVN_CMD="
where mvn >nul 2>&1
if !ERRORLEVEL!==0 (
    set "MVN_CMD=mvn"
) else if exist "%USERPROFILE%\.m2\tools\apache-maven-3.9.9\bin\mvn.cmd" (
    set "MVN_CMD=%USERPROFILE%\.m2\tools\apache-maven-3.9.9\bin\mvn.cmd"
)

if "!MVN_CMD!"=="" (
    echo Error: Maven ^(mvn^) was not found in PATH or "%USERPROFILE%\.m2\tools\apache-maven-3.9.9".
    pause
    exit /b 1
)

if not "%~1"=="" goto :cli_mode

:menu
cls
echo ==================================================
echo   Mini Java DI Framework - Launcher
echo ==================================================
echo Project: %CD%
echo Maven:   !MVN_CMD!
echo Java:    !JAVA_HOME!
echo.
echo   [1] Run Demo Application
echo   [2] Run Automated Tests (36 JUnit 5 tests)
echo   [3] Build and Package JAR
echo   [4] Open Project in VS Code
echo   [5] Open Terminal in Project Folder
echo   [6] Exit
echo.
choice /c 123456 /n /m "Select an option (1-6): "
set "PICK=!ERRORLEVEL!"

if "!PICK!"=="1" (
    echo.
    call :run_action demo
    echo.
    echo [Demo finished with exit code !ERRORLEVEL!]
    pause
    goto :menu
)
if "!PICK!"=="2" (
    echo.
    call :run_action test
    echo.
    echo [Tests finished with exit code !ERRORLEVEL!]
    pause
    goto :menu
)
if "!PICK!"=="3" (
    echo.
    call :run_action package
    echo.
    echo [Package build finished with exit code !ERRORLEVEL!]
    pause
    goto :menu
)
if "!PICK!"=="4" (
    call :run_action ide
    goto :menu
)
if "!PICK!"=="5" (
    start "MiniJavaDIFramework Terminal" cmd /k "cd /d "%CD%""
    goto :menu
)
if "!PICK!"=="6" exit /b 0
goto :menu

:cli_mode
call :run_action "%~1"
exit /b !ERRORLEVEL!

:run_action
set "ACTION=%~1"
if /I "!ACTION!"=="demo" (
    call "!MVN_CMD!" -q exec:java
    exit /b !ERRORLEVEL!
)
if /I "!ACTION!"=="test" (
    call "!MVN_CMD!" clean test
    exit /b !ERRORLEVEL!
)
if /I "!ACTION!"=="package" (
    call "!MVN_CMD!" clean package
    exit /b !ERRORLEVEL!
)
if /I "!ACTION!"=="ide" (
    where code >nul 2>&1
    if !ERRORLEVEL!==0 (
        start "" code "%~dp0"
        exit /b 0
    ) else (
        echo VS Code ^('code'^) not found in PATH. Project directory: "%~dp0"
        pause
        exit /b 1
    )
)
echo Usage: run.bat [demo^|test^|package^|ide]
exit /b 1
