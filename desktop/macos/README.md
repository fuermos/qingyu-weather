# macOS 桌面组件

适用：**macOS 12 Monterey 及以上**（Apple Silicon / Intel 均可）。单文件 AppKit 应用，无第三方依赖，无 Electron。

## 功能

- 当前天气：温度、体感、天气现象、湿度、最高/最低、风向风速、空气质量 US AQI；日期行显示「公历 + 星期（节日当天替换为节日名）· 农历」，仅交节当天追加节气名（离线内嵌 1999–2060 年农历与节气表，不联网、不新增依赖）
- **6 小时逐小时预报**（含降水概率 ≥20% 提示）+ 未来 3 天
- 左上角城市切换（预置 8 个国内城市，可编辑配置添加城市）
- 右上角按钮：`文` 切换字体、`Aa` 调整字号（4 档）、`◐` 切换主题（11 套）、`↻` 手动刷新、`▾/▴` 展开/收起扩展面板
- 11 套主题：深色玻璃、浅色卡片、暖阳橘、深海蓝、极简灰、赛博霓虹、林境冒险、精灵乐园、史诗符文、粉彩少女、国风青瓷
- 3 种字体：系统默认（苹方）、思源黑体（Noto Sans SC）、霞鹜文楷（LXGW WenKai）；后两者为 SIL OFL 开源字体，已随 App 内嵌
- 拖动卡片空白处移动；右键或菜单栏「晴屿」图标打开菜单：切换城市/主题/字体/字号、刷新间隔、**展开/收起扩展面板**、**天气闹钟（开关/设置时间/重复/试听）**、窗口透明度（30%–100%）、开机自动启动、开源许可、退出
- **骑摩托建议（v1.14.0）**：扩展面板散步建议下方新增骑行行，显示适合骑行 / 今晚已过 / 暂不建议、推荐时段与原因标签，支持中英文切换；仅推荐白天光线充足、无雨雾、风力较小且气温适宜的窗口
- **多语言（v1.13.0）**：默认简体中文，首批支持简体中文 / English；状态栏/右键菜单「语言 / Language」子菜单切换并保存到 `config.json` 的 `language`（缺省或非法值回落 `zh`）。`Localization.swift` 由 `build.sh` 合并编译进 App，`i18n-en.json` 复制进 `Contents/Resources/`；界面、菜单、弹窗、状态栏标题、天气闹钟通知与语音、日期行随语言切换
- **扩展面板（v1.12.0）**：独立模块 `DesktopExtension.swift` 由 `build.sh` 与主体源码合并编译并打进 App，折叠时原有紧凑界面不变。展开后窗口向下增高 194px，显示散步建议、骑摩托建议、日出日落/日照时长，以及 CPU 负载、内存、磁盘可用量与运行时长；仅在展开时每 5 秒用 `getloadavg` / `host_statistics64` / `FileManager` 采样一次，收起后停止计时器并释放状态；展开状态保存到 `config.json` 的 `extensionExpanded`，重启后恢复
- **天气闹钟（v1.11.1）**：菜单栏/右键「天气闹钟」可开启/关闭、设置 24 小时制时间（如 `06:20`）、选择重复（每天 / 工作日 / 周末）并试听天气播报。**提前 1 分钟刷新当前城市数据**，到点立即用最新缓存播报，不在播报前等待网络；通过系统通知与 `NSSpeechSynthesizer` 中文语音播报（无可用中文声音时使用系统默认声音，失败时提示音兜底）。需保持应用运行，退出或关机期间不会响铃
- 自动刷新（默认 30 分钟）；断网保留上次缓存；写入失败或接口失败有明确状态提示
- 固定在桌面层显示（不占 Dock、不随切换空间消失、不遮挡普通窗口）；透明度通过菜单调整并保存到配置 `opacity`

数据源：Open-Meteo（CC BY 4.0）。数据与预报仅供参考，请以当地气象台发布为准。

## 构建

需要 macOS + Xcode Command Line Tools：

```bash
xcode-select --install   # 如果还没装
bash desktop/macos/build.sh
open desktop/macos/dist/QingyuWeather.app
```

构建脚本会：

1. 用 `swiftc` 编译主体 `QingyuWeatherWidget.swift`、独立扩展包 `DesktopExtension.swift` 与多语言模块 `Localization.swift`（脚本会把三者合并为一个翻译单元后以 `-O` 编译，确保顶层 App 启动代码可用），并复制 `i18n-en.json` 到 `Contents/Resources/`
2. 生成 `QingyuWeather.app`（`LSUIElement=true`，不出现在 Dock，仅菜单栏图标）
3. 从仓库 `app/src/main/res/font/` 复制 OFL 字体到 `Contents/Resources/Fonts/`，并附带许可文本；同时复制 `app/src/main/resources/i18n/en.json` 为 `Contents/Resources/i18n-en.json`
4. 尝试 ad-hoc 签名

安装到「应用程序」：

```bash
cp -R desktop/macos/dist/QingyuWeather.app /Applications/
```

> 首次打开若被 Gatekeeper 拦截（未做开发者公证）：右键 App → 打开；或执行
> `xattr -dr com.apple.quarantine /Applications/QingyuWeather.app`。

## 下载与升级

- 下载：统一 Release `v1.17.0`（与 Android 同一 Release）中的 `qingyu-weather-desktop-macos-v1.17.0.zip`，解压后把 `QingyuWeather.app` 拖入「应用程序」（如 Release 尚未包含 macOS 资产，请按下一行方式自行构建）。注：计步同步与桌面步数展示目前在 Windows 桌面端提供，macOS 暂未接入。
- 若 Release 中尚无 macOS zip：可把 `desktop/ci/desktop-release.yml` 复制到 `.github/workflows/release-desktop-assets.yml` 让 GitHub Actions 自动编译并上传到同一个 `vX.Y.Z` Release（见 `desktop/ci/README.md`），或在本地 macOS 执行 `bash desktop/macos/build.sh` 读取根目录 `VERSION` 生成 `dist/qingyu-weather-desktop-macos-v<VERSION>.zip` 后手动上传。
- 升级：在仓库中执行 `bash desktop/macos/upgrade.sh`，自动拉取最新统一 `v*` Release（兼容旧 `desktop-v*`）中的 macOS 包、退出旧进程并替换到 `~/Applications/QingyuWeather.app` 后重新打开。

## 配置文件

首次运行生成：

```
~/Library/Application Support/QingyuWeatherDesktop/config.json
```

```json
{
  "cityIndex": 0,
  "skin": 0,
  "font": 0,
  "size": 1,
  "opacity": 100,
  "refreshMinutes": 30,
  "extensionExpanded": false,
  "cities": [
    { "name": "长沙", "lat": 28.23, "lon": 112.94 }
  ]
}
```

- `cities` 可增减城市（名称、纬度、经度）；`skin` 0–10；`font` 0–2；`size` 0–3
- `x` / `y` 为拖动后保存的窗口坐标（Cocoa 屏幕坐标，左下角原点）；删除后恢复默认右上角位置
- 修改配置后退出并重新打开 App 生效

## 目录

```
desktop/macos/
├── QingyuWeatherWidget.swift
├── build.sh
├── README.md
└── dist/QingyuWeather.app      # 在 macOS 上构建后生成
```

## 许可

- 代码：MIT
- 内置字体：Noto Sans SC、LXGW WenKai，SIL OFL 1.1
- 数据：Open-Meteo，CC BY 4.0