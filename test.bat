@echo off
REM Compiles the program and runs the model tests (no database needed).
call build.bat
if errorlevel 1 exit /b 1
javac -d out -cp "out;lib/*" test\ModelTests.java
java -cp "out;lib/*" ModelTests
pause
