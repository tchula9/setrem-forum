# Gera o APK do SETREM Fórum.
#   .\build-apk.ps1            -> APK de release (exige keystore.properties na raiz; ver README)
#   .\build-apk.ps1 -Debug     -> APK de debug
param([switch]$Debug)

$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr" }

# O Java no Windows falha ("Unable to establish loopback connection") quando a pasta
# temporária tem acento no caminho; usamos uma pasta temporária só com ASCII.
$tmp = "C:\gtmp"
New-Item -ItemType Directory -Force $tmp | Out-Null
$env:TMP = $tmp; $env:TEMP = $tmp
$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=$tmp -Djava.io.tmpdir=$tmp"

$task = if ($Debug) { "assembleDebug" } else { "assembleRelease" }
& .\gradlew.bat $task --console=plain
if ($LASTEXITCODE -ne 0) { throw "Falha no build ($task)." }

$variant = if ($Debug) { "debug" } else { "release" }
$apk = Get-ChildItem "app\build\outputs\apk\$variant\*.apk" | Select-Object -First 1
New-Item -ItemType Directory -Force "dist" | Out-Null
$dest = "dist\SETREM-Forum-$variant.apk"
Copy-Item $apk.FullName $dest -Force
Write-Host "APK pronto: $((Resolve-Path $dest).Path)"
