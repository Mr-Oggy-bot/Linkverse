. "$PSScriptRoot/common.ps1"
if (-not (Test-Path -LiteralPath "$ProjectRoot/.env")) {
    Copy-Item -LiteralPath "$ProjectRoot/.env.example" -Destination "$ProjectRoot/.env"
}
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Install and start Docker Desktop before setup.' }
Push-Location $ProjectRoot
try { Invoke-Docker -DockerArgs @('compose','up','-d','--wait') } finally { Pop-Location }
Invoke-Maven -MavenArgs @('-B','clean','verify')
Write-Host 'Setup and verification completed. Start with scripts/start.ps1.'
