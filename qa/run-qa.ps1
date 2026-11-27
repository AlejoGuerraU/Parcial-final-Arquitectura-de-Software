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

$root = Split-Path -Parent $PSScriptRoot
$qa = Join-Path $root "qa"
$out = Join-Path $qa "resultados"
$collection = Join-Path $qa "postman/HotelRates.postman_collection.json"
New-Item -ItemType Directory -Force $out | Out-Null

function Invoke-Newman([string]$name, [string]$baseUrl) {
    Write-Host "`n=== Newman: $name ($baseUrl) ===" -ForegroundColor Cyan
    npx -y newman@6.2.1 run $collection `
        --env-var "baseUrl=$baseUrl" `
        --reporters cli,json,junit `
        --reporter-json-export (Join-Path $out "newman-$name.json") `
        --reporter-junit-export (Join-Path $out "newman-$name-junit.xml") `
        --color off | Tee-Object -FilePath (Join-Path $out "newman-$name.txt") | Out-Host
    $code = $LASTEXITCODE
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
$redis | Tee-Object -FilePath (Join-Path $out "redis-evidencia.txt")

$javaExit = 0
if (-not $SkipJava) {
    Write-Host "`n=== Pruebas Java (mvn test) ===" -ForegroundColor Cyan
    Push-Location (Join-Path $root "demo/demo")
    $mvnLog = mvn -B test 2>&1
    $javaExit = $LASTEXITCODE
    $mvnLog | Select-String -Pattern "Tests run:|FAIL|expected:|BUILD" |
        Tee-Object -FilePath (Join-Path $out "maven-tests.txt")
    Pop-Location
}

Write-Host "`n=== Resumen ===" -ForegroundColor Cyan
"Newman API:            " + $(if ($apiExit -eq 0) { "OK" } else { "FALLOS" })
"Newman via frontend:   " + $(if ($feExit -eq 0) { "OK" } else { "FALLOS" })
if (-not $SkipJava) { "Pruebas Java:          " + $(if ($javaExit -eq 0) { "OK" } else { "FALLOS (ver maven-tests.txt)" }) }
