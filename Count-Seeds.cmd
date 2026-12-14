@echo off
pwsh.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Control.ps1" count
set "ec=%errorlevel%"
pause
exit /b %ec%
