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
# Stessi limiti applicati dal server: fermarsi prima evita un avvio interrotto a meta'.
if ([string]::IsNullOrWhiteSpace($env:PICUS_DEMO_PASSWORD) -or $env:PICUS_DEMO_PASSWORD.Length -lt 12) {
    throw 'PICUS_DEMO_PASSWORD deve avere almeno 12 caratteri. Reimpostarla e rilanciare lo script: il database non va cancellato.'
}
if ([Text.Encoding]::UTF8.GetByteCount($env:PICUS_DEMO_PASSWORD) -gt 72) {
    throw 'PICUS_DEMO_PASSWORD supera 72 byte (accenti e simboli ne occupano di piu''). Usarne una piu'' breve.'
}
if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw 'Java non trovato. Impostare JAVA_HOME e Path sul JDK 21 in questa sessione.'
}
$javaVersion = (cmd /c 'java -version 2>&1' | Where-Object { $_ -match 'version "' } | Select-Object -First 1) -replace '^.*"(\d+).*$', '$1'
if ($javaVersion -notmatch '^\d+$' -or [int]$javaVersion -lt 21) {
    throw "Serve Java 21; versione rilevata: $javaVersion."
}
if ([int]$javaVersion -ne 21) {
    Write-Warning "Java $javaVersion in uso: la versione di riferimento per il collaudo e' la 21."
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
