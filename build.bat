@echo off
REM Compiles everything in src into the out folder.
if exist out rmdir /s /q out
mkdir out
dir /s /b src\*.java > sources.txt
javac -d out -cp "lib/*" @sources.txt
set RESULT=%ERRORLEVEL%
del sources.txt
if %RESULT% neq 0 (
    echo Build FAILED.
    exit /b %RESULT%
)
echo Build OK. Run it with run.bat
