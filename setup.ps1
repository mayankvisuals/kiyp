$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"

$toolsDir = "c:\kiyp\tools"
if (-not (Test-Path $toolsDir)) { New-Item -ItemType Directory -Force -Path $toolsDir | Out-Null }

$jdkFolder = "$toolsDir\jdk17"
if (-not (Test-Path $jdkFolder)) {
    Write-Host "Downloading JDK 17..."
    $jdkUrl = "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.10%2B7/OpenJDK17U-jdk_x64_windows_hotspot_17.0.10_7.zip"
    $jdkZip = "$toolsDir\jdk17.zip"
    if (-not (Test-Path $jdkZip)) { Invoke-WebRequest -Uri $jdkUrl -OutFile $jdkZip }
    Write-Host "Extracting JDK 17..."
    $jdkExtracted = "$toolsDir\jdk17_extracted"
    if (Test-Path $jdkExtracted) { Remove-Item -Recurse -Force $jdkExtracted }
    Expand-Archive -Path $jdkZip -DestinationPath $jdkExtracted -Force
    $innerFolder = Get-ChildItem -Path $jdkExtracted -Directory | Select-Object -First 1
    Move-Item -Path $innerFolder.FullName -Destination $jdkFolder -Force
}

$androidHome = "$toolsDir\android-sdk"
$latestDir = "$androidHome\cmdline-tools\latest"
if (-not (Test-Path $latestDir)) {
    Write-Host "Downloading Android Cmdline Tools..."
    $sdkUrl = "https://dl.google.com/android/repository/commandlinetools-win-10406996_latest.zip"
    $sdkZip = "$toolsDir\cmdline-tools.zip"
    if (-not (Test-Path $sdkZip)) { Invoke-WebRequest -Uri $sdkUrl -OutFile $sdkZip }
    Write-Host "Extracting Android SDK..."
    $sdkExtracted2 = "$toolsDir\cmdline_extracted"
    if (Test-Path $sdkExtracted2) { Remove-Item -Recurse -Force $sdkExtracted2 }
    Expand-Archive -Path $sdkZip -DestinationPath $sdkExtracted2 -Force
    New-Item -ItemType Directory -Force -Path $latestDir | Out-Null
    Move-Item -Path "$sdkExtracted2\cmdline-tools\*" -Destination $latestDir -Force
}

$gradleFolder = "$toolsDir\gradle"
if (-not (Test-Path "$gradleFolder\gradle-8.5")) {
    Write-Host "Downloading Gradle 8.5..."
    $gradleUrl = "https://services.gradle.org/distributions/gradle-8.5-bin.zip"
    $gradleZip = "$toolsDir\gradle.zip"
    if (-not (Test-Path $gradleZip)) { Invoke-WebRequest -Uri $gradleUrl -OutFile $gradleZip }
    Write-Host "Extracting Gradle..."
    if (Test-Path $gradleFolder) { Remove-Item -Recurse -Force $gradleFolder }
    Expand-Archive -Path $gradleZip -DestinationPath $gradleFolder -Force
}

Write-Host "Downloads and extractions completed."
