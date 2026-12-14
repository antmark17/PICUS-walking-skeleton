param(
    [int]$Port = 8136,
    [switch]$OperatorScenarios
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if ((Split-Path -Leaf $projectRoot) -ne 'PICUS-V36-INTEGRATION') {
    throw 'Avviare esclusivamente dal worktree PICUS-V36-INTEGRATION.'
}
if (-not $env:PICUS_DEMO_PASSWORD) {
    throw 'Impostare PICUS_DEMO_PASSWORD nella sessione prima di avviare la demo.'
}
$jar = Join-Path $projectRoot 'target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar'
if (-not (Test-Path -LiteralPath $jar)) {
    throw 'Eseguire prima .\mvnw.cmd clean verify nel worktree V36.'
}
Push-Location $projectRoot
try {
    New-Item -ItemType Directory -Force -Path '.local-data/v36' | Out-Null
    & java -jar $jar '--spring.profiles.active=integrated-demo,showcase' `
        '--spring.datasource.url=jdbc:h2:file:./.local-data/v36/picus-demo;DB_CLOSE_ON_EXIT=FALSE' `
        '--spring.jpa.hibernate.ddl-auto=update' "--server.port=$Port" `
        "--picus.showcase.operator.scenarios=$($OperatorScenarios.IsPresent.ToString().ToLowerInvariant())"
    if ($LASTEXITCODE -ne 0) { throw "PICUS terminato con codice $LASTEXITCODE" }
} finally {
    Pop-Location
}
