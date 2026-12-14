@echo off
pwsh.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Control.ps1" menu
set "ec=%errorlevel%"
pause
exit /b %ec%
