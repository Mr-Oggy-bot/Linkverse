$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$workspaceRoot = Split-Path $projectRoot -Parent
$runtimeDirectory = Join-Path $projectRoot '.runtime'
$cloudflareExecutable = Join-Path $workspaceRoot '.tools/cloudflared/cloudflared.exe'
$dockerExecutable = (Get-Command docker -ErrorAction SilentlyContinue).Source
if (-not $dockerExecutable) { $dockerExecutable = Join-Path $env:LOCALAPPDATA 'Programs/DockerDesktop/resources/bin/docker.exe' }
if (-not (Test-Path -LiteralPath $cloudflareExecutable)) { throw 'Install the official cloudflared executable at .tools/cloudflared/cloudflared.exe first.' }
if (-not (Test-Path -LiteralPath $dockerExecutable)) { throw 'Start Docker Desktop first.' }
$secretFile = Join-Path $runtimeDirectory 'deploy-check.env'
if (-not (Test-Path -LiteralPath $secretFile)) { throw 'Run scripts/test-deployment.ps1 once to build the packaged app and create its isolated local datastores.' }
$stateFile = Join-Path $runtimeDirectory 'public-demo.json'
if (Test-Path -LiteralPath $stateFile) {
    $existing = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
    $existingProcess = Get-Process -Id $existing.processId -ErrorAction SilentlyContinue
    if ($existingProcess -and $existingProcess.Path -eq $cloudflareExecutable) {
        Write-Output "Public demo already running: $($existing.url)"
        exit 0
    }
}
$composeFile = Join-Path $projectRoot 'deploy/compose.check.yml'
$composeArguments = @('compose','--env-file',$secretFile,'-f',$composeFile)
& $dockerExecutable @composeArguments up -d --wait --wait-timeout 240
if ($LASTEXITCODE -ne 0) { throw 'The packaged Docker application did not start.' }
$runId = [guid]::NewGuid().ToString('N').Substring(0,12)
$outputLog = Join-Path $runtimeDirectory "cloudflared-$runId.out.log"
$errorLog = Join-Path $runtimeDirectory "cloudflared-$runId.err.log"
$tunnelProcess = Start-Process -FilePath $cloudflareExecutable -ArgumentList @('tunnel','--url','http://127.0.0.1:8088','--protocol','http2','--no-autoupdate') -WorkingDirectory $projectRoot -WindowStyle Hidden -RedirectStandardOutput $outputLog -RedirectStandardError $errorLog -PassThru
try {
    $deadline = [DateTime]::UtcNow.AddSeconds(55)
    $publicUrl = $null
    do {
        if ($tunnelProcess.HasExited) { throw "Cloudflare exited. Check $errorLog" }
        $logText = (Get-Content -LiteralPath $errorLog -Raw -ErrorAction SilentlyContinue) + (Get-Content -LiteralPath $outputLog -Raw -ErrorAction SilentlyContinue)
        if ($logText -match 'https://[a-z0-9-]+\.trycloudflare\.com') { $publicUrl = $matches[0]; break }
        Start-Sleep -Seconds 1
    } while ([DateTime]::UtcNow -lt $deadline)
    if (-not $publicUrl) { throw "Cloudflare did not return a public URL. Check $errorLog" }
    # The origin is configured explicitly so generated links and CORS use HTTPS.
    $overrideFile = Join-Path $runtimeDirectory 'public-demo.compose.yml'
    $override = "services:`n  app:`n    environment:`n      BASE_URL: '$publicUrl'`n      CORS_ORIGINS: '$publicUrl'`n      RATE_LIMIT: '120'`n"
    [IO.File]::WriteAllText($overrideFile,$override,(New-Object Text.UTF8Encoding($false)))
    $state = @{ url=$publicUrl; processId=$tunnelProcess.Id; executable=$cloudflareExecutable; localOrigin='http://127.0.0.1:8088'; outputLog=$outputLog; errorLog=$errorLog; startedAtUtc=[DateTime]::UtcNow.ToString('o'); hosting='temporary Cloudflare Quick Tunnel; requires this computer and Docker'; sseSupported=$false }
    $state | ConvertTo-Json | Set-Content -LiteralPath $stateFile
    & $dockerExecutable @composeArguments -f $overrideFile up -d --no-deps --wait --wait-timeout 240 app
    if ($LASTEXITCODE -ne 0) { throw 'The Docker app did not become healthy with its public origin.' }
    Write-Output "Public demo: $publicUrl"
    Write-Output 'Keep this computer, Docker Desktop and cloudflared running. The URL changes after restarting the tunnel.'
    Write-Output 'Cloudflare Quick Tunnels do not support SSE; live stream updates may be unavailable.'
} catch {
    if (-not $tunnelProcess.HasExited) { $tunnelProcess.Kill() }
    throw
}
