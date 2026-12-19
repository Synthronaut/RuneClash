@echo off
setlocal
cd /d "%~dp0"
echo Phase 0 will build twice and open disposable game windows for client checks.
echo Keep the desktop unlocked and leave the test windows alone.
python -B tools\phase0\run.py all
set "rc=%ERRORLEVEL%"
if "%rc%"=="0" (echo All requested checks passed.) else (echo Some checks failed or could not run. See the report or error above.)
pause
exit /b %rc%
