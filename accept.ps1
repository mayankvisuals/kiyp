$ErrorActionPreference = "Stop"
$env:JAVA_HOME = "c:\kiyp\tools\jdk17"
$env:ANDROID_HOME = "c:\kiyp\tools\android-sdk"
$env:PATH = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\cmdline-tools\latest\bin;$env:ANDROID_HOME\platform-tools;$env:PATH"

$yes = ""
for ($i = 0; $i -lt 50; $i++) { $yes += "y`n" }
$yes | sdkmanager.bat --licenses

Write-Host "Building APK..."
.\gradlew assembleDebug
