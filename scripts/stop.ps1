. "$PSScriptRoot/common.ps1"
Write-Host 'Stop the foreground backend with Ctrl+C.'
if (Get-Command docker -ErrorAction SilentlyContinue) {
    Push-Location $ProjectRoot
    try { Invoke-Docker -DockerArgs @('compose','stop') } finally { Pop-Location }
}
