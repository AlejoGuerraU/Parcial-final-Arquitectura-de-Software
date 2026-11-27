# Ejecuta la suite de QA completa y deja las evidencias en qa/resultados/
#   1. Coleccion Postman con Newman contra la API (por defecto http://localhost:8081)
#   2. Misma coleccion a traves del proxy del frontend (http://localhost:8088)
#   3. Evidencia de claves en Redis
#   4. Pruebas Java (mvn test, JUnit + Testcontainers)
#
# Uso (desde la raiz del repo, con el stack levantado):
#   powershell -ExecutionPolicy Bypass -File qa/run-qa.ps1
#   powershell -ExecutionPolicy Bypass -File qa/run-qa.ps1 -ApiUrl http://localhost:8080 -SkipJava

param(
    [string]$ApiUrl = "http://localhost:8081",
    [string]$FrontendUrl = "http://localhost:8088",
    [switch]$SkipJava
)

[Console]::OutputEncoding = [Text.Encoding]::UTF8
$root = Split-Path -Parent $PSScriptRoot
$qa = Join-Path $root "qa"
$out = Join-Path $qa "resultados"
$collection = Join-Path $qa "postman/HotelRates.postman_collection.json"
New-Item -ItemType Directory -Force $out | Out-Null

# Windows PowerShell 5.1 escribe UTF-16 con Tee-Object; se fuerza UTF-8 para que GitHub lo muestre como texto
function Save-Utf8([string]$path, [string]$text) {
    [IO.File]::WriteAllText($path, $text, (New-Object System.Text.UTF8Encoding $false))
}

function Invoke-Newman([string]$name, [string]$baseUrl) {
    Write-Host "`n=== Newman: $name ($baseUrl) ===" -ForegroundColor Cyan
    $log = npx -y newman@6.2.1 run $collection `
        --env-var "baseUrl=$baseUrl" `
        --reporters cli,json,junit `
        --reporter-json-export (Join-Path $out "newman-$name.json") `
        --reporter-junit-export (Join-Path $out "newman-$name-junit.xml") `
        --color off | Out-String
    $code = $LASTEXITCODE
    Save-Utf8 (Join-Path $out "newman-$name.txt") $log
    $log | Out-Host
    return $code
}

$apiExit = Invoke-Newman "api" $ApiUrl
$feExit = Invoke-Newman "frontend-proxy" $FrontendUrl

Write-Host "`n=== Redis: claves de cache ===" -ForegroundColor Cyan
$redis = @(
    "# Claves en Redis ($(Get-Date -Format s))"
    (docker exec hotel-redis redis-cli --scan --pattern "cheapestHotels*")
    ""
    "# TTL (segundos) de cada clave"
)
foreach ($k in (docker exec hotel-redis redis-cli --scan --pattern "cheapestHotels*")) {
    $redis += "$k -> $(docker exec hotel-redis redis-cli TTL $k)"
}
$redis += ""
$redis += (docker exec hotel-redis redis-cli INFO stats | Select-String "keyspace_(hits|misses)")
Save-Utf8 (Join-Path $out "redis-evidencia.txt") ($redis -join "`n")
$redis

$javaExit = 0
if (-not $SkipJava) {
    Write-Host "`n=== Pruebas Java (mvn test) ===" -ForegroundColor Cyan
    Push-Location (Join-Path $root "demo/demo")
    $mvnLog = mvn -B test 2>&1
    $javaExit = $LASTEXITCODE
    $summary = ($mvnLog | Select-String -Pattern "Tests run:|FAIL|expected:|BUILD" | ForEach-Object { $_.Line }) -join "`n"
    Save-Utf8 (Join-Path $out "maven-tests.txt") $summary
    $summary
    Pop-Location
}

Write-Host "`n=== Resumen ===" -ForegroundColor Cyan
"Newman API:            " + $(if ($apiExit -eq 0) { "OK" } else { "FALLOS" })
"Newman via frontend:   " + $(if ($feExit -eq 0) { "OK" } else { "FALLOS" })
if (-not $SkipJava) { "Pruebas Java:          " + $(if ($javaExit -eq 0) { "OK" } else { "FALLOS (ver maven-tests.txt)" }) }
