$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$runtimeDirectory = Join-Path $projectRoot '.runtime'
New-Item -ItemType Directory -Path $runtimeDirectory -Force | Out-Null
$archivePath = Join-Path $runtimeDirectory 'linkverse-deployment-source.zip'
$excludedDirectories = @('node_modules','target','dist','.runtime','.git','.idea','.vscode','.sites-runtime')
function Get-DeploymentFiles([string]$Directory) {
    foreach ($entry in Get-ChildItem -LiteralPath $Directory -Force) {
        if ($entry.PSIsContainer) {
            if ($entry.Name -notin $excludedDirectories) { Get-DeploymentFiles $entry.FullName }
        } elseif (
            ($entry.Name -notlike '.env*' -or $entry.Name -eq '.env.example') -and
            $entry.Extension -notin @('.log','.tsbuildinfo','.pem','.key','.p12','.pfx') -and
            $entry.Name -notin @('id_rsa','id_ed25519')
        ) { $entry }
    }
}
$files = @(Get-DeploymentFiles $projectRoot)
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
if (Test-Path -LiteralPath $archivePath) { Remove-Item -LiteralPath $archivePath }
$archive = [IO.Compression.ZipFile]::Open($archivePath, [IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($file in $files) {
        $relative = $file.FullName.Substring($projectRoot.Length + 1).Replace('\','/')
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,$file.FullName,$relative,[IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally { $archive.Dispose() }
$hash = (Get-FileHash -LiteralPath $archivePath -Algorithm SHA256).Hash
Write-Output "Deployment source archive: $archivePath"
Write-Output "Files: $($files.Count)"
Write-Output "SHA256: $hash"
Write-Output 'Excluded local environment files, credentials, private keys, database/runtime data, dependencies and generated builds.'
