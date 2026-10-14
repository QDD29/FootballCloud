@echo off
setlocal
title Football Cloud - Start Services
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0FootballCloud\tools\start_all.ps1"
set "FC_EXIT=%ERRORLEVEL%"
echo.
if not "%FC_EXIT%"=="0" echo Startup failed. Please keep this window for troubleshooting.
if /I not "%~1"=="--no-pause" pause
exit /b %FC_EXIT%
