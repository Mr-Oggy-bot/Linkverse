param([string]$BaseUrl='http://localhost:8080',[string]$Email='demo@linkverse.local',[string]$Password='')
. "$PSScriptRoot/common.ps1"
if (-not $Password) {
    $bytes = New-Object byte[] 18
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $Password = [Convert]::ToBase64String($bytes) + '!a1'
}
$body = @{email=$Email;password=$Password;displayName='Demo Student'} | ConvertTo-Json
try { $auth = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/register" -ContentType 'application/json' -Body $body }
catch {
    if ([int]$_.Exception.Response.StatusCode -ne 409) { throw }
    $auth = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/login" -ContentType 'application/json' -Body $body
}
$headers = @{Authorization="Bearer $($auth.data.accessToken)"}
$result = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/demo/seed" -Headers $headers
Write-Host "Demo email: $Email"
Write-Host "Demo password (local only): $Password"
$result | ConvertTo-Json -Depth 6
Write-Host 'Use dataset=synthetic in analytics. Save the password if you want to reuse this account.'
