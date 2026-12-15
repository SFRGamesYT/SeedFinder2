@echo off
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Control.ps1" count
set "ec=%errorlevel%"
pause
exit /b %ec%
