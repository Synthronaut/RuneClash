@echo off
setlocal
cd /d "%~dp0game"
set "ENGINE=%USERPROFILE%\Tools\Godot\Godot_v4.8-stable_mono_win64\Godot_v4.8-stable_mono_win64.exe"
if not exist "%ENGINE%" (
  echo Godot 4.8 .NET was not found. Open game\scenes\CachePreview.tscn in the Godot .NET editor.
  pause
  exit /b 1
)
if not exist ".godot\mono\temp\bin\Debug\RuneClash.dll" (
  dotnet build || exit /b 1
)
"%ENGINE%" --path . --rendering-method gl_compatibility --scene res://scenes/CachePreview.tscn %*
