@echo off
title SnapFind - keep this window open
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start.ps1" -Accounts
echo.
echo SnapFind has stopped. You can close this window.
pause >nul
