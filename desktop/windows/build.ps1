#requires -Version 5.1
<#
    构建 Windows 桌面组件（单文件 exe，内嵌 OFL 开源字体、mili-tts 离线语音与许可文本）
    用法：powershell -ExecutionPolicy Bypass -File build.ps1
#>
param(
    [switch]$Run,
    [string]$OutDir = ''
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
$edgeCs = Join-Path $here 'EdgeTts.cs'
$voiceCs = Join-Path $here 'VoiceTts.cs'
$dist = if ($OutDir) { [System.IO.Path]::GetFullPath($OutDir) } else { Join-Path $here 'dist' }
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
$miliAssets = Join-Path $repo 'app\src\main\assets\mili_tts'
$miliDll = Join-Path $repo 'native\mili_tts\target\x86_64-pc-windows-msvc\release\mili_tts.dll'
$miliTrunk = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-trunk-pn1p0-q8_0.gguf'
$miliYomi = Join-Path $miliAssets 'mili-yomi-zh-q8_0.gguf'
$miliFilmSuqing = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-suqing-pn1p0-q8_0.film.gguf'
$miliFilmLinxi = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-linxi-pn1p0-q8_0.film.gguf'
$miliFilmLuchuan = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-luchuan-pn1p0-q8_0.film.gguf'
$miliFilmAnchorM = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-anchor_m-pn1p0-q8_0.film.gguf'
$miliFilmVivian = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-vivian-pn1p0-q8_0.film.gguf'
$miliFilmSerena = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-serena-pn1p0-q8_0.film.gguf'
$miliFilmSharpF = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-sharp_f-pn1p0-q8_0.film.gguf'
$miliFilmNightF = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-night_f-pn1p0-q8_0.film.gguf'
$miliFilmChildM = Join-Path $miliAssets 'mili-tts-zh-en-v0.3.0-child_m-pn1p0-q8_0.film.gguf'
$licDir = Join-Path $repo 'app\src\main\assets\licenses'
$licMili = Join-Path $licDir 'Apache-2.0-mili-tts.txt'
$licChibi = Join-Path $licDir 'Apache-2.0-chibi-tts-flutter.txt'
$licEdgeGec = Join-Path $licDir 'MIT-tts-edge-java.txt'
$noticeMili = Join-Path $licDir 'NOTICE-mili-tts.txt'
$noticeChibi = Join-Path $licDir 'NOTICE-chibi-tts-flutter.txt'
$noticeEnFrontend = Join-Path $licDir 'NOTICE-mili-tts-en-frontend.txt'
if (-not (Test-Path -LiteralPath $miliDll)) {
    throw "缺少 Windows 内置语音引擎：$miliDll`n请先在 native\mili_tts 下执行 cargo build --release --locked --target x86_64-pc-windows-msvc --lib"
}
foreach ($f in @($cs, $extCs, $stepCs, $locCs, $edgeCs, $voiceCs, $noto, $wenkai, $licNoto, $licWenkai, $enJson,
    $miliTrunk, $miliYomi, $miliFilmSuqing, $miliFilmLinxi, $miliFilmLuchuan,
    $miliFilmAnchorM, $miliFilmVivian, $miliFilmSerena, $miliFilmSharpF, $miliFilmNightF, $miliFilmChildM,
    $licMili, $licChibi, $licEdgeGec, $noticeMili, $noticeChibi, $noticeEnFrontend)) {
    if (-not (Test-Path -LiteralPath $f)) { throw "缺少构建所需文件：$f" }
}
$netDir = Split-Path -Parent $csc
$wpfDir = Join-Path $netDir 'WPF'
foreach ($f in @((Join-Path $wpfDir 'PresentationCore.dll'), (Join-Path $wpfDir 'WindowsBase.dll'), (Join-Path $netDir 'System.Xaml.dll'))) {
    if (-not (Test-Path -LiteralPath $f)) { throw "缺少 WPF 运行时引用（Edge 在线语音 MP3 播放）：$f" }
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
    "/r:$wpfDir\PresentationCore.dll",
    "/r:$wpfDir\WindowsBase.dll",
    "/r:$netDir\System.Xaml.dll",
    "/resource:$miliDll,mili_tts_lib.dll",
    "/resource:$miliTrunk,mili_tts_trunk.gguf",
    "/resource:$miliYomi,mili_tts_yomi.gguf",
    "/resource:$miliFilmSuqing,mili_tts_film_suqing.gguf",
    "/resource:$miliFilmLinxi,mili_tts_film_linxi.gguf",
    "/resource:$miliFilmLuchuan,mili_tts_film_luchuan.gguf",
    "/resource:$miliFilmAnchorM,mili_tts_film_anchor_m.gguf",
    "/resource:$miliFilmVivian,mili_tts_film_vivian.gguf",
    "/resource:$miliFilmSerena,mili_tts_film_serena.gguf",
    "/resource:$miliFilmSharpF,mili_tts_film_sharp_f.gguf",
    "/resource:$miliFilmNightF,mili_tts_film_night_f.gguf",
    "/resource:$miliFilmChildM,mili_tts_film_child_m.gguf",
    "/resource:$licMili,Apache-2.0-mili-tts.txt",
    "/resource:$licChibi,Apache-2.0-chibi-tts-flutter.txt",
    "/resource:$licEdgeGec,MIT-tts-edge-java.txt",
    "/resource:$noticeMili,NOTICE-mili-tts.txt",
    "/resource:$noticeChibi,NOTICE-chibi-tts-flutter.txt",
    "/resource:$noticeEnFrontend,NOTICE-mili-tts-en-frontend.txt",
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
    $locCs,
    $edgeCs,
    $voiceCs
)

# Windows 10/11 自带 WinRT 定位元数据：启用系统定位（Wi-Fi/GPS）优先，不可用时自动回退 IP。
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