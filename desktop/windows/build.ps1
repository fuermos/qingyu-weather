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
$cs = Join-Path $here 'QingyuWeatherWidget.cs'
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

$noto = Join-Path $repo 'app\src\main\res\font\noto_sans_sc_medium.otf'
$wenkai = Join-Path $repo 'app\src\main\res\font\lxgwwenkai_lite_regular.ttf'
$licNoto = Join-Path $repo 'app\src\main\assets\licenses\OFL-NotoSansSC.txt'
$licWenkai = Join-Path $repo 'app\src\main\assets\licenses\OFL-LXGWWenKai.txt'
foreach ($f in @($cs, $noto, $wenkai, $licNoto, $licWenkai)) {
    if (-not (Test-Path $f)) { throw "缺少构建所需文件：$f" }
}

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
    "/resource:$noto,NotoSansSC.otf",
    "/resource:$wenkai,LXGWWenKai.ttf",
    "/resource:$licNoto,OFL-NotoSansSC.txt",
    "/resource:$licWenkai,OFL-LXGWWenKai.txt",
    "/out:$out",
    $cs
)

& $csc @argsList
if ($LASTEXITCODE -ne 0) { throw "编译失败，退出码 $LASTEXITCODE" }

$item = Get-Item -LiteralPath $out
$hash = (Get-FileHash -LiteralPath $out -Algorithm SHA256).Hash
Write-Host "构建成功：$($item.FullName)"
Write-Host "大小：$($item.Length) 字节"
Write-Host "SHA-256：$hash"

if ($Run) {
    Start-Process -FilePath $out
}