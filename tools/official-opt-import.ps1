<#
 Importa e geolocalizza le OPT ufficiali del Banco Alimentare Campania (PICUS V36.5.3).

 Comandi (-Command):
   dry-run             report senza scrivere nulla (fonte + anteprima ANNCSU)
   import              registra le organizzazioni mancanti (nessun account, nessuna comunicazione)
   geolocate           posiziona le OPT senza posizione conclusiva (ANNCSU, poi Geoapify se serve); riprende da dove era arrivato
   geolocate-dry-run   quante OPT importate servono ancora di una posizione
   all                 import + geolocate

 Esempi (da PowerShell, nella cartella del progetto, con PICUS FERMO):
   .\tools\official-opt-import.ps1 -Command dry-run -Database .\.local-data\v36-copy\picus-demo
   .\tools\official-opt-import.ps1 -Command all     -Database .\.local-data\v36-copy\picus-demo

 -Database e' il percorso H2 SENZA estensione (.mv.db). Non c'e' un valore predefinito sul database originale: va indicato.
 Prima di ogni comando che scrive viene fatto un backup in .local-data\backups (a meno di -NoBackup).
 La chiave Geoapify si legge solo da PICUS_GEOAPIFY_API_KEY e non viene mai stampata. Senza chiave la geocodifica usa solo ANNCSU
 e le OPT che richiederebbero Geoapify restano "da riprovare": rilanciare 'geolocate' quando la chiave e' disponibile.
 Report: .local-data\official-opt\reports (JSON + CSV delle OPT non geolocalizzate).
#>
param(
    [Parameter(Mandatory = $true)][ValidateSet('dry-run', 'import', 'geolocate', 'geolocate-dry-run', 'reevaluate', 'reevaluate-dry-run', 'all')][string]$Command,
    [Parameter(Mandatory = $true)][string]$Database,
    [string]$Source,
    [string]$ReportDir = '.\.local-data\official-opt\reports',
    [int]$MaxProviderCalls = 1500,
    [switch]$NoBackup,
    [switch]$SkipBuild
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'Java non trovato (serve JDK 21).' }
    $dbFile = "$Database.mv.db"
    $writes = $Command -in @('import', 'geolocate', 'reevaluate', 'all')
    if ($writes -and -not (Test-Path -LiteralPath $dbFile)) { Write-Warning "Il database $dbFile non esiste: verra' creato nuovo." }
    if ($writes -and (Test-Path -LiteralPath $dbFile) -and -not $NoBackup) {
        $backups = '.\.local-data\backups'
        New-Item -ItemType Directory -Force -Path $backups | Out-Null
        $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
        $dest = Join-Path $backups ("{0}-{1}.mv.db" -f (Split-Path -Leaf $Database), $stamp)
        Copy-Item -LiteralPath $dbFile -Destination $dest
        Write-Host "Backup: $dest"
    }
    if (-not $SkipBuild) {
        & .\mvnw.cmd -q -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw 'Build fallita' }
    }
    $jar = Get-ChildItem target\picus-walking-skeleton-*.jar | Where-Object { $_.Name -notlike '*original*' } | Select-Object -First 1
    if (-not $jar) { throw 'Jar non trovato: eseguire la build.' }
    # La password demo non serve all'importazione ma l'applicazione ne richiede una all'avvio: ne basta una casuale, solo in questo processo.
    if (-not $env:PICUS_DEMO_PASSWORD) { $env:PICUS_DEMO_PASSWORD = [guid]::NewGuid().ToString('N') + 'Aa1' }
    $args2 = @('-jar', $jar.FullName, '--spring.main.web-application-type=none', '--spring.main.banner-mode=off', '--logging.level.root=WARN',
        "--spring.datasource.url=jdbc:h2:file:$Database;DB_CLOSE_ON_EXIT=FALSE", "--picus.official-opt.command=$Command",
        "--picus.official-opt.report-dir=$ReportDir", "--picus.official-opt.max-provider-calls=$MaxProviderCalls")
    if ($Source) { $args2 += "--picus.official-opt.source=$((Resolve-Path -LiteralPath $Source).Path)" }
    if ($env:PICUS_GEOAPIFY_API_KEY) { Write-Host 'Chiave Geoapify: presente (non mostrata)' } else { Write-Host 'Chiave Geoapify: assente, si usa solo ANNCSU' }
    & java @args2
    if ($LASTEXITCODE -ne 0) { throw "Importazione terminata con codice $LASTEXITCODE" }
} finally { Pop-Location }
