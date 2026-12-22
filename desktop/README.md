# 晴屿天气 · 桌面组件（Windows / Ubuntu / macOS）

本目录位于 GitHub 仓库的 **`desktop` 分支**，与 Android 主分支（`main`）共用同一份设计语言、数据源与开源字体资源。

> **分支策略：一个 `desktop` 分支即可，不需要 Windows / Ubuntu / macOS 各开一个分支。**
> 三个平台各自放在独立子目录，互不影响；共享的字体、许可文本直接复用仓库 `app/src/main/res/font`，后续统一在 `desktop` 分支维护、按发布打 tag（如 `desktop-v1.0.0`）。Android 端改动继续在 `main`，桌面端改动在 `desktop`，需要同步时再合并。

## 三个平台

| 平台 | 技术方案 | 目录 | 构建方式 | 产物 |
| --- | --- | --- | --- | --- |
| Windows 10/11 | C# WinForms 自绘 + 分层窗口（.NET Framework 4.x，无运行时依赖） | `desktop/windows/` | `powershell -ExecutionPolicy Bypass -File desktop\windows\build.ps1` | 单文件 `QingyuWeatherDesktop.exe`（约 22 MB，内嵌字体） |
| Ubuntu 24.04+（GNOME 45–50） | GNOME Shell 扩展（GJS ESM） | `desktop/ubuntu/` | `bash desktop/ubuntu/install.sh` | 安装到 `~/.local/share/gnome-shell/extensions/qingyu-weather@fuermos` |
| macOS 12+ | 单文件 Swift AppKit 自绘（无 Electron） | `desktop/macos/` | `bash desktop/macos/build.sh`（需 Xcode CLT） | `dist/QingyuWeather.app`（内嵌 OFL 字体） |

各自平台详细说明见对应子目录 README。

## 统一功能

- 当前天气：温度、体感、天气现象、湿度、最高/最低、风向风速、US AQI
- 6 小时逐小时预报（降水概率 ≥20% 提示）+ 未来 3 天预报（**保留小时预测**）
- 右上角按钮：
  - `文`：切换字体（系统默认 / 思源黑体 / 霞鹜文楷）
  - `Aa`：调整字号（小 / 标准 / 大 / 特大）
  - `◐`：切换主题皮肤（11 套）
  - `↻`：手动刷新，不跳转其他界面
- 城市切换（预置 8 个国内城市：长沙、北京、上海、广州、深圳、成都、杭州、武汉；Windows 支持右键添加城市，Ubuntu/macOS 可在配置文件中添加）
- 自动刷新（默认 30 分钟）+ 断网本地缓存 + 错误提示
- 拖动卡片空白处移动位置，自动记忆坐标
- 桌面层显示，不抢焦点；Windows/macOS 支持开机自启开关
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

- 天气 / 空气质量：**Open-Meteo**（`api.open-meteo.com` / `air-quality-api.open-meteo.com`），CC BY 4.0，非商业免费，无需 Key；所有界面均标注数据来源。
- 字体：**Noto Sans SC**（思源黑体）、**LXGW WenKai**（霞鹜文楷），SIL OFL 1.1，开源可免费商用；Windows exe 与 macOS App 均内嵌字体并随附许可文本，Ubuntu 安装脚本复制字体与许可到 `~/.local/share/fonts/qingyu-weather/`。
- 代码：MIT License。
- 不使用墨迹天气等商业 App 的名称、图标、素材或接口。
- 所有预报与 AQI 仅供参考，以当地气象台官方发布为准。

## 验证记录

- 2026-12-22：Windows 组件通过 `csc.exe` 编译并在本机 Win11 桌面实际运行、截屏验证；11 套主题、字体、字号、置顶、刷新、缓存均已人工/脚本冒烟。
- Ubuntu 扩展：`node --check` 语法检查通过；本机无 GNOME 会话，未做 GNOME 运行态验证，安装需要 Ubuntu 24.04+。
- macOS 应用：本机无 macOS/Swift 工具链，未做编译验证；需在 macOS 上执行 `desktop/macos/build.sh` 构建后运行。