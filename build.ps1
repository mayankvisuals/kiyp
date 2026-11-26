$ErrorActionPreference = "Stop"

$toolsDir = "c:\kiyp\tools"
$env:JAVA_HOME = "$toolsDir\jdk17"
$env:ANDROID_HOME = "$toolsDir\android-sdk"
$env:PATH = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\cmdline-tools\latest\bin;$env:ANDROID_HOME\platform-tools;$env:PATH"

Write-Host "Accepting Licenses..."
echo "y`ny`ny`ny`ny`ny`n" | sdkmanager.bat --licenses

Write-Host "Installing Build Tools..."
sdkmanager.bat "platforms;android-34" "build-tools;34.0.0"

Write-Host "Generating Gradle Wrapper..."
$gradleBin = "$toolsDir\gradle\gradle-8.5\bin\gradle.bat"
& $gradleBin wrapper

Write-Host "Building APK..."
.\gradlew assembleDebug
