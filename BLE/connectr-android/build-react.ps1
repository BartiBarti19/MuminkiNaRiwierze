$ErrorActionPreference = 'Stop'

$projectRoot = Resolve-Path (Join-Path $PSScriptRoot '..\..')
$frontendDir = Join-Path $projectRoot 'muminki'
$assetsDir = Join-Path $PSScriptRoot 'app\src\main\assets\www'

if (-not (Test-Path (Join-Path $frontendDir 'package.json'))) {
    throw "React project not found: $frontendDir"
}

Push-Location $frontendDir
try {
    if (-not (Test-Path 'node_modules')) {
        & npm.cmd ci
        if ($LASTEXITCODE -ne 0) {
            throw "npm ci failed with exit code $LASTEXITCODE"
        }
    }

    & npm.cmd run build -- --base=./
    if ($LASTEXITCODE -ne 0) {
        throw "React build failed with exit code $LASTEXITCODE"
    }
}
finally {
    Pop-Location
}

$distDir = Join-Path $frontendDir 'dist'
if (-not (Test-Path (Join-Path $distDir 'index.html'))) {
    throw "React build output is missing: $distDir\index.html"
}

New-Item -ItemType Directory -Force -Path $assetsDir | Out-Null
Copy-Item -Path (Join-Path $distDir '*') -Destination $assetsDir -Recurse -Force

Push-Location $PSScriptRoot
try {
    & .\gradlew.bat assembleDebug
    if ($LASTEXITCODE -ne 0) {
        throw "Android build failed with exit code $LASTEXITCODE"
    }
}
finally {
    Pop-Location
}

Write-Output "APK: $(Join-Path $PSScriptRoot 'app\build\outputs\apk\debug\app-debug.apk')"
