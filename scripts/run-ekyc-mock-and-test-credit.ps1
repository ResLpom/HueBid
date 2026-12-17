$ErrorActionPreference = 'Stop'

# LOCAL-ONLY combined launcher:
# - synthetic eKYC OCR/face verification
# - ADMIN test wallet credit
# Both are restricted to the local HueBidDemo database.
# The real HueBid database and live SePay QR are deliberately not enabled.

$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $projectRoot

if (-not (Test-Path (Join-Path $projectRoot 'pom.xml'))) {
    throw 'Khong tim thay pom.xml. Hay chay script tu thu muc scripts cua huebid-backend.'
}

# Load only local SQL credentials and JWT secret from .env when not already set.
$envFile = Join-Path $projectRoot '.env'
if (Test-Path $envFile) {
    foreach ($line in Get-Content $envFile) {
        $trimmed = $line.Trim()
        if ([string]::IsNullOrWhiteSpace($trimmed) -or $trimmed.StartsWith('#')) { continue }
        if ($trimmed -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
            $key = $Matches[1]
            $value = $Matches[2].Trim()
            if (($value.StartsWith('"') -and $value.EndsWith('"')) -or
                ($value.StartsWith("'") -and $value.EndsWith("'"))) {
                $value = $value.Substring(1, $value.Length - 2)
            }
            if ($key -in @('DB_USER', 'DB_PASSWORD', 'JWT_SECRET') -and
                [string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($key, 'Process'))) {
                [Environment]::SetEnvironmentVariable($key, $value, 'Process')
            }
        }
    }
}

if ([string]::IsNullOrWhiteSpace($env:DB_USER)) {
    $env:DB_USER = Read-Host 'Nhap SQL Server login (DB_USER)'
}
if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) {
    $securePassword = Read-Host 'Nhap SQL Server password (DB_PASSWORD)' -AsSecureString
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    try {
        $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
}
if ([string]::IsNullOrWhiteSpace($env:JWT_SECRET)) {
    # Compatible with Windows PowerShell 5.1 / .NET Framework.
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    $randomBytes = New-Object byte[] 32
    try {
        $rng.GetBytes($randomBytes)
        $env:JWT_SECRET = [BitConverter]::ToString($randomBytes).Replace('-', '')
    }
    finally {
        $rng.Dispose()
    }
}

# Hard safety boundary: local HueBidDemo only.
$env:DB_HOST = 'localhost'
$env:DB_PORT = '1433'
$env:DB_NAME = 'HueBidDemo'
$env:SPRING_PROFILES_ACTIVE = 'dev,ekyc-mock'
$env:SERVER_ADDRESS = '127.0.0.1'

# Enable the two requested test-only features.
$env:HUEBID_MOCK_EKYC_ENABLED = 'true'
$env:HUEBID_MOCK_EKYC_ALLOW_MAIN_DB = 'false'
$env:HUEBID_ADMIN_TEST_CREDIT_ENABLED = 'true'
$env:HUEBID_ADMIN_TEST_CREDIT_DATABASES = 'HueBidDemo'

# Keep unrelated/demo financial flows and real bank QR disabled.
$env:HUEBID_DEMO_MONEY_ENABLED = 'false'
$env:HUEBID_QR_ENABLED = 'false'

# Isolated evidence directory; never mix with the HueBid main-database mock files.
$mockRoot = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'HueBid-Mock\HueBidDemo'
$env:HUEBID_EKYC_STORAGE_DIR = Join-Path $mockRoot 'ekyc'
New-Item -ItemType Directory -Force -Path $env:HUEBID_EKYC_STORAGE_DIR | Out-Null

Write-Host ''
Write-Host '=== HUEBID LOCAL DEMO: eKYC MOCK + ADMIN TEST CREDIT ===' -ForegroundColor Cyan
Write-Host 'Profiles          : dev,ekyc-mock'
Write-Host 'Database          : localhost:1433 / HueBidDemo'
Write-Host 'ADMIN test credit : ENABLED (HueBidDemo only)' -ForegroundColor Green
Write-Host 'eKYC face mock    : ENABLED (synthetic result; no real identity check)' -ForegroundColor Green
Write-Host 'Live SePay QR     : DISABLED' -ForegroundColor Yellow
Write-Host "Mock files        : $env:HUEBID_EKYC_STORAGE_DIR"
Write-Host 'OTP               : xem ma OTP trong Terminal neu DEV OTP logging duoc bat'
Write-Host ''
Write-Host 'CANH BAO: Du lieu test chi duoc ghi vao HueBidDemo.' -ForegroundColor Yellow
Write-Host 'Khong upload CCCD/anh mat that. Khong dua profile dev/ekyc-mock len hosting.' -ForegroundColor Yellow
Write-Host 'Database HueBid that khong duoc script nay su dung.' -ForegroundColor Yellow
Write-Host ''
$confirmation = Read-Host 'Nhap HUEBIDDEMO de xac nhan chay hai tinh nang tren database HueBidDemo'
if ($confirmation -cne 'HUEBIDDEMO') {
    throw 'Da huy. Khong khoi dong HueBidDemo combined demo.'
}

# Clean first to remove stale .class files from previous package locations.
if (Get-Command mvn -ErrorAction SilentlyContinue) {
    mvn clean spring-boot:run
} else {
    if (-not (Test-Path (Join-Path $projectRoot 'mvnw.cmd'))) {
        throw 'Khong tim thay mvnw.cmd va may cung chua cai Maven.'
    }
    .\mvnw.cmd clean spring-boot:run
}
exit $LASTEXITCODE
