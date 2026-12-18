@echo off
setlocal
cd /d "%~dp0rsprox\colony"
set "JAVA_HOME=C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot"
set "COLONY_LAUNCH_DIR=%CD%"
set "RUNECLASH_LAUNCH_DIR="
start "" /b "%JAVA_HOME%\bin\javaw.exe" -Xmx1g -cp ".;..;%USERPROFILE%\.rsprox\launcher\repository\*" ColonyClient >client.log 2>&1
