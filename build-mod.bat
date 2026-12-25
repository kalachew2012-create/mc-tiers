@echo off
chcp 65001 >nul
title Сборка MC Tiers Bot Test (.jar)
echo === Авто-сборка MC Tiers Bot Test (Fabric 1.21.11) ===
echo Никакого GitHub не нужно — скрипт сам скачает Java 21 и Gradle, если их нет.
echo.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0build-mod.ps1"
if errorlevel 1 (
  echo.
  echo [Ошибка] Не удалось собрать .jar. Посмотри текст выше.
  pause
  exit /b 1
)
echo.
pause
