@echo off
REM Runs the app. Needs config.properties in this folder and the MySQL
REM Connector/J jar in lib.
java -cp "out;lib/*" app.Main
