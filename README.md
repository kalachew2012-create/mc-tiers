# MC Tiers Bot Test (Minecraft 1.21.11 Fabric)

Полноценный мод в стиле **MC Tiers** для одиночной и серверной практики на ботах.

## ВАЖНО: не клади .zip в папку mods!
Minecraft читает только готовый файл **`mctiers-1.0.0.jar`**.
Собранный `.jar` можно получить двумя способами:

### Способ 1 — На своём ПК (Windows)
1. Установи **Java 21 (JDK 21)** и **Gradle** (`winget install Gradle.Gradle`).
2. Распакуй этот архив и запусти **`build-mod.bat`**.
3. Возьми готовый файл `build/libs/mctiers-1.0.0.jar` и положи в `.minecraft/mods/`.

### Способ 2 — Через GitHub (без установки Java)
1. Загрузи содержимое этого архива в любой репозиторий на GitHub.
2. Открой вкладку **Actions** → **Build MC Tiers Mod JAR** → скачай готовый `.jar`.

### Куда положить киты
Скачай отдельный архив **китов** кнопкой **«Скачать киты»** и распакуй папку `mctiers` внутрь `.minecraft/config/` (получится `.minecraft/config/mctiers/kits/*.json`).

## Режимы (10)
Vanilla, Sword, Netherite, DiaPot, UHC, SMP, OP, Mace, Axe, **SpearMace**.

## Команды
- `/mctiers test <режим>` — запросить дуэль у тестера этого режима
- `/mctiers testplayer <ник> <режим>` — **Режим тестера** (доступен с **LT3+**): кинуть дуэль другому игроку
- `/mctiers duel <режим> [тир]` — тренировочная дуэль против бота (LT5–HT1) без влияния на тир и очки
- `/mctiers accept` / `/mctiers decline` — вызываются автоматически по клику на кнопки в чате
- `/mctiers testers [режим]` — активные тестеры и запасная смена
- `/mctiers rotatetester [режим]` — вручную сменить смену тестеров
- `/mctiers kit edit <режим>` — получить текущий набор на спавне
- `/mctiers kit save <режим>` — сохранить в `config/mctiers/kits/<режим>.json`

## Исправленные ошибки запуска 1.21.11
- Заменён `getGameProfile().getName()` → `getName().getString()` (совместимость с Authlib 7 / MC 1.21.11).
- Отложенный телепорт на спавн при `JOIN` через `server.execute(...)` (нет вылетов при загрузке мира).
- Расширена совместимость `fabricloader` до `>=0.16.0`.
- Потокобезопасное сохранение `LeaderboardStore` с проверкой `getParent() != null`.
- Оптимизирована генерация гигантских арен (`SpearMace 67×67×64`, `Mace 63×63×60`, `Vanilla 59×59×30`).
