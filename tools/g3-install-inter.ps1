$ErrorActionPreference = 'Stop'
$Repo = Split-Path -Parent $PSScriptRoot
$React = Split-Path -Parent $Repo
$Source = Join-Path $React 'node_modules/@fontsource-variable/inter'
$Destination = Join-Path $Repo 'src/main/resources/static/css/picus-inter'
if (!(Test-Path (Join-Path $Source 'index.css')) -or !(Test-Path (Join-Path $Source 'files'))) {
    throw 'Pacchetto Inter originale non trovato. Verifica npm install nella cartella picus-ui.'
}
New-Item -ItemType Directory -Force -Path $Destination | Out-Null
Copy-Item (Join-Path $Source 'index.css') $Destination -Force
Copy-Item (Join-Path $Source 'files') $Destination -Recurse -Force
foreach ($Name in @('LICENSE','LICENSE.txt','OFL.txt')) {
    $File = Join-Path $Source $Name
    if (Test-Path $File) { Copy-Item $File $Destination -Force }
}
$Version = (Get-Content (Join-Path $Source 'package.json') -Raw | ConvertFrom-Json).version
Write-Host "Inter Variable $Version copiato dalla dipendenza originale."
