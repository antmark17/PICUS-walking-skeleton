# PICUS - avvio dell'ambiente accademico completo su un database dedicato (.local-data/academic).
# Primo avvio: crea OPT ufficiali, territorio ISTAT, posizioni, catalogo, offerte, account e scenari simulati.
# Avvii successivi: riusa i dati, senza sovrascrivere nulla.
param(
    [int]$Port = 8136,
    [switch]$Reset,
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if (-not $env:PICUS_DEMO_PASSWORD -or $env:PICUS_DEMO_PASSWORD.Length -lt 12) {
    throw 'Impostare PICUS_DEMO_PASSWORD (almeno 12 caratteri): sara la password degli account dimostrativi.'
}

Push-Location $projectRoot
try {
    $jar = 'target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar'
    if (-not $SkipBuild) {
        & .\mvnw.cmd -q -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw 'Compilazione non riuscita.' }
    }
    if (-not (Test-Path -LiteralPath $jar)) { throw 'Jar mancante: eseguire senza -SkipBuild.' }
    if ($Reset) {
        # -Reset non cancella: mette da parte il database precedente.
        $db = '.local-data/academic/picus-academic.mv.db'
        if (Test-Path -LiteralPath $db) {
            Move-Item -LiteralPath $db -Destination ('.local-data/academic/picus-academic-{0:yyyyMMdd-HHmmss}.mv.db' -f (Get-Date))
        }
    }
    Write-Host "PICUS su http://localhost:$Port/login - utenti: banco, opt_demo_01, operator_internal, operator_external"
    & java -jar $jar '--spring.profiles.active=academic' "--server.port=$Port"
    if ($LASTEXITCODE -ne 0) { throw "PICUS terminato con codice $LASTEXITCODE" }
} finally {
    Pop-Location
}
