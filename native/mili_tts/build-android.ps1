param(
    [string]$Ndk = "",
    [string]$Cargo = "cargo",
    [switch]$NoCopy
)

$ErrorActionPreference = "Stop"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$repo = (Resolve-Path (Join-Path $here "..\..")).Path

function Find-Ndk {
    param([string]$Explicit)
    if ($Explicit) { return (Resolve-Path $Explicit).Path }
    foreach ($candidate in @($env:ANDROID_NDK_HOME, $env:ANDROID_NDK_ROOT)) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) { return (Resolve-Path $candidate).Path }
    }
    $roots = @()
    if ($env:ANDROID_HOME) { $roots += $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { $roots += $env:ANDROID_SDK_ROOT }
    if ($env:LOCALAPPDATA) { $roots += (Join-Path $env:LOCALAPPDATA "Android\Sdk") }
    $roots += "D:\dev\android-sdk"
    foreach ($root in ($roots | Select-Object -Unique)) {
        $ndkDir = Join-Path $root "ndk"
        if (Test-Path -LiteralPath $ndkDir) {
            $latest = Get-ChildItem -LiteralPath $ndkDir -Directory | Sort-Object Name -Descending | Select-Object -First 1
            if ($latest) { return $latest.FullName }
        }
    }
    throw "找不到 Android NDK，请通过 -Ndk 指定路径或设置 ANDROID_NDK_HOME。"
}

$ndkRoot = Find-Ndk $Ndk
$clang = Join-Path $ndkRoot "toolchains\llvm\prebuilt\windows-x86_64\bin\clang.exe"
if (-not (Test-Path -LiteralPath $clang)) {
    throw "找不到 NDK clang：$clang"
}

$targets = @(
    @{ Triple = "aarch64-linux-android"; Abi = "arm64-v8a"; ClangTarget = "aarch64-linux-android26"; EnvName = "CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"; Page16K = $true },
    @{ Triple = "x86_64-linux-android"; Abi = "x86_64"; ClangTarget = "x86_64-linux-android26"; EnvName = "CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER"; Page16K = $true },
    @{ Triple = "armv7-linux-androideabi"; Abi = "armeabi-v7a"; ClangTarget = "armv7a-linux-androideabi26"; EnvName = "CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER"; Page16K = $false }
)

Push-Location $here
try {
    foreach ($t in $targets) {
        Write-Host "==> Building $($t.Abi) ($($t.Triple))"
        Set-Item -Path "Env:$($t.EnvName)" -Value $clang
        $flags = "-C link-arg=--target=$($t.ClangTarget)"
        if ($t.Page16K) {
            $flags += " -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,-z,common-page-size=16384"
        }
        $env:RUSTFLAGS = $flags
        & $Cargo build --release --locked --target $t.Triple --lib
        if ($LASTEXITCODE -ne 0) { throw "cargo build 失败：$($t.Triple)" }
        $so = Join-Path $here "target\$($t.Triple)\release\libmili_tts.so"
        if (-not (Test-Path -LiteralPath $so)) { throw "未生成产物：$so" }
        if (-not $NoCopy) {
            $destDir = Join-Path $repo "app\src\main\jniLibs\$($t.Abi)"
            New-Item -ItemType Directory -Force -Path $destDir | Out-Null
            Copy-Item -LiteralPath $so -Destination (Join-Path $destDir "libmili_tts.so") -Force
            Write-Host "    copied -> app/src/main/jniLibs/$($t.Abi)/libmili_tts.so"
        }
    }
} finally {
    Pop-Location
}

Write-Host "完成。模型资源位于 app/src/main/assets/mili_tts/；如上游模型有变动，请同步更新 MiliTtsModels.kt 中的文件名、大小与 SHA-256。"
