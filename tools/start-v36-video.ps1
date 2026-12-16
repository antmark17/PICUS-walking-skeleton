# PICUS V36.6 - demo per il video: copia DEDICATA del database con offerte SIMULATE. Il database definitivo non viene scritto.
param(
    [int]$Port = 8146,
    [switch]$Reset
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if (-not $env:PICUS_DEMO_PASSWORD -or $env:PICUS_DEMO_PASSWORD.Length -lt 12) {
    throw 'Impostare PICUS_DEMO_PASSWORD (almeno 12 caratteri) nella sessione.'
}
$jar = Join-Path $projectRoot 'target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar'
if (-not (Test-Path -LiteralPath $jar)) { throw 'Eseguire prima .\mvnw.cmd -o clean package -DskipTests.' }

$source = Join-Path $projectRoot '.local-data/v36/picus-demo.mv.db'
$target = Join-Path $projectRoot '.local-data/video/picus-video.mv.db'
if ($Reset -or -not (Test-Path -LiteralPath $target)) {
    New-Item -ItemType Directory -Force (Split-Path -Parent $target) | Out-Null
    try { Copy-Item -LiteralPath $source -Destination $target -Force }
    catch { throw 'Impossibile copiare il database definitivo: chiudere PICUS (lo tiene aperto) e riprovare.' }
}

Push-Location $projectRoot
try {
    & java -jar $jar '--spring.profiles.active=integrated-demo' `
        '--spring.datasource.url=jdbc:h2:file:./.local-data/video/picus-video;DB_CLOSE_ON_EXIT=FALSE' `
        '--spring.jpa.hibernate.ddl-auto=update' '--picus.demo.synthetic=true' "--server.port=$Port"
    if ($LASTEXITCODE -ne 0) { throw "PICUS terminato con codice $LASTEXITCODE" }
} finally {
    Pop-Location
}
