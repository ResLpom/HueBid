$ErrorActionPreference = 'Stop'

# Local-only HueBid eKYC mock launcher. This version targets the existing HueBid
# database by explicit user choice, while keeping mock evidence in a separate folder.
# It writes test-account/eKYC records to HueBid. Never use on a public host or with real IDs.
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $projectRoot

if (-not (Test-Path (Join-Path $projectRoot 'pom.xml'))) {
    throw 'Khong tim thay pom.xml. Hay chay script tu thu muc scripts cua huebid-backend.'
}

# Load only local SQL credentials and JWT secret from .env if the current shell
# has not already supplied them. DB_NAME/profile values are deliberately overridden below.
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

# Explicitly target the existing local HueBid database. The provider requires
# both this opt-in and a local SQL Server URL; remote hosts and prod profile are rejected.
$env:DB_HOST = 'localhost'
$env:DB_PORT = '1433'
$env:DB_NAME = 'HueBid'
$env:HUEBID_QR_ENABLED = 'false' # Never enable live bank-transfer QR in this local mock launcher.
$env:HUEBID_MOCK_EKYC_ENABLED = 'true'
$env:HUEBID_MOCK_EKYC_ALLOW_MAIN_DB = 'true'
$env:SPRING_PROFILES_ACTIVE = 'dev,ekyc-mock'
$env:SERVER_ADDRESS = '127.0.0.1'

# Controlled demo OTP: email and SMS codes are written to this backend Terminal.
# This is not real email/SMS delivery. Keep the tunnel behind Cloudflare Access.
$env:HUEBID_DEV_OTP_LOG_ENABLED = 'true'
$env:HUEBID_DEV_SMS_OTP_LOG_ENABLED = 'true'

$mockRoot = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'HueBid-Mock'
$env:HUEBID_EKYC_STORAGE_DIR = Join-Path $mockRoot 'ekyc'
New-Item -ItemType Directory -Force -Path $env:HUEBID_EKYC_STORAGE_DIR | Out-Null

Write-Host ''
Write-Host '=== HUEBID LOCAL eKYC MOCK - EXISTING DATABASE ===' -ForegroundColor Cyan
Write-Host 'Profiles : dev,ekyc-mock'
Write-Host 'Database : localhost:1433 / HueBid'
Write-Host "Files    : $env:HUEBID_EKYC_STORAGE_DIR"
Write-Host 'OTP      : EMAIL + SMS mo phong; xem ma trong Terminal (DEV ONLY)'
Write-Host 'QR       : disabled in this local eKYC mock launcher.'
Write-Host 'Mock     : chi tao du lieu OCR/khuon mat gia lap; KHONG xac minh danh tinh that.' -ForegroundColor Yellow
Write-Host 'CANH BAO: Tai khoan test va ho so eKYC mock se duoc ghi vao HueBid.' -ForegroundColor Yellow
Write-Host 'Khong dung CCCD/anh mat that. Khong dua che do nay len hosting/cong khai.' -ForegroundColor Yellow
Write-Host 'Neu dung Cloudflare Tunnel, bat Cloudflare Access va gioi han email nguoi duoc phep.' -ForegroundColor Yellow
Write-Host 'OTP chi duoc in tren Terminal Backend; day khong phai email/SMS that.' -ForegroundColor Yellow
Write-Host ''
$confirmation = Read-Host 'Nhap HUEBID de xac nhan tiep tuc tren database HueBid'
if ($confirmation -cne 'HUEBID') {
    throw 'Da huy. Khong khoi dong eKYC Mock va khong ket noi database HueBid.'
}

if (Get-Command mvn -ErrorAction SilentlyContinue) {
    mvn spring-boot:run
} else {
    if (-not (Test-Path (Join-Path $projectRoot 'mvnw.cmd'))) {
        throw 'Khong tim thay mvnw.cmd va may cung chua cai Maven.'
    }
    .\mvnw.cmd spring-boot:run
}
exit $LASTEXITCODE
