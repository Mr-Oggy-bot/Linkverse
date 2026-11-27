$ErrorActionPreference = 'Stop'
$ProjectRoot = Split-Path $PSScriptRoot -Parent
function Import-LocalEnvironment {
    $envFile = Join-Path $ProjectRoot '.env'
    if (Test-Path -LiteralPath $envFile) {
        foreach ($line in Get-Content -LiteralPath $envFile) {
            if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
                [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim().Trim('"').Trim("'"), 'Process')
            }
        }
    }
    $toolsRoot = Join-Path (Split-Path $ProjectRoot -Parent) '.tools'
    $workspaceJava21 = Get-ChildItem -LiteralPath $toolsRoot -Directory -Filter 'jdk21*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
    if ($workspaceJava21) { $env:JAVA_HOME = $workspaceJava21 }
    if (-not $env:JAVA_HOME -or -not (Test-Path -LiteralPath "$env:JAVA_HOME/bin/java.exe")) {
        throw 'Install JDK 21 and set JAVA_HOME to its installation directory.'
    }
}
function Invoke-Maven {
    param([string[]]$MavenArgs)
    Push-Location (Join-Path $ProjectRoot 'backend')
    try {
        $localToolRoot = Join-Path (Split-Path $ProjectRoot -Parent) '.tools'
        $extraArgs = @()
        if (Test-Path -LiteralPath "$localToolRoot/m2") {
            $extraArgs += "-Dmaven.repo.local=$localToolRoot/m2"
            $env:MAVEN_USER_HOME = Join-Path $localToolRoot 'maven-user'
        }
        if (Test-Path -LiteralPath "$localToolRoot/settings.xml") { $extraArgs += @('-s',"$localToolRoot/settings.xml") }
        $previousNativePreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            & .\mvnw.cmd @extraArgs @MavenArgs 2>&1 | ForEach-Object { "$_" }
            $mavenExitCode = $LASTEXITCODE
        } finally { $ErrorActionPreference = $previousNativePreference }
        if ($mavenExitCode -ne 0) { throw "Maven failed with exit code $mavenExitCode" }
    } finally { Pop-Location }
}
function Invoke-Docker {
    param([string[]]$DockerArgs)
    $previousNativePreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        & docker @DockerArgs 2>&1 | ForEach-Object { "$_" }
        $dockerExitCode = $LASTEXITCODE
    } finally { $ErrorActionPreference = $previousNativePreference }
    if ($dockerExitCode -ne 0) { throw "Docker failed with exit code $dockerExitCode" }
}
Import-LocalEnvironment
if ($env:DEBUG -notin @('true','false')) { $env:DEBUG = 'false' }
$userDocker = Join-Path $env:LOCALAPPDATA 'Programs/DockerDesktop/resources/bin'
if (-not (Get-Command docker -ErrorAction SilentlyContinue) -and (Test-Path -LiteralPath "$userDocker/docker.exe")) {
    $env:PATH = "$userDocker;$env:PATH"
}
