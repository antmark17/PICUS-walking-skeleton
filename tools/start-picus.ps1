# PICUS - avvio dell'ambiente accademico completo su un database dedicato (.local-data/academic).
# Primo avvio: crea OPT ufficiali, territorio ISTAT, posizioni, catalogo, offerte, account e scenari simulati.
# Avvii successivi: riusa i dati, senza sovrascrivere nulla.
# -DataDirectory permette un secondo ambiente separato (collaudo, registrazione) senza toccare il primo.
param(
    [int]$Port = 8136,
    [string]$DataDirectory = './.local-data/academic',
    [switch]$Reset,
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

if (-not $env:PICUS_DEMO_PASSWORD) {
    $secure = Read-Host "Scegli una password demo (almeno 12 caratteri)" -AsSecureString
    $env:PICUS_DEMO_PASSWORD = [System.Net.NetworkCredential]::new('', $secure).Password
}
if (-not $env:PICUS_DEMO_PASSWORD -or $env:PICUS_DEMO_PASSWORD.Length -lt 12) {
    throw 'Impostare PICUS_DEMO_PASSWORD (almeno 12 caratteri): sara la password degli account dimostrativi.'
}

# Il nome del file resta picus-academic: il profilo rifiuta qualunque altro database.
$data = $DataDirectory.Replace('\', '/').TrimEnd('/')
if (-not ($data -match '^([A-Za-z]:|/|\./)')) { $data = "./$data" }
$database = "jdbc:h2:file:$data/picus-academic;DB_CLOSE_ON_EXIT=FALSE"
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
    # Prepare the bundled ANNCSU archive without overwriting existing data.
    $anncsuDir = Join-Path $projectRoot '.local-data/anncsu'
    $anncsuDb = Join-Path $anncsuDir 'anncsu.mv.db'
    $anncsuZip = Join-Path $projectRoot 'distribution/anncsu/anncsu-campania.zip'

    if (-not (Test-Path -LiteralPath $anncsuDb)) {
        if (-not (Test-Path -LiteralPath $anncsuZip)) {
            throw 'Archivio ANNCSU mancante.'
        }
        Write-Host "Preparazione archivio geografico ANNCSU..."
        New-Item -ItemType Directory -Force $anncsuDir | Out-Null
        $temp = Join-Path $anncsuDir ([guid]::NewGuid().ToString())
        try {
            Expand-Archive -LiteralPath $anncsuZip -DestinationPath $temp
            $extracted = Join-Path $temp 'anncsu.mv.db'
            if ((Get-Item -LiteralPath $extracted).Length -ne 92786688) {
                throw 'Archivio ANNCSU non valido.'
            }
            Move-Item -LiteralPath $extracted -Destination $anncsuDb
        } finally {
            if (Test-Path -LiteralPath $temp) {
                Remove-Item -LiteralPath $temp -Recurse -Force
            }
        }
    }

    $jar = 'target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar'
    if (-not $SkipBuild) {
        & .\mvnw.cmd -q -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw 'Compilazione non riuscita.' }
    }
    if (-not (Test-Path -LiteralPath $jar)) { throw 'Jar mancante: eseguire senza -SkipBuild.' }
    if ($Reset) {
        # -Reset non cancella: mette da parte il database precedente.
        $db = "$data/picus-academic.mv.db"
        if (Test-Path -LiteralPath $db) {
            Move-Item -LiteralPath $db -Destination ('{0}/picus-academic-{1:yyyyMMdd-HHmmss}.mv.db' -f $data, (Get-Date))
        }
    }
    Write-Host "PICUS su http://localhost:$Port/login - utenti: banco, opt_demo_01, operator_internal, operator_external"
    # La riga di comando ha precedenza su ambiente e file: il database resta quello dedicato.
    & java -jar $jar '--spring.profiles.active=academic' "--server.port=$Port" "--spring.datasource.url=$database" '--picus.anncsu.enabled=true' "--picus.anncsu.archive-file=$anncsuDb" '--picus.mail.mode=file' "--picus.mail.directory=$data/mail"
    if ($LASTEXITCODE -ne 0) { throw "PICUS terminato con codice $LASTEXITCODE" }
} finally {
    Pop-Location
    foreach ($name in $saved.Keys) { Set-Item -LiteralPath "Env:$name" -Value $saved[$name] }
}
