#!/usr/bin/env bash
set -e
echo "=== Сборка MC Tiers Bot Test (Fabric 1.21.11) ==="
command -v java >/dev/null || { echo "Установи Java 21 (JDK 21)!"; exit 1; }
command -v gradle >/dev/null || { echo "Установи Gradle или загрузи папку на GitHub (.github/workflows/build.yml соберёт .jar автоматически)."; exit 1; }
gradle build
echo "[Готово] Файл мода: build/libs/mctiers-1.0.0.jar"
