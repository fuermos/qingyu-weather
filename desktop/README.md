# 晴屿天气 · 桌面组件（Windows / Ubuntu / macOS）

本目录位于 GitHub 仓库的 **`main` 分支**（v1.10.0 起由 `desktop` 分支合并进来），与 Android 主应用共用同一份设计语言、数据源、开源字体与版本号。

> **发布策略：全平台统一版本、同一个 Release。**
> 三个平台各自放在独立子目录，互不影响；共享字体与许可文本直接复用 `app/src/main/res/font`。全平台版本号唯一来源是仓库根目录 [`VERSION`](../VERSION)：每次发版只改这一处，打一个 `vX.Y.Z` tag，Android APK 与 Windows / Ubuntu / macOS 桌面安装包都上传到同一个 `vX.Y.Z` Release。桌面端更新器与 Android 更新器都扫描这个统一 Release（同时兼容旧的 `desktop-v*` 标签）。

## 三个平台

| 平台 | 技术方案 | 目录 | 构建方式 | 产物 |
| --- | --- | --- | --- | --- |
| Windows 10/11 | C# WinForms 自绘 + 分层窗口（.NET Framework 4.x，无运行时依赖） | `desktop/windows/` | `powershell -ExecutionPolicy Bypass -File desktop\windows\build.ps1` | 单文件 `QingyuWeatherDesktop.exe`（约 37 MB，内嵌字体、`DesktopExtension.cs` 扩展包、mili-tts 离线语音引擎与 9 个音色模型，支持自动升级） |
| Ubuntu 24.04+（GNOME 45–50） | GNOME Shell 扩展（GJS ESM） | `desktop/ubuntu/` | `bash desktop/ubuntu/install.sh` / `package.sh` | 安装到 `~/.local/share/gnome-shell/extensions/qingyu-weather@fuermos`；发布包为 `qingyu-weather-desktop-ubuntu-v<VERSION>.zip`（含 `desktop-extension.js`） |
| macOS 12+ | Swift AppKit 自绘（无 Electron） | `desktop/macos/` | `bash desktop/macos/build.sh`（需 Xcode CLT） | `dist/QingyuWeather.app` + `qingyu-weather-desktop-macos-v<VERSION>.zip`（内嵌 OFL 字体，`DesktopExtension.swift` 合并编译进 App） |

各自平台详细说明见对应子目录 README。

## 直接下载安装包与自助升级（统一 Release `v<VERSION>`）

发布页：<https://github.com/fuermos/qingyu-weather/releases>（取最新版本 `vX.Y.Z`，与 Android APK 在同一个 Release）

| 平台 | 下载资产（`<VERSION>` 以根目录 VERSION 为准，当前与线上最新均为 1.19.0） | 使用方式 | 升级方式 |
| --- | --- | --- | --- |
| Windows 10/11 | `qingyu-weather-desktop-win-x64-v<VERSION>.exe`（单文件，双击即用，无需安装） | 双击运行 | 右键托盘图标 →「检查更新」：自动下载新 exe、后台替换并重启；每天首次启动也会静默检查一次，发现新版本用托盘气泡提示 |
| Ubuntu 24.04+ | `qingyu-weather-desktop-ubuntu-v<VERSION>.zip`（内含扩展、内置字体、安装与升级脚本） | 解压后 `bash install.sh` | 解压包内 `bash upgrade.sh` 一键拉取最新发布并重装 |
| macOS 12+ | `qingyu-weather-desktop-macos-v<VERSION>.zip`（由 GitHub Actions 的 macOS 运行器编译打包） | 解压得到 `QingyuWeather.app`，拖入「应用程序」 | 仓库内 `bash desktop/macos/upgrade.sh` 一键下载替换 |
| Android 8.0+ | `qingyu-weather-v<VERSION>.apk` | 覆盖安装或应用内更新 | 设置 → 应用更新 → 一键升级 |

- 升级不会清除配置与缓存（`config.json` 与天气缓存保留原位置）。
- Windows 单文件 exe 已内嵌字体与许可，不依赖 .NET 安装包；Ubuntu 包为 GNOME 扩展 + 内置字体，可离线安装。
- **注意（一次性）**：旧版 Windows 桌面组件 v1.0.0 只认 `desktop-v*` 标签，无法自动发现统一版本；请手动下载一次 v1.10.0 的 Windows exe 覆盖即可，之后都会跟随统一 `v*` Release 自动升级。
- macOS 包需要 macOS 工具链编译：仓库提供即用型 GitHub Actions 工作流模板 `desktop/ci/desktop-release.yml`。在 GitHub 网页端（或本地）把它复制为 `.github/workflows/release-desktop-assets.yml` 提交后，推送 `v*` tag 或手动触发即可在 macOS 运行器上编译并自动上传到同一个 `vX.Y.Z` Release；也可以按 `desktop/macos/README.md` 在本地 macOS 上执行 `build.sh`。

## 统一功能

- 当前天气：温度、体感、天气现象、湿度、最高/最低、风向风速、US AQI；日期行显示「公历 + 星期（节日当天替换为节日名）· 农历」，仅交节当天追加节气名（离线内嵌 1999–2060 年农历与节气表，不联网、不新增依赖）
- 6 小时逐小时预报（降水概率 ≥20% 提示）+ 未来 3 天预报（**保留小时预测**）
- 右上角按钮：
  - `▾/▴`：展开/收起扩展面板（Windows 右键/托盘菜单也可切换）；展开后显示散步建议、骑摩托建议、日出日落与日照时长，以及 CPU 负载、内存、磁盘可用量和运行时长
  - `文`：切换字体（系统默认 / 思源黑体 / 霞鹜文楷）
  - `Aa`：调整字号（Windows 5 档：小 / 标准 / 大 / 特大 / 超大，90%–160%，整体等比缩放并在状态行提示当前百分比；Ubuntu / macOS 4 档：小 / 标准 / 大 / 特大）
  - `◐`：切换主题皮肤（11 套）
  - `◑`（Ubuntu）：切换透明度（100% → 90% → … → 30%）
  - `↻`：手动刷新，不跳转其他界面
- **多语言（v1.13.0）**：默认简体中文，首批支持简体中文 / English；Windows 右键/托盘菜单「语言 / Language」、Ubuntu 组件右上角 `中/EN`、macOS 状态栏/右键菜单「语言 / Language」切换，配置保存在 `config.json` 的 `language`（缺省或非法值回落 `zh`）。共享英文包 `app/src/main/resources/i18n/en.json`（837 条），界面、菜单、扩展面板、天气闹钟、通知与 TTS 均随语言切换；后续新增语言只需增加语言包与规则。
- **骑摩托建议（v1.14.0）**：扩展面板在散步建议下方新增骑摩托天气/时间建议，给出「适合骑行 / 今晚已过 / 暂不建议」结论、推荐时段与简要原因（如「今天 08:00–10:00 骑摩托」）。比散步更严格：只推荐日出后 1 小时至日落前 1 小时的白天窗口，避开雨雪、雷暴、大雾/霾/沙尘、大风（>35km/h）、降水概率 ≥40%、AQI >150、≤0℃ 或 ≥36℃；中英文界面同步支持。
- **计步同步（Windows，v1.15.0）**：Windows 桌面组件在本地局域网监听 `8765` 端口（`config.json` 的 `stepPort` 可改），提供 `GET/POST /steps`；手机端晴屿天气 App 在「设置 → 桌面计步同步」读取系统计步传感器并推送今日步数，组件底部状态行显示「今日 N 步」，展开面板显示步数、来源（手机/手表）与更新时间；右键/托盘菜单「计步同步」可查看/复制推送地址与接口示例。接口同时接受 JSON 或表单/query 参数，任何支持 HTTP 推送的手表桥接工具都可写入，例如 `POST http://电脑IP:8765/steps` body `{"steps":1234,"date":"2026-12-27","source":"watch"}`。Ubuntu / macOS 暂未实现计步显示。
- **独立扩展包（v1.12.0）**：Windows / Ubuntu / macOS 各自新增独立扩展模块并打进安装包，折叠状态下原有紧凑布局、字体/主题/刷新/天气闹钟等主体功能保持不变。展开时每 5 秒采样一次本机状态，收起后停止采样并清理计时器，不常驻、不联网、不新增权限；展开状态写入 `config.json`（`extensionExpanded`），重启后恢复。
- 城市切换（预置 8 个国内城市：长沙、北京、上海、广州、深圳、成都、杭州、武汉；Windows 点击城市名弹出下拉菜单，可搜索并添加全国任意城市 / 县级市 / 区县，如「宁乡」；Ubuntu/macOS 可在配置文件中添加）
- 天气数据源（Windows）：右键/托盘菜单「天气数据源」可在 **Open-Meteo**（默认，CC BY 4.0）与 **小米天气**（非官方接口，个人学习自用，仅供参考）之间切换，底部显示当前来源并自动隔离不同数据源缓存；Ubuntu / macOS 目前固定使用 Open-Meteo
- **天气闹钟（Windows / Ubuntu / macOS，v1.11.1）**：统一在设定时间前 1 分钟刷新当前城市天气并写入缓存，到点立即用最新缓存播报，不在播报前等待网络（若到点前刷新尚未完成，直接用现有缓存准时播报）。
  - Windows：右键/托盘菜单「天气闹钟」，支持开关、24 小时制时间、重复（每天 / 工作日 / 周末）与试听；到点弹托盘气泡并可切换系统语音（离线）、内置精修（离线，mili 9 音色）或 Edge 在线音色（晓晓 / 晓伊 / 云希 / 云健）播报，失败自动回退系统 TTS，仍失败则提示音约 6 秒兜底。需保持程序运行（可隐藏到托盘）。
  - Ubuntu：组件右上角 `⏰` 打开设置弹窗，支持开关、24 小时制时间、重复与试听；使用 `notify-send` 通知与 `spd-say` 中文播报（缺失时回退 `espeak-ng` / `espeak` / 提示音）。需保持登录并运行 GNOME Shell。
  - macOS：状态栏/右键菜单「天气闹钟」子菜单，支持开关、设置时间、重复与试听；使用系统通知与 `NSSpeechSynthesizer` 中文语音播报。需保持应用运行。
  - 三端退出或关机期间均不会响铃；Android 端为独立实现，同样提前 1 分钟刷新。
- 自动刷新（默认 30 分钟）+ 断网本地缓存 + 错误提示
- Windows 运行日志：`%APPDATA%\QingyuWeatherDesktop\runtime.log` 记录启动环境、配置、刷新、定位、城市搜索、更新、设置、异常与退出原因；托盘菜单可一键查看，单文件 2 MB 自动归档不删除历史
- 拖动卡片空白处移动位置，自动记忆坐标
- 固定在桌面层显示，不抢焦点、不遮挡普通窗口；Windows / macOS 支持开机自启开关
- 透明度可调：Windows / macOS 右键或托盘菜单「窗口透明度」30%–100%；Ubuntu 点 `◑` 循环切换；配置项 `opacity` 同步保存
- 轻量：无广告、无追踪、无登录、无第三方闭源 SDK

## 11 套主题皮肤

| # | 名称 | 风格说明 |
| --- | --- | --- |
| 0 | 深色玻璃 | 深蓝黑半透明玻璃，桌面百搭 |
| 1 | 浅色卡片 | 明亮清爽浅色卡片 |
| 2 | 暖阳橘 | 奶油米色 + 暖橘，适合配霞鹜文楷 |
| 3 | 深海蓝 | 静谧深海蓝渐变 |
| 4 | 极简灰 | 中性灰白，极简 |
| 5 | 赛博霓虹 | 紫黑渐变 + 霓虹网格与斜线，原创赛博风 |
| 6 | 林境冒险 | 深夜森林绿 + 金色光斑与圆环，原创冒险风 |
| 7 | 精灵乐园 | 晴空蓝/奶油黄渐变 + 糖果圆点，原创乐园风（不使用精灵球等 IP 元素） |
| 8 | 史诗符文 | 暗铜棕 + 金色菱形符文，原创史诗奇幻风 |
| 9 | 粉彩少女 | 粉紫渐变 + 柔光气泡，原创少女风 |
| 10 | 国风青瓷 | 宣纸米白/青瓷绿 + 水墨远山与淡日，原创国风 |

> 主题名称与视觉均为原创配色与抽象图案；不使用「塞尔达 / 宝可梦 / 魔兽世界」等商标名称、角色、标志或受版权保护素材，避免商业版权与商标风险。

## 数据源与开源合规

- 天气 / 空气质量：默认 **Open-Meteo**（`api.open-meteo.com` / `air-quality-api.open-meteo.com`），CC BY 4.0，非商业免费，无需 Key；Windows 版可在右键菜单切换 **小米天气**（`weatherapi.market.xiaomi.com` 非官方接口，仅供个人学习自用，请勿商用，接口可能随时变化）；所有界面均标注数据来源。
- 城市搜索 / 逆地理编码：**Photon**（`photon.komoot.io`，数据 © OpenStreetMap contributors，ODbL 许可）；Open-Meteo Geocoding 仅作兜底。
- Windows 定位：优先系统定位（Wi‑Fi/GPS），不可用时回退太平洋电脑网 IP 库 / vore.top / ipwho.is（城市级精度）。
- 字体：**Noto Sans SC**（思源黑体）、**LXGW WenKai**（霞鹜文楷），SIL OFL 1.1，开源可免费商用；Windows exe 与 macOS App 均内嵌字体并随附许可文本，Ubuntu 安装脚本复制字体与许可到 `~/.local/share/fonts/qingyu-weather/`。
- 代码：MIT License。
- 不使用墨迹天气等商业 App 的名称、图标、素材或接口。
- 所有预报与 AQI 仅供参考，以当地气象台官方发布为准。

## 验证记录

- 2027-01-02：v1.19.0 Android 内置 mili-tts 离线语音扩展至 9 个音色（新增 6 个自定义 FiLM 适配器：新闻播音男声、薇薇安、瑟琳娜、干练职场女声、深夜电台女声、童声小男孩，与官方苏晴/林溪/陆川均支持中英文离线合成），并修复预警/雨雪/突变/地震/闹钟通知 ID 与 PendingIntent requestCode 分段撞号（新增 `NotificationIds` 与 6 项回归测试）。Windows 桌面端语音引擎与 Android 对齐：右键/托盘菜单「天气闹钟 → 语音引擎」可切换系统语音（离线）、内置精修（离线，mili 9 音色）与 Edge 在线音色（晓晓/晓伊/云希/云健），失败自动回退系统 TTS；单文件 exe 内嵌原生引擎与 9 个模型。Android 单测共 83 项（20 个测试套件，82 通过、1 项联网 Edge TTS 跳过），`testDebugUnitTest` 与 `assembleRelease` 通过；APK v1.19.0 / versionCode 11900（49,116,929 字节，SHA-256 `81a2185d…`，含 9 个 film 与 3 ABI 原生库，签名与 v1.18.0 一致 `fae9f9d5…`，可覆盖升级）；Windows 单文件 exe v1.19.0（37,277,184 字节，SHA-256 `d2c649e5…`，文件版本 1.19.0.0）；Ubuntu 重打包 `qingyu-weather-desktop-ubuntu-v1.19.0.zip`（15,592,549 字节，SHA-256 `b21447eb…`，12 个文件，`bash -n`、`node --check` 与扩展单测 9 项通过，组件功能沿用系统 TTS）。
- 2027-01-01：v1.18.0 Android 内置 mili-tts v0.3.1 离线精修语音（苏晴/林溪/陆川三音色、共享双语 trunk + FiLM 适配器 + mili-yomi-zh，约 8.5 MB 模型，Rust JNI 三 ABI，失败回退系统 TTS，备份新增 `ttsMiliVoice`，系统/Edge 引擎保留）；Android 单测共 77 项（76 通过、1 项联网 Edge TTS 跳过），`testDebugUnitTest` 与 `assembleRelease` 通过；APK v1.18.0 / versionCode 11800（48,324,054 字节，SHA-256 `a08b9e64…`，签名 SHA-256 与 v1.17.1 一致 `fae9f9d5…`，可覆盖升级）；Windows 单文件 exe 重编（22,546,944 字节，SHA-256 `07ef32e7…`，文件版本 1.18.0.0）；Ubuntu 重打包 `qingyu-weather-desktop-ubuntu-v1.18.0.zip`（15,592,549 字节，SHA-256 `e89a6038…`，12 个文件，`bash -n`、`node --check` 与扩展单测 9 项通过）。本版桌面端功能与 v1.17.1 一致，仅统一版本号并重新打包；Android JNI 与真机合成尚未在设备上实测。
- 2027-01-01：v1.17.1 Android 修复离线缓存跨天日期错位（按数据时区剔除过期日期、重算“今天/明天/后天/周X”、`today` 按日期匹配，Open-Meteo 与小米源均覆盖）、联网响应统一 4 MiB 上限（Open-Meteo、小米、Photon、地震速报与更新检查）、桌面小组件按钮读屏文案随语言切换；新增 8 项单测，Android 单测共 75 项（74 通过、1 项联网 Edge TTS 跳过），`testDebugUnitTest` 与 `assembleRelease` 通过；APK v1.17.1 / versionCode 11701（23,897,940 字节，SHA-256 `8494496f…`，签名 SHA-256 与 v1.17.0 一致 `fae9f9d5…`，可覆盖升级）；Windows 单文件 exe 重编（22,545,920 字节，SHA-256 `a6556f95…`，文件版本 1.17.1.0）；Ubuntu 重打包 `qingyu-weather-desktop-ubuntu-v1.17.1.zip`（15,592,549 字节，SHA-256 `cf43eca1…`，12 个文件，`bash -n`、`node --check` 与扩展单测 9 项通过）。本版桌面端功能与 v1.17.0 一致，仅统一版本号并重新打包。
- 2026-12-30：v1.17.0 Android 城市管理编辑模式新增重命名已保存城市（只改显示名，最多 20 个字符，保留城市 ID/坐标/组件绑定，首页/组件/后续通知与语音同步，重新选择同一城市保留自定义名，并修复刷新返回时旧名称覆盖新名称的竞态）；新增 4 项城市显示名单测，Android 共 67 项（66 通过、1 项联网 Edge TTS 跳过），`testDebugUnitTest` 与 `assembleRelease` 通过；APK v1.17.0 / versionCode 11700（23,897,908 字节，SHA-256 `2f417f3d…`，签名 SHA-256 与 v1.16.0 一致 `fae9f9d5…`，可覆盖升级）；Windows 单文件 exe 重编（22,545,920 字节，SHA-256 `ffcb61b5…`，文件版本 1.17.0.0）；Ubuntu 重打包 `qingyu-weather-desktop-ubuntu-v1.17.0.zip`（15,592,549 字节，SHA-256 `983cbc48…`，12 个文件，`bash -n`、`node --check` 与扩展单测 9 项通过）。本版桌面端功能与 v1.16.0 一致，仅统一版本号与内嵌英文包。
- 2026-12-28：v1.16.0 Android 新增设置与城市本地备份/恢复（SAF 文件选择器、JSON schema 校验、覆盖确认、清缓存与重排闹钟/刷新/组件）并修复城市搜索错误残留；新增 8 项单测，Android 共 63 项（62 通过、1 项联网 Edge TTS 跳过），`assembleRelease` 通过，APK v1.16.0 / versionCode 11600（23,881,324 字节，SHA-256 `5b72f12b…`，签名 SHA-256 与 v1.15.0 一致 `fae9f9d5…`，可覆盖升级）；Windows 单文件 exe 重编（22,545,408 字节，SHA-256 `02f5cba4…`，文件版本 1.16.0.0）；Ubuntu 重打包 `qingyu-weather-desktop-ubuntu-v1.16.0.zip`（15,592,549 字节，SHA-256 `61a9112c…`，12 个文件，`node --check` 与扩展单测 9 项通过）。本版桌面端功能与 v1.15.0 一致，仅统一版本号与内嵌英文包。
- 2026-12-27：v1.15.0 新增手机计步读取与 Windows 桌面组件计步同步（Android 设置页「桌面计步同步」、系统计步传感器、后台刷新顺带推送；Windows 监听 `8765` 的 `GET/POST /steps`、底部「今日 N 步」、扩展面板步数行与托盘菜单；优先物理网卡地址并避开 VPN/虚拟网卡）。Android 单测共 55 项（54 通过、1 项联网 Edge TTS 跳过），`assembleRelease` 通过，APK v1.15.0 / versionCode 11500（23,864,168 字节，SHA-256 `d4ffb58c…`，签名 SHA-256 与 v1.14.2 一致 `fae9f9d5…`）；Windows 单文件 exe（22,542,848 字节，SHA-256 `96a88df3…`），本机实测 JSON/表单推送、即时查询、非法步数 400 拒绝与持久化，截图核对折叠/展开面板显示「今日 3456 步」「今日步数 3456 步 · 手机 · 09:22」正常；Ubuntu 打包 `qingyu-weather-desktop-ubuntu-v1.15.0.zip`（15,592,549 字节，SHA-256 `40ca332b…`）。
- 2026-12-27：v1.14.2 修复多城市同一天同类预警通知去重键/通知 ID 冲突：`AlertNotificationKey` 统一生成 `cityId|标题|等级|发布时间` 去重键与通知 ID（1000–2023 区间）；新增 3 项单元测试，Android `testDebugUnitTest` 共 53 项（52 通过、LiveEdgeTtsTest 1 项联网跳过），`assembleRelease` 通过，APK v1.14.2 / versionCode 11402（23,863,256 字节，SHA-256 `679c1524…`），签名 SHA-256 与 v1.14.1 一致（`fae9f9d5…`）。Windows 重新编译单文件 exe（22,528,000 字节，SHA-256 `30bf38e4…`）；Ubuntu 打包 `qingyu-weather-desktop-ubuntu-v1.14.2.zip`（15,592,549 字节，12 个文件）。

- 2026-12-26：v1.14.1 修复中文模式桌面小组件逐日预报中英混合。Android `I18n.formatWeekday()` 在非英文模式直接返回中文标签，新增 2 项中英文回归测试；`testDebugUnitTest` 共 50 项（49 通过、LiveEdgeTtsTest 1 项联网跳过），`assembleRelease` 通过，APK v1.14.1 / versionCode 11401（23,863,252 字节，SHA-256 `d4fb253b…`），签名 SHA-256 与 v1.14.0 一致（`fae9f9d5…`），可覆盖升级。Windows `Loc.CompactDay()` 增加 `IsEnglish` 判断，重新编译单文件 exe（22,528,000 字节，SHA-256 `5ba3d1de…`），并通过反射验证中文模式返回「今天 / 明天 / 后天」、英文模式返回 `Today`。Ubuntu `node --check`、脚本语法检查与扩展单测 9 项全部通过，`package.sh` 生成 `qingyu-weather-desktop-ubuntu-v1.14.1.zip`（15,592,549 字节，12 个文件）。
- 2026-12-26：v1.14.0 新增「骑摩托天气/时间建议」：Android 首页独立卡片（最多 2 段推荐）；Windows / Ubuntu / macOS 扩展面板新增骑行建议行，中英文文案与动态句式同步补齐。Windows 本机重新构建 Windows exe（22,528,000 字节，SHA-256 `b5b5db4f2137b3cac41cf984448867443a0f9bae2a8f5454e2bfc21987a6cde9`），实测展开扩展面板显示「扩展面板 · 散步、骑行与机器 / 适合散步 / 适合骑行 今天 11:00–13:00 骑摩托 / 日落 / CPU·内存·磁盘·运行时长」，收起后恢复紧凑布局；Android `testDebugUnitTest` 共 48 项（47 通过、LiveEdgeTtsTest 1 项联网跳过），`assembleRelease` 通过，APK v1.14.0 / versionCode 11400（23,863,256 字节），签名 SHA-256 与线上 v1.13.0 一致（`fae9f9d5…`）；Ubuntu `node --check` 通过、扩展单测 9 项通过，`package.sh` 生成 `qingyu-weather-desktop-ubuntu-v1.14.0.zip`（15,592,549 字节）并核对 zip 内 12 个文件与脚本权限；本机无 GNOME 运行态未做界面实测。macOS 源码已同步接入，本机无 Swift 工具链未编译，需 macOS 或 GitHub Actions 验证。
- 2026-12-25：v1.13.0 多语言（默认中文 / 可选 English）。Windows 本机实测中文默认界面与展开面板、右键菜单含「语言 / Language」；切换英文后验证当前天气、体感/高低温/风、逐小时、逐日（Today / Tmrw / Day 2 紧凑标签）、AQI、日期/农历/节日、扩展面板（Walk OK、Sunrise/Sunset/Daylight、CPU/RAM、Disk free · Uptime）全部英文且无截断，随后恢复原中文配置并验证 v1.13.0 正常启动刷新（日志确认配置加载与 Open-Meteo 刷新成功）。Android 单测 `testDebugUnitTest` 44 项通过（其中 1 项默认跳过的联网 Edge TTS 测试）、0 失败，`assembleRelease` 通过，APK v1.13.0 / versionCode 11300（23,846,088 字节）。Ubuntu `node --check` 通过、扩展单测 6 项通过，`package.sh` 生成 `qingyu-weather-desktop-ubuntu-v1.13.0.zip`（15,591,082 字节），核对内含 `localization.js` 与 `i18n-en.json`；本机无 GNOME 运行态未做界面实测。macOS 已接入 `Localization.swift` 与配置/菜单/弹窗翻译并在 `build.sh` 合并编译，本机无 Swift 工具链未编译，需 macOS 或 GitHub Actions 验证。

- 2026-12-25：v1.12.0 三端桌面新增独立扩展包（`DesktopExtension.cs` / `desktop-extension.js` / `DesktopExtension.swift`）：紧凑组件不变，右上角新增展开按钮，展开后显示散步建议、日出日落/日照和 CPU 负载/内存/磁盘/运行时长，仅在展开时每 5 秒采样。Windows 本机实测：折叠 `440×312` 与原界面一致；点击展开按钮变 `440×460`，面板显示「适合散步 今天 12:00–14:00 散步 / 日出 07:19 · 日落 17:40 · 日照 10小时21分 / CPU 24% · 内存 18.6/27.9 GB (67%) / 磁盘可用 96.7 GB / 223 GB · 已运行 1小时57分」；5 秒后再次采样 CPU 数值变化；收起后 `extensionExpanded=false` 并恢复 `440×312`；以展开状态重启后配置恢复、窗口 `440×460` 且采样继续。Android `testDebugUnitTest` 40 项（39 通过、LiveEdgeTtsTest 1 项跳过），`assembleRelease` 通过，APK `1.12.0` / versionCode `11200`，签名 SHA-256 仍为 `fae9f9d5606213a41e38029191c82e15d86ca59466ff6fb1636f44bbb16de7ff`。Ubuntu `node --check` 与扩展包单测 6 项通过，`package.sh` 生成 `qingyu-weather-desktop-ubuntu-v1.12.0.zip` 并核对内含 `desktop-extension.js`；Ubuntu 脚本 `bash -n` 通过，本机无 GNOME 会话未做运行态验证。macOS 本机无 Swift 工具链，`build.sh` 已改为合并编译 `DesktopExtension.swift`，`bash -n` 通过，仍需 macOS 或 GitHub Actions 编译验证。
- 2026-12-25：v1.11.1 天气闹钟升级为「提前 1 分钟刷新、到点准时播报」并补齐 Ubuntu / macOS。Windows 实测临时设置 08:02：08:01:31 记录「提前 1 分钟刷新天气数据」与「闹钟前刷新结束」，08:02:01 触发并立即开始播报（延迟 1 秒，随后把检查间隔收紧为 1 秒），08:02:10 语音播报完成，随后恢复原配置。Android 新增提前 1 分钟 `ACTION_ALARM_PRE` 仅刷新缓存、正式闹钟只读缓存立即播报，新增单测覆盖预刷新时间 06:19、提前 2 分钟容忍、过早/过期广播拒绝；`testDebugUnitTest` 共 35 项（34 通过、LiveEdgeTtsTest 1 项跳过），`assembleRelease` 通过，APK 签名仍与旧版一致（`fae9f9d5…`）。Ubuntu 扩展通过 `node --check`、闹钟纯函数测试（同日/次日/工作日跳过/lastFired 去重/播报文本）并重新打包；macOS 源码已加入闹钟菜单、提前刷新与系统语音播报，需在 macOS 上由 `build.sh` 或 GitHub Actions 编译验证。
- 2026-12-25：v1.11.0 Windows 桌面新增天气闹钟（菜单开关/24 小时制时间/每天·工作日·周末/试听；到点刷新当前城市最多等 12 秒，托盘气泡 + 系统中文 TTS 播报，TTS 不可用时提示音 6 秒兜底；配置与触发写入 config.json/runtime.log）。本机实测临时设置 07:50，日志记录「下一次天气闹钟：2026-12-25 07:50」「天气闹钟触发：2026-12-25 07:50，实际=07:50:00，延迟=0 秒」「播报文本：早上好，宁乡今天阴，气温3到10度，当前5度…」「天气闹钟语音播报完成」，随后已恢复原配置（闹钟关闭）。Android 修复天气闹钟提前响：`WeatherAlarmScheduler` 改用 `setExactAndAllowWhileIdle` 并记录 `alarm_scheduled_at`，接收器对提前触发（10 秒容差、最多提前 6 小时）静默重排，新增单测覆盖 06:20 被 06:12 提前触发、旧预约残留、时钟回调、正常/迟到与跨午夜提前；`testDebugUnitTest` 34 项中 33 项通过、LiveEdgeTtsTest 1 项跳过；Windows 与 Android `assembleRelease` 构建通过，APK 签名 SHA-256 与旧版一致（`fae9f9d5…`）可覆盖安装，Ubuntu 同版本号重新出包。
- 2026-12-24：v1.10.17 Windows 桌面组件新增「天气数据源」切换（Open-Meteo / 小米天气非官方接口）：菜单勾选、小米 geo 反查 locationKey、weather/all 解析（实况、6 小时逐小时、3 天、AQI、小米码转 WMO）、底部来源与许可弹窗更新、缓存按 source 隔离、旧配置迁移。本机实测小米接口 `weathercn:101250109` 解析得到当前温度/体感/湿度/风/AQI 与 6 小时、3 天预报；Windows 构建通过；Ubuntu 与 Android 同版本号重新出包。
- 2026-12-24：v1.10.16 Android 桌面小组件「超大」字号提升到 200%：4×4 温度 200% / 4×3 温度 190% / 4×2 温度 185% / 2×2 温度 180% / 4×1 温度 180% / 2×1 温度 155%，超大档按尺寸自动收起逐小时、AQI、区间、降雨提示及部分预报天数，返回小字号自动恢复；面向老人/大字号需求。Windows/Ubuntu 同版本号重新出包（桌面端代码与 v1.10.15 一致）。
- 2026-12-24：v1.10.15 Android 桌面小组件字体/字号修复：面板选中的预览配色与预览字体保存为新组件默认值并作为未配置组件的回落值；配置页完成后立即刷新并延迟 700ms 补刷；设置页更名为「桌面小组件字号」；4×1 紧凑条特大/超大字号自动收起 AQI/时间，温度最高 145%；补充一键添加落点由启动器决定的说明。Windows/Ubuntu 同版本号重新出包。
- 2026-12-24：v1.10.14 Android 定位与更新修复：定位坐标反查新增 Photon 反向地理编码（按县/县级市/区优先，如宁乡市、浏阳市、正定县），系统 Geocoder 回退时优先 `subAdminArea`，小米源按 Photon 区县名回查城市库；应用内检查更新改拉 releases 列表按语义化版本选最高正式版并绕过缓存，进入设置页与点击升级时都会重新检查最新版本。新增 PhotonReverseTest、UpdateCheckerTest 单测通过；Windows/Ubuntu 同版本号重新出包。
- 2026-12-24：v1.10.13 Android 桌面小组件字号扩展到 5 档（85% / 100% / 115% / 135% / 160%）：主要文字明显放大，2×1 / 4×1 超小尺寸自动封顶约 120%，4×2 特大/超大档隐藏日期行，4×4 隐藏最次要降雨提示，其余次要文字限制在约 115%–120%；设置页 5 档选择器自动改为 3+2 两行（大字号/窄屏 2 列），组件预览按各尺寸安全比例近似展示。Windows/Ubuntu 同版本号重新出包（Windows 组件代码与 v1.10.12 一致）。
- 2026-12-24：v1.10.12 Windows 桌面组件字号档位扩展为 5 档（90% / 100% / 115% / 135% / 160%），旧配置 `sizeIndex` 0–3 保持兼容，新增 `sizeIndex=4` 超大档；菜单项显示百分比，切换后状态行提示「字号：档位 百分比」。已在本机逐档点击 `Aa` 实测窗口尺寸（396×281 → 440×312 → 506×359 → 594×421 → 704×499），并验证最大档渲染与日志。
- 2026-12-24：v1.10.11 Windows 桌面组件新增 `runtime.log`：记录启动版本与环境、配置加载、缓存、天气刷新成功/失败与耗时、空气质量失败、系统/IP 定位、城市搜索与切换、更新检查/升级、设置变更、异常堆栈与退出原因；单文件 2 MB 自动归档为 `runtime-YYYYMMDD-HHmmss.log`，托盘/右键菜单新增「查看运行日志（runtime.log）」。本机实测 v1.10.11 正常写入启动、配置、缓存、定位与刷新日志，重复启动会记录「已有实例正在运行」；Windows 编译、Android `assembleRelease + testDebugUnitTest`（20 项通过，LiveEdgeTtsTest 1 项跳过）、Ubuntu `node --check` 与 `package.sh` 打包均通过。
- 2026-12-23：v1.10.10 修复节气日期准确度：节气仅在交节当天显示，次日不再沿用上一个节气。已核对 2026-12-21 不显示节气、12-22 显示「冬至」、12-23 不显示「冬至」，2027-01-03 不显示节气、01-05 显示「小寒」、01-06 不显示；Android 单测、Windows 编译与 Ubuntu `node --check` 通过。
- 2026-12-23：v1.10.9 Android 桌面小组件 4 种较大尺寸新增日期行（农历/节气/节日），2×1 与 4×1 高度限制不显示；全平台首页与桌面组件新增节日展示（公历+农历主要节日，同日多节并列，闰月不计入）。已核对 2026-10-01 国庆节、2025-01-28 除夕、2025-01-29 春节、2025-02-12 元宵节、2025-10-06 中秋节、2020-10-01 国庆节、中秋节、2026-06-19 端午节与 2025-07-31 闰六月初七；Android 单测、Windows 编译与 Ubuntu `node --check` 通过。
- 2026-12-23：v1.10.8 Android 首页日期行新增当前节气；Windows / Ubuntu / macOS 桌面组件日期行同步显示「公历 + 星期 · 农历 · 当前节气」，三端内嵌由 `lunar-java 1.7.9` 离线生成的 1999–2060 年农历与节气表。已用 2026-12-21（大雪）、2026-12-22/23（冬至）、2025-01-29（春节/大寒）、2024-02-10（春节/立春）、2027-01-03（跨年冬至）核对输出；Android 单测、Windows 编译与 Ubuntu `node --check` 通过。
- 2026-12-23：v1.10.7 Android 端修复大字号下字体/组件透明度选择器挤压（系统字体 + App 特大字号或窄屏自动改为 2×2），Open-Meteo 逐小时预报新增降水量 mm 显示（≥0.1mm 才显示，小米源/旧缓存隐藏）；Windows / Ubuntu 同步重建安装包，桌面端功能与配置未变。
- 2026-12-23：v1.10.6 桌面组件取消置顶，统一固定在桌面层不遮挡普通窗口（迁移旧 `alwaysOnTop=true` 配置）；Windows / Ubuntu / macOS 与 Android 桌面小组件新增透明度调整；Android 组件以预生成渐变 drawable 调整背景 alpha，文字与按钮保持不透明。Windows 重新编译通过，Android `assembleRelease + testDebugUnitTest`、Ubuntu `package.sh` 重新打包。
- 2026-12-22：v1.10.5 修复 Windows 桌面组件添加城市总是提示找不到城市的问题——JSON 改用 `DeserializeObject` 解析（原 `Deserialize<Dictionary<…>>` 会把数组解析成 `ArrayList`，导致 Photon / Open-Meteo 搜索结果全部被丢弃）；宁乡、宁乡市等全国城市与区县均可正常添加。
- 2026-12-22：v1.10.4 修复 Windows 桌面组件城市下拉菜单点击「添加城市…」「自动定位」时报 `ObjectDisposedException: ContextMenuStrip` 的问题——菜单延迟释放，添加城市输入框改为菜单关闭后再打开。
- 2026-12-22：v1.10.3 修复 Windows 桌面组件托盘图标右键没有菜单的问题（先构建菜单再创建托盘图标），右键任务栏托盘图标即可选择「退出」等菜单项；同时修复点击「自动定位」可能卡住/崩溃的问题（移除阻塞的权限确认调用，系统位置请求设 12 秒硬超时，失败回退 IP，并记录 crash.log）。
- 2026-12-22：v1.10.2 Windows 桌面组件点击城市名改为下拉菜单（城市勾选列表 + 自动定位 + 添加城市），不再循环切换；定位改为系统定位（Wi‑Fi/GPS）优先、国内 IP 库兜底；添加城市改用 Photon（OpenStreetMap）搜索，支持宁乡等县级市与区县，手动选城后不再被自动定位覆盖。
- 2026-12-22：v1.10.1 Windows 桌面组件新增 IP 自动定位（启动默认定位 + 右键菜单手动定位 + 开关），中文城市名直接来自 `ipwho.is`。
- 2026-12-22：v1.10.0 起桌面端并入 `main`，三个平台与 Android 共用根目录 `VERSION` 与同一个 `v*` Release；Windows 组件更新器同时识别 `v*` 与旧 `desktop-v*`，Ubuntu/macOS `upgrade.sh` 同步放宽匹配；构建脚本统一从 `VERSION` 注入版本号。
- 2026-12-22：Windows 组件新增「检查更新」自动升级，重新编译并在 Win11 实跑验证；Ubuntu 发布 zip 已打包（内含字体 + install/upgrade 脚本），脚本均通过 `bash -n` 语法检查；macOS 新增 zip 打包与 `upgrade.sh`，由 GitHub Actions 构建。
- Ubuntu 扩展：`node --check` 与扩展包纯函数单测通过，`package.sh` 打包并核对文件完整；本机无 GNOME 会话，未做 GNOME 运行态验证，安装需要 Ubuntu 24.04+。
- macOS 应用：本机无 macOS/Swift 工具链，未做编译验证；`DesktopExtension.swift` 已纳入 `build.sh` 合并编译，需在 macOS 或 GitHub Actions 上执行构建后运行。