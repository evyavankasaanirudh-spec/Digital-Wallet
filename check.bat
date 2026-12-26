@echo off
cd /d "%~dp0"
if not exist build mkdir build
javac --release 21 -encoding UTF-8 -d build src\*.java
if errorlevel 1 exit /b 1
java -cp build ContractChecks
