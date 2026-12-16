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

$database = 'jdbc:h2:file:./.local-data/academic/picus-academic;DB_CLOSE_ON_EXIT=FALSE'
# Variabili ereditate dalla sessione che potrebbero dirottare il profilo academic su un altro database
# o attivare servizi esterni: vengono tolte solo per la durata di questo avvio e poi ripristinate.
$isolated = @('SPRING_DATASOURCE_URL', 'SPRING_DATASOURCE_USERNAME', 'SPRING_DATASOURCE_PASSWORD',
    'SPRING_PROFILES_ACTIVE', 'SPRING_JPA_HIBERNATE_DDL_AUTO', 'SPRING_APPLICATION_JSON', 'PICUS_GEOAPIFY_API_KEY', 'PICUS_MAIL_MODE', 'SPRING_MAIL_HOST',
    'SPRING_MAIL_PORT', 'SPRING_MAIL_USERNAME', 'SPRING_MAIL_PASSWORD')
$saved = @{}
foreach ($name in $isolated) {
    $value = [Environment]::GetEnvironmentVariable($name)
    if ($null -ne $value) {
        $saved[$name] = $value
        Remove-Item -LiteralPath "Env:$name"
        Write-Warning "$name ignorata per questo avvio (profilo academic isolato)."
    }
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
    # La riga di comando ha precedenza su ambiente e file: il database resta quello dedicato.
    & java -jar $jar '--spring.profiles.active=academic' "--server.port=$Port" "--spring.datasource.url=$database" '--picus.mail.mode=file'
    if ($LASTEXITCODE -ne 0) { throw "PICUS terminato con codice $LASTEXITCODE" }
} finally {
    Pop-Location
    foreach ($name in $saved.Keys) { Set-Item -LiteralPath "Env:$name" -Value $saved[$name] }
}
