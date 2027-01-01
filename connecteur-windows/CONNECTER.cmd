@echo off
if not exist "%~dp0connecter.ps1" goto :nofolder
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0connecter.ps1"
pause
exit /b
:nofolder
echo Faites un clic droit sur le zip, puis "Extraire tout", et relancez CONNECTER.cmd.
pause
