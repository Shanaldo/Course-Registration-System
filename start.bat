@echo off
REM ==========================================================
REM  One-click start: MySQL (USBWebserver) first, then the app.
REM  1. Starts USBWebserver if MySQL isn't already running
REM  2. Waits until MySQL is accepting connections
REM  3. Compiles the code and runs the program
REM ==========================================================
setlocal
cd /d "%~dp0"

set "USBWS_DIR=%~dp0USBWebserver v8.6"
set "PORT=3307"
set "MAX_WAIT=30"

REM ---- Is MySQL already running? ----
netstat -an | find ":%PORT% " | find "LISTENING" >nul
if %errorlevel%==0 (
    echo MySQL is already running on port %PORT%.
    goto build
)

REM ---- Find and start USBWebserver ----
set "USBWS="
for %%F in ("%USBWS_DIR%\usbwebserver*.exe") do set "USBWS=%%~fF"
if not defined USBWS (
    echo Could not find USBWebserver in "%USBWS_DIR%".
    echo Make sure the "USBWebserver v8.6" folder is next to this file.
    pause
    exit /b 1
)
echo Starting USBWebserver...
start "" "%USBWS%"

REM ---- Wait for MySQL to start listening ----
set /a WAITED=0
:wait
netstat -an | find ":%PORT% " | find "LISTENING" >nul
if %errorlevel%==0 goto ready
if %WAITED% geq %MAX_WAIT% (
    echo MySQL did not start within %MAX_WAIT% seconds.
    echo Check the USBWebserver window: MySQL should be running on port %PORT%.
    pause
    exit /b 1
)
timeout /t 1 /nobreak >nul
set /a WAITED+=1
goto wait

:ready
echo MySQL is running on port %PORT%.

REM ---- Compile and run ----
:build
call build.bat
if errorlevel 1 (
    pause
    exit /b 1
)
echo.
java -cp "out;lib/*" app.Main
pause
