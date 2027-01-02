# Windows 桌面组件

适用：**Windows 10 / 11**（.NET Framework 4.x 系统自带，无需安装运行时）。

一个单文件 exe，不写注册表敏感项，内置 SIL OFL 开源字体、mili-tts 离线精修语音（9 个音色）与原生引擎；配置保存在 `%APPDATA%\QingyuWeatherDesktop\`，卸载直接删除 exe 即可。

## 功能

- 当前天气：温度、体感、天气现象、湿度、最高/最低、风向风速、US AQI；日期行显示「公历 + 星期（节日当天替换为节日名）· 农历」，仅交节当天追加节气名（离线内嵌 1999–2060 年农历与节气表，不联网、不新增依赖）
- **6 小时逐小时预报**（含降水概率 ≥20% 提示）+ 未来 3 天
- 窗口：无边框、圆角、透明、不抢焦点、**固定在桌面层（不置顶、不遮挡其他窗口）**，可拖动；带系统托盘图标（**右键托盘图标**弹出完整菜单，含「刷新天气、显示/隐藏组件、切换城市、主题皮肤、字体、字体大小、刷新间隔、窗口透明度、开机启动、检查更新、查看运行日志、开源许可、退出」；双击托盘图标显示组件）
- 右上角按钮：`文` 切换字体、`Aa` 调整字号（5 档：小 90% / 标准 100% / 大 115% / 特大 135% / 超大 160%，组件整体等比缩放）、`◐` 切换主题（11 套）、`↻` 手动刷新（刷新时不跳转）、`▾/▴` 展开/收起扩展面板
- 透明度：右键 / 托盘菜单「窗口透明度」可选 100% / 90% / 80% / 70% / 60% / 50% / 40% / 30%，即改即生效并写入配置
- 左上角点击城市名弹出**下拉菜单**：城市勾选列表 +「自动定位」+「启动时自动定位」+「添加城市…」
- **自动定位**：启动时默认先尝试系统定位（Windows 位置服务，Wi‑Fi/GPS，需在系统设置中允许桌面应用访问位置；系统位置请求最长等待 12 秒，不会弹出阻塞式授权提示），失败或未授权时立即回退国内 IP 库（太平洋电脑网 / vore.top / ipwho.is，城市级精度）；定位坐标或 IP 城市名通过 Photon（OpenStreetMap）转换为简体城市 / 区县名与坐标。右键菜单「切换城市 → 自动定位」可随时手动定位，也可取消勾选「启动时自动定位」。手动选择或添加城市后会自动关闭启动自动定位，避免覆盖用户选择；定位失败时保留当前城市，手动定位失败会弹窗提示。若出现异常会记录到 `%APPDATA%\QingyuWeatherDesktop\crash.log`，不会直接退出。
- **添加城市**：点击城市名 →「添加城市…」，支持输入全国任意城市、县级市与区县（如「宁乡」「长沙」「北京」）或拼音，使用 Photon（OpenStreetMap，ODbL）搜索并按 city / county / district 精确排序，Open-Meteo Geocoding 仅作兜底。
- 11 套主题：深色玻璃、浅色卡片、暖阳橘、深海蓝、极简灰、赛博霓虹、林境冒险、精灵乐园、史诗符文、粉彩少女、国风青瓷
  - 后 6 套为原创主题视觉（渐变、网格/光斑/圆点/符文/气泡/水墨山形），**不使用任何第三方 IP 名称、标志或素材**
- 3 种字体：系统默认（微软雅黑 UI）、思源黑体 Noto Sans SC、霞鹜文楷 LXGW WenKai（后两者内嵌，SIL OFL 1.1）
- 右键菜单 / 托盘菜单：刷新天气、切换/添加城市（联网地理编码）、**展开/收起扩展面板**、**天气数据源（Open-Meteo / 小米天气）**、**天气闹钟（开关/时间/重复/语音引擎/试听）**、主题皮肤、字体、字体大小（5 档，菜单项标注 90%–160%）、刷新间隔（30/60/120 分钟）、固定在桌面（只读勾选）、窗口透明度、开机自动启动、检查更新、查看运行日志、开源许可、隐藏到托盘、退出；切换字号后状态行短暂显示「字号：当前档位 百分比」
- **天气数据源**：右键/托盘菜单「天气数据源」可切换 **Open-Meteo（推荐，开放许可）** 或 **小米天气（非官方接口，个人学习自用）**；小米源显示接口返回的国内 AQI，天气码自动转换为桌面端通用码，底部来源和开源许可弹窗同步更新；不同数据源的缓存分别标记，切换后不会误读旧源缓存，旧配置自动默认 Open-Meteo
- **天气闹钟（v1.11.1）**：右键/托盘菜单「天气闹钟」可开关、设置时间（24 小时制，如 `06:20`）、选择重复（每天 / 工作日 / 周末）、切换内置/在线/系统语音并「试听天气播报」。**提前 1 分钟刷新当前城市数据**，到点立即用最新缓存弹托盘气泡并播报「问候 + 城市 + 今日天气 + 今日低高温 + 当前温度 + 降水带伞提醒」，不在播报前等待网络（刷新未完成时直接用现有缓存准时播报）；语音不可用时先回退系统 TTS，仍失败则提示音鸣响约 6 秒兜底。试听仍可主动刷新（最多等 12 秒）。需保持程序运行（可隐藏到托盘），退出或关机期间不会响铃；设置、提前刷新与触发均写入 `config.json` / `runtime.log`
- **语音播报引擎（与 Android 对齐）**：右键/托盘菜单「天气闹钟 → 语音引擎」可一键选择：
  - 系统语音（离线）：使用 Windows 自带的 System.Speech，音色随系统语音设置；
  - 内置精修（离线）：内置 mili-tts v0.3.1 离线神经语音，可选 9 个音色——苏晴（女声）、林溪（女声）、陆川（男声），以及 6 个自定义音色：新闻播音男声、薇薇安（女声）、瑟琳娜（女声）、干练职场女声、深夜电台女声、童声小男孩；支持中英文，无需联网；首次使用自动从 exe 解压并校验模型与原生引擎到 `%LOCALAPPDATA%\QingyuWeatherDesktop\mili_tts\v0.3.1\`，短句 WAV 缓存在 `%LOCALAPPDATA%\QingyuWeatherDesktop\tts\`。仅 64 位进程可用，失败自动回退系统 TTS；
  - Edge 在线音色（需联网）：可选晓晓（女声）/晓伊（女声）/云希（男声）/云健（男声），英文模式下自动映射到对应英文音色；使用非官方 Edge Read Aloud 接口，失败自动回退系统 TTS，短句 MP3 同样缓存在本机 `tts\` 目录，播报文本会发送到微软服务。
  - 音色配置保存于 `config.json` 的 `ttsEngine`（`system`/`edge`/`mili`）、`ttsVoice`、`ttsMiliVoice`，旧配置缺省为系统语音（离线）；`系统 TTS / 内置精修 / Edge 在线` 与 Android 端三引擎、九音色与四款 Edge 音色保持一致。
- **运行日志**：自动写入 `%APPDATA%\QingyuWeatherDesktop\runtime.log`，记录启动环境、配置、天气刷新、空气质量、系统/IP 定位、城市搜索、更新升级、设置变更、异常堆栈和退出原因；托盘/右键菜单「查看运行日志（runtime.log）」可直接用记事本打开。单文件达到 2 MB 自动另存为 `runtime-YYYYMMDD-HHmmss.log`，不删除历史日志；`crash.log` 与 `last_error.log` 继续保留。
- **扩展面板（v1.12.0）**：独立扩展模块 `DesktopExtension.cs` 随 `build.ps1` 一起编译进 exe，折叠时保持原有紧凑界面不变。点击右上角 `▾/▴`（或菜单「展开/收起扩展面板」）后窗口向下增高 194px，展示散步建议、骑摩托建议、日出日落/日照时长，以及 CPU 负载、内存、磁盘可用量与运行时长；仅在展开时每 5 秒后台采样一次，收起后停止采样并释放计时器；展开状态保存到 `config.json` 的 `extensionExpanded`，重启后恢复
- **骑摩托建议（v1.14.0）**：扩展面板散步建议下方新增骑行行，显示适合骑行 / 今晚已过 / 暂不建议、推荐时段（仅白天 1 小时至 2 小时窗口）与原因标签，右端语言切换后同步显示英文
- **计步同步（v1.15.0）**：组件启动后在本地局域网监听 `8765` 端口（`config.json` 的 `stepPort`，有效范围 1024–65535），接收手机 App 或桥接工具推送的今日步数。底部状态行右侧显示「今日 N 步」，展开面板新增「今日步数 N 步 · 手机/手表 · HH:mm」行；右键/托盘菜单「计步同步」显示当前状态、推送地址（自动优先带默认网关的物理网卡地址，避开 VPN / ZeroTier / 虚拟网卡）并提供「复制推送地址」与接口示例。接口为 `GET /steps`（查询当前状态）与 `POST /steps`：支持 JSON（`{"steps":1234,"date":"2026-12-27","source":"watch"}`）或表单/query（`steps=1234&source=phone`），`steps` 必须在 0–200000，`date` 省略为当天，`source` 可为 `phone` / `watch` / 其他；仅监听局域网、无云端依赖，不需要时退出组件即可关闭端口。若 Windows 防火墙弹窗请允许「专用网络」；手机与电脑需在同一 Wi-Fi。
- **多语言（v1.13.0）**：默认简体中文，首批支持简体中文 / English。右键/托盘菜单「语言 / Language」切换并保存到 `config.json` 的 `language`（缺省或非法值回落 `zh`）；界面、菜单、扩展面板、天气闹钟、通知与 TTS 均随语言切换，英文模式使用紧凑逐日标签（Today / Tmrw / Day 2）与简短 AQI 类别避免截断
- 自动刷新（默认 30 分钟）；断网保留上次缓存并提示；手动刷新失败保留旧数据
- 主题切换时状态行短暂显示「主题已切换：xxx」

## 直接下载与自动升级

- 下载：统一 Release `v1.19.0`（与 Android 同一版本）中的 `qingyu-weather-desktop-win-x64-v1.19.0.exe`，双击即可运行，无需安装。旧版 v1.0.0 需手动替换一次，之后可自动升级。
- 手动检查：右键托盘图标 →「检查更新（当前 vX.Y.Z）」，发现新版本后确认即自动下载、退出、替换当前 exe 并重启（替换由后台 PowerShell 脚本完成，失败会写入 `%APPDATA%\QingyuWeatherDesktop\update_error.log` 并保留旧版）。
- 自动检查：每天首次启动 6 秒后静默检查一次，有新版本时弹出托盘气泡提示，不打断使用；当天不重复检查（`lastUpdateCheck` 记录在 config.json）。
- 更新源为 GitHub Releases API 中的统一 `v*` 标签（同时兼容旧 `desktop-v*`），取带 `win` 的 `.exe` 资产；配置与缓存目录不受升级影响。
- 若 exe 放在无写入权限的目录（如 `C:\Program Files`），自动替换会失败并记录日志，请放到用户目录或手动覆盖。

数据源：默认 Open-Meteo（CC BY 4.0），空气质量为 Open-Meteo Air Quality（US AQI）；可在右键菜单「天气数据源」切换为小米天气（非官方接口，仅供个人学习自用，AQI 为国内 AQI，接口可能随时变化）。系统定位不可用时 IP 定位使用太平洋电脑网 IP 库 / vore.top / ipwho.is；城市搜索与逆地理编码使用 Photon（© OpenStreetMap contributors，ODbL）。均无需 API Key，数据仅供参考。

## 构建

先在 `native\mili_tts` 构建 Windows 原生引擎（需要 Rust 工具链与 `x86_64-pc-windows-msvc` target）：

```powershell
$env:Path = "D:\dev\rust-standalone\toolchain\bin;$env:Path"
$env:CARGO_HOME = "D:\dev\cargo-home"
cd native\mili_tts
cargo build --release --locked --target x86_64-pc-windows-msvc --lib
```

生成 `native\mili_tts\target\x86_64-pc-windows-msvc\release\mili_tts.dll`，`build.ps1` 会把它与 `app\src\main\assets\mili_tts\` 模型、字体、许可文本一起内嵌进单文件 exe。

然后在 Windows PowerShell 中：

```powershell
powershell -ExecutionPolicy Bypass -File desktop\windows\build.ps1
# 可选：输出到其他目录，不覆盖 dist 下已有产物
powershell -ExecutionPolicy Bypass -File desktop\windows\build.ps1 -OutDir D:\tmp\qingyu-win-preview
```

产物：
- `desktop\windows\dist\QingyuWeatherDesktop.exe`（本地直接运行）
- `desktop\windows\dist\qingyu-weather-desktop-win-x64-v<VERSION>.exe`（上传到统一 Release 的资产名）

版本号自动读取仓库根目录 `VERSION`（如 `1.13.0`），由 `build.ps1` 生成 `AssemblyVersion.g.cs` 注入程序集，托盘菜单与升级检查显示的版本一致。

脚本使用系统自带的 .NET Framework 4.x `csc.exe`，直接把仓库 `app\src\main\res\font` 下的 OFL 字体、`app\src\main\assets\licenses` 下许可文本以及 mili-tts 模型与原生引擎内嵌到 exe；Edge 在线语音的 MP3 播放引用 .NET Framework 自带的 WPF `PresentationCore` / `WindowsBase`，无需安装 Visual Studio 或 .NET SDK。

运行：

```powershell
.\desktop\windows\dist\QingyuWeatherDesktop.exe
```

或直接双击。开机自启可在右键菜单中勾选「开机自动启动」（写入当前用户注册表 Run 项，不申请管理员权限）。

## 配置与缓存

```
%APPDATA%\QingyuWeatherDesktop\
├── config.json                 # 城市、主题、字体、字号、位置、透明度、刷新间隔、扩展面板展开状态
├── cache\cache_<hash>.json     # 最近一次天气 JSON 缓存
├── runtime.log                 # 运行日志（启动、刷新、定位、城市搜索、更新、异常、退出）
├── crash.log                   # 未处理/界面线程异常（兼容保留）
├── last_error.log              # 最近一次刷新失败的错误详情
├── update_error.log            # 自动更新替换失败记录（如有）
└── runtime-YYYYMMDD-HHmmss.log # 运行日志达到 2 MB 后的历史归档
```

配置示例：

```json
{
  "cities": [
    { "name": "长沙", "lat": 28.23, "lon": 112.94 },
    { "name": "北京", "lat": 39.9, "lon": 116.4 }
  ],
  "cityIndex": 0,
  "skinIndex": 0,
  "fontIndex": 0,
  "sizeIndex": 1,
  "x": 0,
  "y": 0,
  "hasPosition": false,
  "opacity": 100,
  "refreshMinutes": 30,
  "autoLocate": true,
  "weatherAlarmEnabled": false,
  "weatherAlarmTime": "07:00",
  "weatherAlarmRepeat": "daily",
  "weatherAlarmLastFired": "",
  "ttsEngine": "system",
  "ttsVoice": "zh-CN-XiaoxiaoNeural",
  "ttsMiliVoice": "suqing"
}
```

- `skinIndex`：0–10（顺序见上）
- `fontIndex`：0 系统默认 / 1 思源黑体 / 2 霞鹜文楷
- `sizeIndex`：0 小（90%）/ 1 标准（100%）/ 2 大（115%）/ 3 特大（135%）/ 4 超大（160%）；组件整体等比缩放，窗口按屏幕工作区自动回缩避免超出屏幕
- `opacity`：30–100，组件整体不透明度；旧版 `alwaysOnTop` 字段已废弃，组件始终固定在桌面层
- 拖到合适位置会自动写入 `x` / `y` 并置 `hasPosition=true`
- `autoLocate`：默认 `true`，启动时先系统定位、失败回退 IP 并切换城市；手动选城或添加城市后自动置为 `false`，可在右键菜单「切换城市」中重新开启
- `weatherAlarmEnabled` / `weatherAlarmTime` / `weatherAlarmRepeat`：天气闹钟开关、24 小时制时间（`HH:mm`）与重复规则（`daily` / `weekdays` / `weekend`）；`weatherAlarmLastFired` 记录最近一次已触发时间点（如 `2026-12-26 06:20`），用于避免重复触发
- `ttsEngine`：`system`（系统语音，离线，默认）/ `mili`（内置精修，离线）/ `edge`（Edge 在线，需联网）；`ttsVoice` 为 Edge 音色 ID（如 `zh-CN-XiaoxiaoNeural`）；`ttsMiliVoice` 为内置音色 ID（`suqing` / `linxi` / `luchuan` / `anchor_m` / `vivian` / `serena` / `sharp_f` / `night_f` / `child_m`）

## 目录

```
desktop/windows/
├── QingyuWeatherWidget.cs
├── EdgeTts.cs            # Edge TTS 在线音色协议客户端（Sec-MS-GEC v2、WebSocket、HTTP 代理）
├── VoiceTts.cs           # Windows 语音引擎：内置 mili-tts 解压/校验/合成/播放与 Edge MP3 播放
├── build.ps1
├── README.md
└── dist/QingyuWeatherDesktop.exe   # 构建产物
```

## 许可

- 代码：MIT
- 内置字体：Noto Sans SC、LXGW WenKai，SIL OFL 1.1（许可全文已内嵌到 exe 资源）
- 数据：Open-Meteo，CC BY 4.0；IP 定位：太平洋电脑网 / vore.top / ipwho.is；城市搜索与逆地理编码：Photon / OpenStreetMap，ODbL