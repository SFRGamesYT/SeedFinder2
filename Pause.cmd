@echo off
pwsh.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Control.ps1" pause
set "ec=%errorlevel%"

exit /b %ec%
