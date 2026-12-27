#requires -Version 5.1
<#
    构建 Windows 桌面组件（单文件 exe，内嵌 OFL 开源字体与许可文本）
    用法：powershell -ExecutionPolicy Bypass -File build.ps1
#>
param(
    [switch]$Run
)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$repo = (Resolve-Path (Join-Path $here '..\..')).Path
$version = (Get-Content -LiteralPath (Join-Path $repo 'VERSION') -Raw).Trim()
if ($version -notmatch '^\d+\.\d+\.\d+$') { throw "仓库根目录 VERSION 格式应为 x.y.z：$version" }
$cs = Join-Path $here 'QingyuWeatherWidget.cs'
$extCs = Join-Path $here 'DesktopExtension.cs'
$stepCs = Join-Path $here 'StepSync.cs'
$locCs = Join-Path $here 'Localization.cs'
$dist = Join-Path $here 'dist'
New-Item -ItemType Directory -Path $dist -Force | Out-Null
$out = Join-Path $dist 'QingyuWeatherDesktop.exe'

$csc = 'C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe'
if (-not (Test-Path $csc)) {
    $csc = 'C:\Windows\Microsoft.NET\Framework\v4.0.30319\csc.exe'
}
if (-not (Test-Path $csc)) {
    throw '未找到 .NET Framework 4.x 的 csc.exe'
}

# 系统离线 TTS（System.Speech）：Framework 目录可能没有副本，按 GAC 路径回退查找。
$speech = Join-Path (Split-Path -Parent $csc) 'System.Speech.dll'
if (-not (Test-Path -LiteralPath $speech)) {
    $speech = Get-ChildItem -LiteralPath (Join-Path $env:WINDIR 'Microsoft.NET\assembly\GAC_MSIL\System.Speech') -Recurse -Filter 'System.Speech.dll' -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $speech -or -not (Test-Path -LiteralPath $speech)) {
    throw '未找到 System.Speech.dll（.NET Framework 4.x 系统 TTS 依赖）'
}

$noto = Join-Path $repo 'app\src\main\res\font\noto_sans_sc_medium.otf'
$wenkai = Join-Path $repo 'app\src\main\res\font\lxgwwenkai_lite_regular.ttf'
$licNoto = Join-Path $repo 'app\src\main\assets\licenses\OFL-NotoSansSC.txt'
$licWenkai = Join-Path $repo 'app\src\main\assets\licenses\OFL-LXGWWenKai.txt'
$enJson = Join-Path $repo 'app\src\main\resources\i18n\en.json'
foreach ($f in @($cs, $extCs, $stepCs, $locCs, $noto, $wenkai, $licNoto, $licWenkai, $enJson)) {
    if (-not (Test-Path $f)) { throw "缺少构建所需文件：$f" }
}

# 生成程序集版本信息（csc.exe 没有 /version 选项，用 AssemblyVersion 特性注入）
$asmInfo = Join-Path $dist 'AssemblyVersion.g.cs'
@"
using System.Reflection;
[assembly: AssemblyVersion("$version.0")]
[assembly: AssemblyFileVersion("$version.0")]
[assembly: AssemblyInformationalVersion("$version")]
"@ | Set-Content -LiteralPath $asmInfo -Encoding utf8

$argsList = @(
    '/nologo',
    '/target:winexe',
    '/platform:anycpu',
    '/optimize+',
    '/codepage:65001',
    '/r:System.dll',
    '/r:System.Core.dll',
    '/r:System.Drawing.dll',
    '/r:System.Windows.Forms.dll',
    '/r:System.Web.Extensions.dll',
    '/r:Microsoft.VisualBasic.dll',
    "/r:$speech",
    "/resource:$noto,NotoSansSC.otf",
    "/resource:$wenkai,LXGWWenKai.ttf",
    "/resource:$licNoto,OFL-NotoSansSC.txt",
    "/resource:$licWenkai,OFL-LXGWWenKai.txt",
    "/resource:$enJson,i18n-en.json",
    "/out:$out",
    $asmInfo,
    $cs,
    $extCs,
    $stepCs,
    $locCs
)

# Windows 10/11 自带 WinRT 定位元数据：启用系统定位（Wi-Fi/GPS）优先，不可用时自动回退 IP。
$netDir = Split-Path -Parent $csc
$winmdDir = Join-Path $env:SystemRoot 'System32\WinMetadata'
if ((Test-Path (Join-Path $winmdDir 'Windows.Devices.winmd')) -and
    (Test-Path (Join-Path $winmdDir 'Windows.Foundation.winmd')) -and
    (Test-Path (Join-Path $netDir 'System.Runtime.dll'))) {
    $argsList += @(
        '/define:SYSTEM_LOCATION',
        "/r:$netDir\System.Runtime.dll",
        "/r:$netDir\System.Runtime.InteropServices.WindowsRuntime.dll",
        "/r:$winmdDir\Windows.Foundation.winmd",
        "/r:$winmdDir\Windows.Devices.winmd"
    )
}

& $csc @argsList
if ($LASTEXITCODE -ne 0) { throw "编译失败，退出码 $LASTEXITCODE" }

$item = Get-Item -LiteralPath $out
$asset = Join-Path $dist "qingyu-weather-desktop-win-x64-v$version.exe"
Copy-Item -LiteralPath $out -Destination $asset -Force
$hash = (Get-FileHash -LiteralPath $out -Algorithm SHA256).Hash
Write-Host "构建成功：$($item.FullName)"
Write-Host "版本：$version"
Write-Host "大小：$($item.Length) 字节"
Write-Host "SHA-256：$hash"
Write-Host "发布资产：$asset"

if ($Run) {
    Start-Process -FilePath $out
}