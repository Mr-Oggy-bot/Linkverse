. "$PSScriptRoot/common.ps1"
Push-Location $ProjectRoot
try { Invoke-Docker -DockerArgs @('compose','up','-d','--wait') } finally { Pop-Location }
Invoke-Maven -MavenArgs @('spring-boot:run')
