@echo off
cd /d "%~dp0"
set GRADLE_OPTS=-Djava.net.preferIPv4Stack=true
call gradlew.bat bootRun --console=plain
