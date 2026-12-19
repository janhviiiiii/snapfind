<#
  Starts SnapFind and opens it in your browser.
    .\start.ps1           only this computer can use it
    .\start.ps1 -Phone    phones on your Wi-Fi can too, with the PIN it shows
    .\start.ps1 -Demo     made-up samples only, kept apart from your own files
    .\start.ps1 -Accounts people sign up, and each has a private library. Kept apart from your own files.
    .\start.ps1 -Online   accounts, on a public https link from this computer. New people need the invite code it shows.
    .\start.ps1 -Rebuild  build again after changing the code
#>
param([switch]$Phone, [switch]$Demo, [switch]$Accounts, [switch]$Online, [switch]$Rebuild)
$ErrorActionPreference = 'Stop'
if ($Online) {
    if ($Demo -or $Phone) { throw 'Use -Online on its own. The demo is already part of it.' }
    $Accounts = $true # never put the personal library on the internet
}
if ($Accounts -and $Demo) { throw 'Pick either -Accounts or -Demo.' }
if ($Accounts -and $Phone) {
    throw 'Wi-Fi here is not encrypted, so passwords would travel in the open. Use -Accounts on this computer, or put SnapFind on a web host with https (see README.md).'
}
$root = $PSScriptRoot
$tools = 'D:\DevTools'

$jdk = Get-ChildItem $tools -Directory -Filter 'jdk-21*' -ErrorAction SilentlyContinue | Select-Object -Last 1
if ($jdk) { $env:JAVA_HOME = $jdk.FullName }
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
$jar = Join-Path $root 'server\target\snapfind.jar'

if ($Rebuild -or -not (Test-Path $jar)) {
    Write-Host 'Building SnapFind. The first time takes a few minutes.'
    Push-Location (Join-Path $root 'app')
    try {
        if (-not (Test-Path 'node_modules')) { npm install --cache "$tools\npm-cache"; if ($LASTEXITCODE) { throw 'npm install failed' } }
        npm run build; if ($LASTEXITCODE) { throw 'The app did not build' }
    } finally { Pop-Location }
    $maven = Get-ChildItem $tools -Directory -Filter 'apache-maven-*' -ErrorAction SilentlyContinue | Select-Object -Last 1
    $mvn = if ($maven) { Join-Path $maven.FullName 'bin\mvn.cmd' } else { 'mvn' }
    & $mvn -q -f (Join-Path $root 'server\pom.xml') package '-DskipTests'
    if ($LASTEXITCODE) { throw 'The server did not build' }
}

$data = Join-Path $root $(if ($Demo) { 'data-demo' } elseif ($Accounts) { 'data-accounts' } else { 'data' })
$temp = Join-Path $data 'tmp'
New-Item -ItemType Directory -Force $temp | Out-Null
$env:SNAPFIND_DATA = $data.Replace('\', '/')
$env:SNAPFIND_TESSDATA = (Join-Path $root 'tessdata').Replace('\', '/')
$env:SNAPFIND_MODE = if ($Accounts) { 'accounts' } else { 'personal' }
$env:SNAPFIND_DEMO = if ($Demo) { 'true' } else { 'false' }
$env:SNAPFIND_BIND = '127.0.0.1'
$env:SNAPFIND_PIN = ''
$env:SNAPFIND_FORWARDED = 'none'
$env:SNAPFIND_INVITE = ''
$env:SNAPFIND_MAX_ACCOUNTS = '100'

if ($Online) {
    $tunnel = Join-Path $tools 'cloudflared\cloudflared.exe'
    if (-not (Test-Path $tunnel)) { throw "Cloudflare's tunnel program is missing. Put cloudflared.exe in $tools\cloudflared (see README.md)." }
    # Kept between runs. Delete this file to get a new code.
    $inviteFile = Join-Path $data 'invite.txt'
    if (-not (Test-Path $inviteFile)) {
        $bytes = New-Object byte[] 12
        [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        -join ($bytes | ForEach-Object { 'abcdefghjkmnpqrstuvwxyz23456789'[$_ % 31] }) | Set-Content $inviteFile -Encoding ascii
    }
    $env:SNAPFIND_INVITE = (Get-Content $inviteFile -Raw).Trim()
    if ($env:SNAPFIND_INVITE.Length -lt 8) { throw "The code in $inviteFile is too short to be safe. Use at least 8 characters, or delete the file to get a new one." }
    $env:SNAPFIND_MAX_ACCOUNTS = '20' # at 500 MB each, so strangers can't fill the disk
    $env:SNAPFIND_FORWARDED = 'native' # the tunnel adds https, and says who each visitor is
}

if ($Phone) {
    # Kept between runs, so your phone stays signed in. Delete this file to get a new PIN.
    $pinFile = Join-Path $data 'pin.txt'
    if (-not (Test-Path $pinFile)) {
        $bytes = New-Object byte[] 4
        [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        ('{0:D6}' -f ([BitConverter]::ToUInt32($bytes, 0) % 1000000)) | Set-Content $pinFile -Encoding ascii
    }
    $env:SNAPFIND_PIN = (Get-Content $pinFile -Raw).Trim()
    $env:SNAPFIND_BIND = '0.0.0.0'
    Write-Host "`nPhone PIN: $env:SNAPFIND_PIN" -ForegroundColor Yellow
    Write-Host 'On your phone, open one of these:'
    Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.IPAddress -match '^(192\.168|10|172\.(1[6-9]|2\d|3[01]))\.' } |
        ForEach-Object { Write-Host "  http://$($_.IPAddress):8080" -ForegroundColor Yellow }
    Write-Host "If Windows asks about the firewall, allow private networks.`n"
}

# Swap with a SnapFind that's already running, so changing mode is one command
Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -like "*$jar*" } | ForEach-Object {
    Write-Host 'Closing the SnapFind that was already running.'
    Stop-Process -Id $_.ProcessId -Force
    Wait-Process -Id $_.ProcessId -Timeout 10 -ErrorAction SilentlyContinue
}

$public = $null
if ($Online) {
    Get-CimInstance Win32_Process -Filter "Name='cloudflared.exe'" | Where-Object { $_.ExecutablePath -eq $tunnel } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
    $log = Join-Path $data 'tunnel.log'
    $public = Start-Process $tunnel -ArgumentList 'tunnel', '--no-autoupdate', '--url', 'http://127.0.0.1:8080' -RedirectStandardError $log -NoNewWindow -PassThru
    $link = $null
    for ($i = 0; $i -lt 60 -and -not $link; $i++) {
        Start-Sleep 1
        $link = [regex]::Match((Get-Content $log -Raw -ErrorAction SilentlyContinue), 'https://[a-z0-9-]+\.trycloudflare\.com').Value
    }
    if (-not $link) { if (-not $public.HasExited) { $public.Kill() }; throw "The public link didn't open. Check your internet connection, then look in $log." }
    $link | Set-Content (Join-Path $data 'link.txt') -Encoding ascii
    Write-Host "`nSnapFind is online at:  $link" -ForegroundColor Yellow
    Write-Host "Invite code to sign up:  $env:SNAPFIND_INVITE" -ForegroundColor Yellow
    Write-Host "It works while this window is open and the computer is awake. The link changes each time.`n"
}

$opener = Start-Job { for ($i = 0; $i -lt 60; $i++) { try { Invoke-WebRequest 'http://localhost:8080/api/status' -UseBasicParsing | Out-Null; Start-Process 'http://localhost:8080'; break } catch { Start-Sleep 1 } } }
Write-Host 'SnapFind is starting at http://localhost:8080. Press Ctrl+C here to stop it.'
try { & $java '--enable-native-access=ALL-UNNAMED' "-Djava.io.tmpdir=$temp" -jar $jar } finally {
    Remove-Job $opener -Force
    if ($public -and -not $public.HasExited) { $public.Kill() }
}
