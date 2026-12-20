# 晴屿天气（Qingyu Weather）

自用、无广告、国内数据源的 Android 天气应用。参考 Breezy Weather 的 China 数据源思路，从零编写的原创工程（未复制或 fork Breezy 代码）。

- GitHub：<https://github.com/fuermos/qingyu-weather>
- 包名：`com.qingyu.weather`
- 当前版本：`v1.3.2`（versionCode 8）
- 技术栈：Kotlin 2.1.20 + Jetpack Compose（Material 3）+ WorkManager + OkHttp
- 系统要求：Android 8.0（API 26）及以上，targetSdk 35
- 开源协议：[MIT License](LICENSE)

---

## 功能

### 首页模块

| 模块 | 展示内容 |
| --- | --- |
| 动态天气头图 | 城市切换入口、当前温度、天气现象、体感温度、今日高低温、AQI 胶囊、日期/更新时间；渐变随天气现象与昼夜变化 |
| 气象预警 | 按等级配色（蓝/黄/橙/红），展示预警标题、等级与详情，最多显示 3 条 |
| 一键添加组件入口 | 首页醒目入口，进入桌面组件面板 |
| 逐小时预报 | 横向滑动 24 小时：时间、天气图标、温度（首格为“现在”） |
| 近两小时降水 | 短临降水文案 + 有降水时绘制 120 分钟柱状图 |
| 散步建议与日出日落 | 结合逐小时天气、气温、风力、空气质量与日出日落，给出今天/明天最多 2 段推荐散步时间（如 07:00–09:00、17:00–19:00）；同时展示日出、日落时间与今日日照时长 |
| 15 日预报 | 默认展示 7 天，可展开全部；星期/日期、天气图标与文字、温度区间条、降水概率 |
| 空气质量 | AQI 色块与等级、首要污染物、建议文案、6 项污染物网格 |
| 生活指数 | 穿衣、洗车、运动、紫外线、晾晒、感冒 6 项本地计算指数 |
| 当前详情 | 体感温度、湿度、风况（风向/风力/风速）、气压、能见度、紫外线、日出、日落 |

其他页面：城市管理（搜索、热门城市、当前位置定位、城市切换/删除）、设置（应用更新、天气通知、深浅主题、字体大小、刷新间隔、组件说明）。应用字体大小支持「小 / 标准 / 大 / 特大」（90% / 100% / 112% / 125%），在「设置 → 字体大小」即时切换并持久化，与系统字体缩放叠加。

### 桌面小组件（6 种尺寸 + 5 套配色 + 4 款开源字体 + 4 档字号）

| 组件 | 尺寸 | 展示内容 |
| --- | --- | --- |
| 迷你条 | 2×1 | 天气图标、温度、城市、天气文字、换肤 ◐、刷新按钮 |
| 紧凑条 | 4×1 | 图标、温度、城市、天气 + 明天温度、AQI、更新时间、换肤 ◐、字体 Aa、刷新按钮 |
| 当前天气 | 2×2 | 当前天气 + 未来 2 天、高低温、AQI、换肤 ◐、字体 Aa、刷新按钮 |
| 综合天气 | 4×2 | 实况 + 逐小时 + 未来 3 天、AQI、换肤 ◐、字体 Aa、刷新按钮 |
| 多日预报 | 4×3 | 实况 + 逐小时 + 未来 5 天多日预报、换肤 ◐、字体 Aa、刷新按钮 |
| 大号多日 | 4×4 | 实况 + 逐小时 + 短临降水 + 未来 6 天、换肤 ◐、字体 Aa、刷新按钮 |

- **一键添加到桌面**：首页「一键添加桌面小组件」或 设置 → 桌面小组件 → 一键添加，进入组件面板点「一键添加到桌面」即可调起系统固定请求（`requestPinAppWidget`）；若桌面启动器不支持，会显示手动添加指引。
- **5 套配色风格**：深色玻璃、浅色卡片、暖阳橘、深海蓝、极简灰。每个组件独立保存，可在添加/重新配置时选择，也可直接点组件上的 **◐** 按钮循环切换；面板顶部可实时预览。
- **4 款字体可调**：系统默认、思源黑体（Noto Sans SC）、霞鹜文楷（LXGW WenKai Lite）、等宽极客（JetBrains Mono）。除迷你条外，其余组件都有 **Aa** 按钮循环切换字体；迷你条可在配置页里选择。在组件面板与配置页中都能预览字体效果。
- **4 档字号可调（全局）**：小 / 标准 / 大 / 特大（85% / 100% / 110% / 120%），同时缩放所有组件的城市、温度、逐小时、预报和按钮文字；可在「设置 → 字体大小」「桌面小组件」面板（带实时预览）或添加/配置组件时调整，修改后立即刷新桌面组件。字号由 `RemoteViews.setTextViewTextSize` 按控件基准字号缩放，与系统字体缩放叠加；最大档位控制在 120%，避免 4×4 多日行被桌面网格裁切。
- **字体授权（重要）**：三款内置字体均采用 **SIL Open Font License 1.1（OFL-1.1）**，允许免费使用、嵌入、修改与再分发（包括商业用途），不会触发商业字体版权问题。本项目直接内置官方原版字体文件，未做裁剪或改名；授权全文随 APK 打包在 `assets/licenses/`（`OFL-NotoSansSC.txt`、`OFL-LXGWWenKai.txt`、`OFL-JetBrainsMono.txt`），并在「设置 → 桌面小组件」与组件配置页中注明。
- **进入 App 入口**：城市名后带 **›** 提示，点城市名或任意天气内容（温度、天气描述、AQI、逐小时、多日预报等）都会打开 App 并切换到该组件绑定的城市；顶部 ◐ / Aa / ↻ 是独立按钮，不会触发跳转，组件背景不绑定整块点击，避免误触。
- **排版无留白**：2×2 / 4×2 / 4×3 / 4×4 使用可伸缩区域或等权行填满组件高度，不再出现底部大块空白；2×2 当前天气将 AQI 并入高低温行，把空间留给换肤 / 字体 / 刷新按钮。
- **刷新不跳 App**：点 **↻**（或 `↻ 刷新`）只通过显式广播交给 WorkManager 在后台刷新组件绑定城市，按钮先变成「…」/「刷新中」；刷新按钮、换肤按钮、字体按钮全部不启动任何 Activity。只有点城市名或天气内容才会打开应用，避免误触跳转。
- **后台刷新**：`updatePeriodMillis` 30 分钟 + WorkManager（30 分钟 / 1 小时 / 2 小时 / 仅手动），App 刷新、切换城市、开机后同步更新。

### 预警与降雨通知

- 新出现的气象预警会发高优先级通知（同一条预警去重，不重复打扰）。
- 未来两小时即将降雨或降雪时发送提醒（带冷却时间，避免重复通知）。
- 设置页可开关「气象预警与降雨提醒」；Android 13+ 首次添加城市后会请求通知权限，也可在设置里手动授予。
- 后台刷新间隔会影响提醒及时性，建议在系统电池设置中允许自启动 / 无限制后台。

### 一键升级（应用内更新）

- 设置 → 应用更新会自动检查 GitHub Releases（每天首次打开 App 静默检查一次，也可手动点「检查更新」）。
- 发现新版本后点击「一键升级」，应用自动下载 APK 并调起系统安装器；首次需要允许「安装未知应用」。
- Release 包与本地 Debug 包使用同一调试签名（仅用于个人侧载自用）。**注意**：v1.0.0 尚未内置更新器，需要手动安装一次 v1.1.0；之后的新版本即可在应用内一键升级。
- 无法访问 GitHub 时更新检查会静默失败，不影响天气功能；可前往 Releases 页面手动下载。

## 数据源与隐私

| 项目 | 说明 |
| --- | --- |
| 主数据源 | 小米天气接口 `weatherapi.market.xiaomi.com/wtr-v3/`，聚合北京市气象局、彩云天气、中国环境监测总站（CNEMC） |
| 天气内容 | 实况、15 日预报、24 小时逐小时、AQI 与污染物、分钟级降水、气象预警 |
| 城市与定位 | 小米城市搜索、经纬度反查（系统原生 LocationManager，不依赖 Google 服务） |
| 生活指数 / 散步建议 | 根据实况与预报本地计算，不依赖第三方生活指数接口；散步建议时段在本地按逐小时天气、气温、风力、AQI 与日出日落筛选 |
| 更新检查 | `api.github.com` 的仓库 Releases 接口，APK 从 GitHub Release 下载 |
| 隐私 | 无广告 SDK、无统计 SDK、无账号；城市、缓存与设置仅保存在本机 SharedPreferences |

说明：天气接口参数与 Breezy Weather 的 China 数据源保持一致，仅用于个人学习与自用，不内置用户付费 Key，也无需自建服务器。天气数据接口并非官方开放 API，请勿用于商业用途；预警与预报仅供参考，请以中国气象局及当地气象台发布为准。

## 工程结构

```
app/src/main/java/com/qingyu/weather
├── MainActivity.kt              # 单 Activity 入口
├── QingyuApp.kt                 # Application：通知渠道、刷新调度
├── data/
│   ├── Models.kt                # 数据模型 + 天气代码/风级/AQI/UV 工具
│   ├── XiaomiWeatherApi.kt      # 小米天气接口（搜索/经纬度反查/天气）
│   ├── WeatherParser.kt         # weather/all JSON 解析
│   ├── WeatherRepository.kt     # SharedPreferences 存储、缓存、组件映射与样式/字体/字号、设置
│   ├── LifeIndices.kt           # 本地生活指数计算
│   └── WalkingAdvice.kt         # 本地散步建议时段计算（结合日出日落 / 逐小时 / AQI）
├── ui/
│   ├── WeatherApp.kt            # 页面路由 + 通知权限引导
│   ├── WeatherViewModel.kt      # 状态、刷新、通知与更新编排
│   ├── HomeScreen.kt            # 首页
│   ├── CitiesScreen.kt          # 城市管理/首次引导
│   ├── SettingsScreen.kt        # 设置（更新、通知、外观、字体大小、刷新、组件说明）
│   ├── WidgetsScreen.kt         # 桌面组件面板（配色/字体/字号预览 + 一键添加）
│   └── theme/                   # 主题、应用字号档位与天气配色
├── widget/                      # 6 个 Provider、RemoteViews 组装、配色/字体/字号、配置页、一键固定
├── res/font/                    # 3 款 SIL OFL 1.1 开源字体（原版文件，未裁剪）
├── assets/licenses/             # 3 款字体的 OFL 授权全文
├── notify/NotificationHelper.kt # 预警与降雨通知、去重、权限工具
├── update/                      # GitHub Release 检查、APK 下载与安装
└── work/WeatherRefresh.kt       # WorkManager 定时刷新、开机广播
```

## 本地构建

需要 JDK 17、Android SDK Platform 35 与 Build-Tools 35.0.0。创建 `local.properties`（不要提交到 git）：

```properties
sdk.dir=/path/to/android-sdk
```

构建命令：

```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

- Wrapper 默认从腾讯云镜像下载 Gradle 8.14.3；如网络环境不同，可改 `gradle/wrapper/gradle-wrapper.properties`。
- `settings.gradle.kts` 配置了阿里云 Maven 镜像 + google()/mavenCentral()，国内网络可直接解析依赖。
- 构建系统为 Windows 且挂载了慢速网络盘时，可加 `--no-watch-fs` 关闭 Gradle 文件系统监听。
- 发布到 GitHub Release 的 APK 命名示例：`qingyu-weather-v1.3.2.apk`。
- 说明：为保证字体授权链路清晰，三款开源字体直接内置官方原版文件（未做裁剪或改名），因此 APK 体积会比 v1.2.0 大约增加 15 MB。

## 协议与第三方依赖

- 本项目代码采用 **MIT License**，可自由使用、修改与分发，请保留版权与许可声明。
- 本项目**没有复制 Breezy Weather 源码**。Breezy Weather 采用 LGPL-3.0；如果后续直接移植它的代码，需要遵守 LGPL-3.0 并开源相应修改。当前仅参考其公开的数据源接口参数与思路，不构成派生作品。
- 主要依赖协议：AndroidX / Jetpack Compose / WorkManager / OkHttp / Kotlin 均为 Apache License 2.0；系统 Emoji 由设备字体渲染。
- **内置字体协议（均为 SIL OFL 1.1，可免费商用）**：
  - Noto Sans SC Medium（思源黑体，Google / Adobe）— 原版 OTF，未修改；授权见 `assets/licenses/OFL-NotoSansSC.txt`。
  - LXGW WenKai Lite Regular（霞鹜文楷轻便版，LXGW）— 原版 TTF，未修改、未使用保留字体名另作派生；授权见 `assets/licenses/OFL-LXGWWenKai.txt`。
  - JetBrains Mono Medium（JetBrains）— 原版 TTF，未修改；授权见 `assets/licenses/OFL-JetBrainsMono.txt`。
  - OFL 1.1 允许免费使用、嵌入、复制、合并、发布与再分发（含商业用途），不得单独出售字体本身；本项目保留原字体名称与版权声明，并随 APK 分发授权文本。
- 天气数据与预警信息版权归原数据提供方所有，本项目仅作个人学习与自用展示，不提供任何数据授权或商业使用许可。