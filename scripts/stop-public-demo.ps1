$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$stateFile = Join-Path $projectRoot '.runtime/public-demo.json'
if (-not (Test-Path -LiteralPath $stateFile)) { Write-Output 'No public demo recorded.'; exit 0 }
$state = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
$tunnelProcess = Get-Process -Id $state.processId -ErrorAction SilentlyContinue
if ($tunnelProcess) {
    if ($tunnelProcess.Path -ne $state.executable) { throw 'The recorded process ID now belongs to another program; nothing was stopped.' }
    Stop-Process -Id $tunnelProcess.Id
}
Write-Output 'Public tunnel stopped. The local Docker app and its data remain available.'
