<#
 Rebuilds the local ANNCSU address archive (PICUS V36.5).
 Usage:  .\tools\anncsu-import.ps1 -Source "C:\...\ANNCSU" [-Archive ".\.local-data\anncsu\anncsu.mv.db"]
 Stop the PICUS application first (the archive file is replaced at the end).
 Source folder must contain indirizzario*.zip, stradario*.zip and Elenco-comuni*.xlsx (newest of each is used).
#>
param(
    [Parameter(Mandatory = $true)][string]$Source,
    [string]$Archive = ".\.local-data\anncsu\anncsu.mv.db"
)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    & .\mvnw.cmd -q -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw "Build fallita" }
    $jar = Get-ChildItem target\picus-walking-skeleton-*.jar | Where-Object { $_.Name -notlike "*original*" } | Select-Object -First 1
    java "-Dloader.main=it.picus.anncsu.tool.AnncsuImportCli" -cp $jar.FullName org.springframework.boot.loader.launch.PropertiesLauncher $Source $Archive
    if ($LASTEXITCODE -ne 0) { throw "Importazione fallita" }
} finally { Pop-Location }
