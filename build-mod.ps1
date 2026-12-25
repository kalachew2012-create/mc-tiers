$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$ToolsDir = Join-Path $Root '.build-tools'
New-Item -ItemType Directory -Force -Path $ToolsDir | Out-Null
Set-Location $Root

function Download-File {
    param([string]$Url, [string]$OutFile)
    if (Get-Command curl.exe -ErrorAction SilentlyContinue) {
        & curl.exe -L --fail --progress-bar "$Url" -o "$OutFile"
        if ($LASTEXITCODE -ne 0) { throw "Не удалось скачать: $Url" }
    } else {
        Invoke-WebRequest -Uri $Url -OutFile $OutFile -UseBasicParsing
    }
}

# 1. Ищем JDK 21 (или скачиваем портативный Eclipse Temurin JDK 21)
$JdkHome = $null
if (Get-Command javac.exe -ErrorAction SilentlyContinue) {
    $verLine = (& java -version 2>&1) -join ' '
    if ($verLine -match 'version "21' -or $verLine -match 'version "22' -or $verLine -match 'version "23') {
        $javacPath = (Get-Command javac.exe).Source
        $JdkHome = Split-Path (Split-Path $javacPath -Parent) -Parent
        Write-Host "[OK] Найдена локальная Java: $JdkHome" -ForegroundColor Green
    }
}

if (-not $JdkHome) {
    $JdkDir = Join-Path $ToolsDir 'jdk21'
    $ExistingJavac = Get-ChildItem -Path $JdkDir -Filter 'javac.exe' -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $ExistingJavac) {
        $JdkZip = Join-Path $ToolsDir 'jdk21.zip'
        Write-Host "[1/3] Скачиваю портативную Java 21 (Adoptium Temurin)..." -ForegroundColor Cyan
        Download-File 'https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse' $JdkZip
        Write-Host "      Распаковываю Java 21..." -ForegroundColor Cyan
        New-Item -ItemType Directory -Force -Path $JdkDir | Out-Null
        Expand-Archive -Path $JdkZip -DestinationPath $JdkDir -Force
        Remove-Item $JdkZip -Force -ErrorAction SilentlyContinue
        $ExistingJavac = Get-ChildItem -Path $JdkDir -Filter 'javac.exe' -Recurse | Select-Object -First 1
    }
    if (-not $ExistingJavac) { throw 'Не найден javac.exe после распаковки JDK 21.' }
    $JdkHome = Split-Path (Split-Path $ExistingJavac.FullName -Parent) -Parent
    Write-Host "[OK] Портативная Java 21 готова: $JdkHome" -ForegroundColor Green
}

$env:JAVA_HOME = $JdkHome
$env:Path = (Join-Path $JdkHome 'bin') + ';' + $env:Path

# 2. Ищем Gradle 9.2+ (или скачиваем портативный Gradle 9.2.1)
$GradleBat = $null
$GradleDir = Join-Path $ToolsDir 'gradle'
$ExistingGradle = Get-ChildItem -Path $GradleDir -Filter 'gradle.bat' -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $ExistingGradle) {
    $GradleZip = Join-Path $ToolsDir 'gradle-9.2.1-bin.zip'
    Write-Host "[2/3] Скачиваю портативный Gradle 9.2.1..." -ForegroundColor Cyan
    Download-File 'https://services.gradle.org/distributions/gradle-9.2.1-bin.zip' $GradleZip
    Write-Host "      Распаковываю Gradle 9.2.1..." -ForegroundColor Cyan
    New-Item -ItemType Directory -Force -Path $GradleDir | Out-Null
    Expand-Archive -Path $GradleZip -DestinationPath $GradleDir -Force
    Remove-Item $GradleZip -Force -ErrorAction SilentlyContinue
    $ExistingGradle = Get-ChildItem -Path $GradleDir -Filter 'gradle.bat' -Recurse | Select-Object -First 1
}
if (-not $ExistingGradle) { throw 'Не найден gradle.bat после распаковки Gradle 9.2.1.' }
$GradleBat = $ExistingGradle.FullName
Write-Host "[OK] Gradle готов: $GradleBat" -ForegroundColor Green

# 3. Собираем готовый .jar
Write-Host "[3/3] Собираю mctiers-1.0.0.jar (первый запуск займёт 2-5 минут)..." -ForegroundColor Cyan
& $GradleBat build --no-daemon
if ($LASTEXITCODE -ne 0) {
    throw "Gradle завершился с кодом ошибки $LASTEXITCODE"
}

$Jar = Get-ChildItem -Path (Join-Path $Root 'buildlibs') -Filter 'mctiers-*.jar' |
    Where-Object { $_.Name -notlike '*-sources.jar' -and $_.Name -notlike '*-dev.jar' } |
    Select-Object -First 1

if (-not $Jar) {
    throw 'Сборка прошла, но готовый .jar не найден в buildlibs.'
}

$DestJar = Join-Path $Root 'mctiers-1.0.0.jar'
Copy-Item -Path $Jar.FullName -Destination $DestJar -Force

Write-Host ""
Write-Host "=====================================================" -ForegroundColor Green
Write-Host "[ГОТОВО] Файл мода создан: $DestJar" -ForegroundColor Green
Write-Host "=====================================================" -ForegroundColor Green

$ModsDir = Join-Path $env:APPDATA '.minecraftmods'
if (Test-Path $ModsDir) {
    $ans = Read-Host "Скопировать mctiers-1.0.0.jar прямо в .minecraftmods? (Y/N)"
    if ($ans -match '^[YyДд]') {
        Copy-Item -Path $DestJar -Destination (Join-Path $ModsDir 'mctiers-1.0.0.jar') -Force
        Write-Host "[OK] Скопировано в $ModsDir!" -ForegroundColor Green
    }
}

Start-Process explorer.exe "/select,`"$DestJar`""
