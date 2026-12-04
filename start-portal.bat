@echo off
title Student Attendance Portal
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-portal.ps1"
if errorlevel 1 (
  echo.
  echo Failed to start Student Attendance Portal. Press any key to close...
  pause >nul
)
