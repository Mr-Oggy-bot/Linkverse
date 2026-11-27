param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$dockerExecutable = (Get-Command docker -ErrorAction SilentlyContinue).Source
if (-not $dockerExecutable) { $dockerExecutable = Join-Path $env:LOCALAPPDATA 'Programs/DockerDesktop/resources/bin/docker.exe' }
if (-not (Test-Path -LiteralPath $dockerExecutable)) { throw 'Start Docker Desktop before checking the deployment.' }
$runtimeDirectory = Join-Path $projectRoot '.runtime'
New-Item -ItemType Directory -Path $runtimeDirectory -Force | Out-Null
$secretFile = Join-Path $runtimeDirectory 'deploy-check.env'
if (-not (Test-Path -LiteralPath $secretFile)) {
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $first = New-Object byte[] 24; $second = New-Object byte[] 24
        $rng.GetBytes($first); $rng.GetBytes($second)
        $dbPassword = -join ($first | ForEach-Object { $_.ToString('x2') })
        $redisPassword = -join ($second | ForEach-Object { $_.ToString('x2') })
        [IO.File]::WriteAllText($secretFile,"DEPLOY_DB_PASSWORD=$dbPassword`nDEPLOY_REDIS_PASSWORD=$redisPassword`n",(New-Object Text.UTF8Encoding($false)))
    } finally { $rng.Dispose() }
}
$composeFile = Join-Path $projectRoot 'deploy/compose.check.yml'
$dockerArguments = @('compose','--env-file',$secretFile,'-f',$composeFile,'up','-d','--wait','--wait-timeout','240')
if (-not $SkipBuild) { $dockerArguments += '--build' }
$previousPreference = $ErrorActionPreference
try { $ErrorActionPreference='Continue'; & $dockerExecutable @dockerArguments 2>&1 | ForEach-Object { "$_" }; $dockerExit=$LASTEXITCODE }
finally { $ErrorActionPreference=$previousPreference }
if ($dockerExit -ne 0) { throw 'Container build/startup failed.' }

$base='http://localhost:8088'
$health=Invoke-RestMethod -Uri "$base/api/health" -TimeoutSec 15
if ($health.data.database -ne 'UP' -or $health.data.redis -ne 'UP') { throw 'Deployment services are not ready.' }
$randomBytes=New-Object byte[] 24; $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
try { $rng.GetBytes($randomBytes) } finally { $rng.Dispose() }
$testPassword=[Convert]::ToBase64String($randomBytes)
$email="deploy-check-$([guid]::NewGuid().ToString('N').Substring(0,10))@example.com"
$body=@{email=$email;password=$testPassword;displayName='Deployment verification'} | ConvertTo-Json
$auth=Invoke-RestMethod -Method Post -Uri "$base/api/auth/register" -ContentType 'application/json' -Body $body
Invoke-RestMethod -Method Post -Uri "$base/api/demo/seed" -Headers @{Authorization="Bearer $($auth.data.accessToken)"} | Out-Null
Invoke-RestMethod -Method Post -Uri "$base/api/auth/logout" -Headers @{Authorization="Bearer $($auth.data.accessToken)"} | Out-Null

$oldEmail=$env:LINKVERSE_TEST_EMAIL; $oldPassword=$env:LINKVERSE_TEST_PASSWORD
$oldUrl=$env:LINKVERSE_FRONTEND_URL; $oldSameOrigin=$env:LINKVERSE_SAME_ORIGIN
Push-Location (Join-Path $projectRoot 'frontend')
try {
    $env:LINKVERSE_TEST_EMAIL=$email; $env:LINKVERSE_TEST_PASSWORD=$testPassword
    $env:LINKVERSE_FRONTEND_URL=$base; $env:LINKVERSE_SAME_ORIGIN='1'
    $previousPreference=$ErrorActionPreference
    try { $ErrorActionPreference='Continue'; & npm.cmd run test:integration 2>&1 | ForEach-Object { "$_" }; $testExit=$LASTEXITCODE }
    finally { $ErrorActionPreference=$previousPreference }
    if ($testExit -ne 0) { throw 'Deployment integration checks failed.' }
} finally {
    Pop-Location
    $env:LINKVERSE_TEST_EMAIL=$oldEmail; $env:LINKVERSE_TEST_PASSWORD=$oldPassword
    $env:LINKVERSE_FRONTEND_URL=$oldUrl; $env:LINKVERSE_SAME_ORIGIN=$oldSameOrigin
}
Write-Output 'Verified the complete container at http://localhost:8088 within a 512 MB app memory limit.'
Write-Output 'This is a local deployment rehearsal, not an internet deployment.'
