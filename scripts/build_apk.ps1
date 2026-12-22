# Baut die Prod-Debug-APK und legt sie als releases/Koe-<VERSION>.apk ab (releases/ ist gitignored).
# Aufruf aus dem Repo-Root oder von überall: powershell -File scripts\build_apk.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$version = (Get-Content (Join-Path $root 'VERSION') -Raw).Trim()

Push-Location (Join-Path $root 'android')
try {
    & .\gradlew.bat :app:assembleProdDebug
    if ($LASTEXITCODE -ne 0) { throw "Gradle-Build fehlgeschlagen (Exit $LASTEXITCODE)" }
} finally {
    Pop-Location
}

$apk = Join-Path $root 'android\app\build\outputs\apk\prod\debug\app-prod-debug.apk'
if (-not (Test-Path $apk)) { throw "APK nicht gefunden: $apk" }

$out = Join-Path $root 'releases'
New-Item -ItemType Directory -Force $out | Out-Null
$target = Join-Path $out "Koe-$version.apk"
Copy-Item $apk $target -Force
Write-Host "Fertig: $target"
