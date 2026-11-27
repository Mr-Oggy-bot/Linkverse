param([switch]$Preview)
$ErrorActionPreference = 'Stop'
$frontendRoot = Join-Path (Split-Path $PSScriptRoot -Parent) 'frontend'
if (-not (Get-Command npm.cmd -ErrorAction SilentlyContinue)) { throw 'Install Node.js 22.12 or newer before starting the frontend.' }
Push-Location $frontendRoot
try {
    if (-not (Test-Path -LiteralPath 'node_modules')) {
        & npm.cmd ci
        if ($LASTEXITCODE -ne 0) { throw 'Frontend dependency installation failed.' }
    }
    if ($Preview) {
        & npm.cmd run build
        if ($LASTEXITCODE -ne 0) { throw 'Frontend build failed.' }
        & npm.cmd run preview
    } else { & npm.cmd run dev }
    if ($LASTEXITCODE -ne 0) { throw 'Frontend server stopped with an error.' }
} finally { Pop-Location }
