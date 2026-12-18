@echo off
setlocal
cd /d "%~dp0"
set "JAVA_HOME=C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot"
set "PATH=%JAVA_HOME%\bin;%PATH%"
set "RUNECLASH_LAUNCH_DIR=%CD%"
start "" /b "%JAVA_HOME%\bin\javaw.exe" -Xmx1g -cp ".;%USERPROFILE%\.rsprox\launcher\repository\*" CastleClient >client.log 2>&1
