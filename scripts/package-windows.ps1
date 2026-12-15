<#
.SYNOPSIS
  강의실 사용관리를 Windows Portable(zip)로 빌드하고 코드 서명한다.

.DESCRIPTION
  1. gradlew.bat :desktopApp:createDistributable 로 설치 없이 실행되는 폴더를 만든다.
  2. 그 안에서 아직 서명이 없는 exe/dll 에 signtool 로 서명하고 타임스탬프를 붙인 뒤, 서명을 확인한다.
  3. 폴더를 zip 으로 묶는다. (서명 뒤에 묶어야 서명이 깨지지 않는다)

  결과: desktopApp\build\portable\pclectmng-<버전>-win-<x64|arm64>.zip
  Windows 에서만 동작한다. (jpackage 는 다른 OS 용으로 빌드하지 못한다)

.PARAMETER CertThumbprint
  서명에 쓸 인증서의 지문(SHA1, 16진수 40자). 현재 사용자 또는 로컬 컴퓨터의 '개인'(My) 인증서 저장소에 있어야 한다.
  USB 토큰에 든 인증서도 토큰을 꽂으면 이 저장소에 보인다. 공백이나 보이지 않는 문자가 섞여 있어도 걸러 낸다.

.PARAMETER TimestampUrl
  RFC 3161 타임스탬프 서버. 타임스탬프가 있어야 인증서가 만료된 뒤에도 서명이 유효하다.

.PARAMETER SignTool
  signtool.exe 경로. 주지 않으면 PATH 와 Windows SDK 설치 폴더에서 찾는다.

.PARAMETER SkipSign
  서명 없이 zip 만 만든다(시험용). 파일 이름 끝에 -unsigned 가 붙는다.

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File scripts\package-windows.ps1 -CertThumbprint 0123456789ABCDEF0123456789ABCDEF01234567

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File scripts\package-windows.ps1 -SkipSign
#>
[CmdletBinding(DefaultParameterSetName = 'Sign')]
param(
    [Parameter(Mandatory, ParameterSetName = 'Sign')]
    [string] $CertThumbprint,

    [Parameter(ParameterSetName = 'Sign')]
    [string] $TimestampUrl = 'http://timestamp.digicert.com',

    [Parameter(ParameterSetName = 'Sign')]
    [string] $SignTool,

    [Parameter(Mandatory, ParameterSetName = 'NoSign')]
    [switch] $SkipSign
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$appName = 'pclectmng'   # desktopApp/build.gradle.kts 의 packageName
$appDir = Join-Path $root "desktopApp\build\compose\binaries\main\app\$appName"
$outDir = Join-Path $root 'desktopApp\build\portable'

# 버전은 build.gradle.kts 의 packageVersion 을 그대로 쓴다
$versionLine = Select-String -Path (Join-Path $root 'desktopApp\build.gradle.kts') -Pattern 'packageVersion\s*=\s*"([^"]+)"' |
    Select-Object -First 1
if (-not $versionLine) { throw 'desktopApp\build.gradle.kts 에서 packageVersion 을 찾지 못했어요.' }
$version = $versionLine.Matches[0].Groups[1].Value

# 서명 준비는 빌드 전에 확인해서, 오래 걸리는 빌드 뒤에 실패하지 않게 한다
if (-not $SkipSign) {
    $CertThumbprint = $CertThumbprint -replace '[^0-9A-Fa-f]', ''
    if ($CertThumbprint.Length -ne 40) {
        throw "인증서 지문은 16진수 40자여야 해요. (받은 값: '$CertThumbprint')"
    }

    $machineStore = $false
    $cert = Get-ChildItem Cert:\CurrentUser\My | Where-Object Thumbprint -eq $CertThumbprint
    if (-not $cert) {
        $cert = Get-ChildItem Cert:\LocalMachine\My | Where-Object Thumbprint -eq $CertThumbprint
        $machineStore = [bool]$cert
    }
    if (-not $cert) {
        throw "지문이 $CertThumbprint 인 인증서가 '개인' 인증서 저장소(현재 사용자, 로컬 컴퓨터)에 없어요. USB 토큰이면 꽂혀 있는지 확인해 주세요."
    }

    if (-not $SignTool) {
        $onPath = Get-Command signtool.exe -ErrorAction SilentlyContinue
        if ($onPath) {
            $SignTool = $onPath.Path
        } else {
            $kits = Join-Path ${env:ProgramFiles(x86)} 'Windows Kits\10\bin'
            $found = Get-ChildItem $kits -Recurse -Filter signtool.exe -ErrorAction SilentlyContinue |
                Where-Object { $_.Directory.Name -eq 'x64' } |
                Sort-Object { $_.Directory.Parent.Name } -Descending |
                Select-Object -First 1
            if ($found) { $SignTool = $found.FullName }
        }
    }
    if (-not $SignTool -or -not (Test-Path $SignTool)) {
        throw "signtool.exe 를 찾지 못했어요. Windows SDK 의 'Windows SDK Signing Tools for Desktop Apps' 를 설치하거나 -SignTool 로 경로를 주세요."
    }

    Write-Host "서명 인증서: $($cert.Subject)"
    Write-Host "signtool: $SignTool"
}

Write-Host ''
Write-Host "1/3 빌드 (버전 $version)" -ForegroundColor Cyan
Push-Location $root
try {
    & .\gradlew.bat :desktopApp:createDistributable
    if ($LASTEXITCODE -ne 0) { throw "Gradle 빌드가 실패했어요. (종료 코드 $LASTEXITCODE)" }
} finally {
    Pop-Location
}

$exe = Join-Path $appDir "$appName.exe"
if (-not (Test-Path $exe)) { throw "빌드는 끝났는데 $exe 가 없어요." }

if ($SkipSign) {
    Write-Host ''
    Write-Host '2/3 서명 건너뜀 (-SkipSign)' -ForegroundColor Yellow
} else {
    Write-Host ''
    Write-Host '2/3 서명' -ForegroundColor Cyan

    # 이미 서명된 파일(JDK 배포사가 서명한 런타임 DLL 등)은 그대로 두고, 서명이 없는 것만 서명한다
    $targets = @(
        Get-ChildItem -Path $appDir -Recurse -Include *.exe, *.dll |
            Where-Object { (Get-AuthenticodeSignature -FilePath $_.FullName).Status -eq 'NotSigned' } |
            ForEach-Object { $_.FullName }
    )

    if ($targets.Count -gt 0) {
        $targets | ForEach-Object { Write-Host "  $($_.Substring($appDir.Length + 1))" }
        $storeArgs = @()
        if ($machineStore) { $storeArgs = @('/sm') }
        & $SignTool sign /fd sha256 /tr $TimestampUrl /td sha256 /sha1 $CertThumbprint @storeArgs @targets
        if ($LASTEXITCODE -ne 0) { throw "signtool 서명이 실패했어요. (종료 코드 $LASTEXITCODE)" }
    } else {
        Write-Host '  서명이 없는 파일이 없어요.'
    }

    $toVerify = @(@($exe) + $targets | Select-Object -Unique)
    & $SignTool verify /pa @toVerify
    if ($LASTEXITCODE -ne 0) {
        throw "서명 확인이 실패했어요. (종료 코드 $LASTEXITCODE) 자체 서명 인증서라면 이 PC의 '신뢰할 수 있는 루트 인증 기관'에도 들어 있어야 해요."
    }
}

Write-Host ''
Write-Host '3/3 압축' -ForegroundColor Cyan

# 어느 CPU 용인지는 exe 의 PE 헤더(Machine 필드)로 판단한다. (런타임 release 파일에는 CPU 정보가 없다)
$exeBytes = [System.IO.File]::ReadAllBytes($exe)
$peOffset = [BitConverter]::ToInt32($exeBytes, 0x3C)
$machine = [BitConverter]::ToUInt16($exeBytes, $peOffset + 4)
$arch = switch ($machine) {
    0x8664 { 'x64' }
    0xAA64 { 'arm64' }
    default { throw ("{0} 의 CPU 종류(0x{1:X4})를 알 수 없어요." -f $exe, $machine) }
}

$suffix = ''
if ($SkipSign) { $suffix = '-unsigned' }
$zip = Join-Path $outDir "$appName-$version-win-$arch$suffix.zip"

New-Item -ItemType Directory -Force -Path $outDir | Out-Null
if (Test-Path $zip) { Remove-Item $zip }
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
# 마지막 인자 true: zip 안에 pclectmng\ 폴더째 넣어서, 풀면 폴더 하나가 생기게 한다
[System.IO.Compression.ZipFile]::CreateFromDirectory($appDir, $zip, [System.IO.Compression.CompressionLevel]::Optimal, $true)

Write-Host ''
Write-Host "완료: $zip" -ForegroundColor Green
