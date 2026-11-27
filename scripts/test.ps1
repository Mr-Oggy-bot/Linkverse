. "$PSScriptRoot/common.ps1"
# Testcontainers starts isolated PostgreSQL and Redis containers on random ports.
Invoke-Maven -MavenArgs @('-B','clean','verify')
