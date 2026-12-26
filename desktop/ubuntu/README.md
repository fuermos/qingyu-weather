# Ubuntu / GNOME Shell 桌面组件

适用：**Ubuntu 24.04 及更新版本**（GNOME Shell 45–50，X11 / Wayland 均可）。Ubuntu 22.04（GNOME 42）不支持 ES Module 扩展，请升级系统或使用 Windows/macOS 版本。

## 功能

- 当前天气：温度、体感、天气现象、湿度、最高/最低、风向风速、空气质量 US AQI；日期行显示「公历 + 星期（节日当天替换为节日名）· 农历」，仅交节当天追加节气名（离线内嵌 1999–2060 年农历与节气表，不联网、不新增依赖）
- **6 小时逐小时预报**（含降水概率 ≥20% 提示）
- 未来 3 天天气
- 城市切换（预置 8 个国内城市，可在配置文件添加/修改）
- 右上角按钮：`文` 切换字体、`Aa` 调整字号（4 档）、`◐` 切换主题（11 套）、`◑` 调整透明度（100% → 90% → … → 30%）、`⏰` 天气闹钟设置、`▾/▴` 展开/收起扩展面板、`中/EN` 切换语言、`↻` 手动刷新
- **骑摩托建议（v1.14.0）**：扩展面板散步建议下方新增骑行行，显示适合骑行 / 今晚已过 / 暂不建议、推荐时段与原因标签；仅推荐日出后 1 小时至日落前 1 小时内的干燥、低风、能见度良好时段，支持中英文切换
- **多语言（v1.13.0）**：默认简体中文，首批支持简体中文 / English；右上角 `中/EN` 切换并保存到 `config.json` 的 `language`（缺省或非法值回落 `zh`）。扩展运行目录加载 `localization.js` 与 `i18n-en.json`，界面、按钮/无障碍名称、菜单与弹窗、天气闹钟播报（`notify-send` 标题、`spd-say`/`espeak` 语言）随语言切换
- **扩展面板（v1.12.0）**：独立模块 `desktop-extension.js` 随扩展与发布 zip 一起安装，折叠时保持原紧凑界面不变。展开后显示散步建议、骑摩托建议、日出日落/日照时长，以及 CPU 负载、内存、磁盘可用量与运行时长；仅在展开时每 5 秒读取 `/proc` 与本机文件系统状态一次，收起后停止计时器与采样并释放状态；展开状态保存到 `config.json` 的 `extensionExpanded`，重启 GNOME Shell 后恢复
- **天气闹钟（v1.11.1）**：点击右上角 `⏰` 打开设置弹窗，可开启/关闭、设置 24 小时制时间（如 `06:20`）、选择重复（每天 / 工作日 / 周末）并试听天气播报。**提前 1 分钟刷新当前城市数据**，到点立即用最新缓存播报，不在播报前等待网络；通过 `notify-send` 发送通知，优先用 `spd-say` 中文语音播报（缺失时依次回退 `espeak-ng` / `espeak` / 系统提示音）。需保持登录并运行 GNOME Shell，注销或关机期间不会响铃
- 桌面层显示：挂在 GNOME 背景层，不遮挡普通窗口；整体透明度可循环切换并保存到配置 `opacity`
- 11 套主题：深色玻璃、浅色卡片、暖阳橘、深海蓝、极简灰、赛博霓虹、林境冒险、精灵乐园、史诗符文、粉彩少女、国风青瓷
- 3 种字体：系统默认、思源黑体（Noto Sans SC）、霞鹜文楷（LXGW WenKai），均为 SIL OFL 开源字体
- 拖动卡片空白处移动位置，位置和设置自动保存
- 每 30 分钟自动刷新（可在配置改 30/60/120 分钟）；断网自动使用上次缓存
- 轻量：纯 GNOME Shell 扩展，无后台服务、无广告、无追踪

数据源：Open-Meteo（CC BY 4.0），空气质量和天气数据均来自 Open-Meteo 开放接口（Ubuntu 版固定使用 Open-Meteo；Windows 版可在右键菜单切换小米天气）。

## 下载安装包（无需克隆仓库）

下载统一 Release `v1.13.0`（与 Android 同一 Release）中的 `qingyu-weather-desktop-ubuntu-v1.13.0.zip`，解压后执行：

```bash
bash install.sh
```

包内已包含扩展（含 `localization.js`、`i18n-en.json`）、思源黑体 / 霞鹜文楷字体与许可、`install.sh`、`upgrade.sh`。安装位置与配置同下文，配置不会因升级丢失。

### 一键升级

解压新包后执行 `bash upgrade.sh`（或在仓库中执行 `bash desktop/ubuntu/upgrade.sh`）：脚本从 GitHub Releases 查找最新的统一 `v*` 版本（兼容旧 `desktop-v*`）中带 `ubuntu` 的 zip 包，下载校验后自动重装扩展；若 GNOME 未加载新版本，注销并重新登录即可。

打包脚本 `desktop/ubuntu/package.sh` 默认读取仓库根目录 `VERSION` 作为版本号（也可用参数覆盖），产物为 `desktop/ubuntu/dist/qingyu-weather-desktop-ubuntu-v<VERSION>.zip`。

## 从仓库安装

```bash
# 在仓库根目录执行
bash desktop/ubuntu/install.sh
```

脚本会：

1. 复制扩展到 `~/.local/share/gnome-shell/extensions/qingyu-weather@fuermos/`（含 `extension.js`、`desktop-extension.js`、`stylesheet.css`、`metadata.json`）
2. 将仓库内开源字体复制到 `~/.local/share/fonts/qingyu-weather/` 并刷新字体缓存
3. 尝试启用扩展

Wayland 会话首次安装后需要**注销重新登录**，再执行：

```bash
gnome-extensions enable qingyu-weather@fuermos
```

调整/重启：

```bash
gnome-extensions disable qingyu-weather@fuermos
gnome-extensions enable qingyu-weather@fuermos
```

> 需要系统已有 `gnome-shell`、`gnome-extensions`；Ubuntu 24.04 默认满足。X11 会话可直接 Alt+F2 输入 `r` 重启 Shell。

## 配置文件

首次运行自动生成：

```
~/.config/qingyu-weather-desktop/config.json
```

```json
{
  "cityIndex": 0,
  "skin": 0,
  "size": 1,
  "font": 0,
  "refreshMinutes": 30,
  "weatherAlarmEnabled": false,
  "weatherAlarmTime": "07:00",
  "weatherAlarmRepeat": "daily",
  "weatherAlarmLastFired": "",
  "x": null,
  "y": null,
  "cities": [
    { "name": "长沙", "lat": 28.23, "lon": 112.94 }
  ]
}
```

- `cities`：可自行增减城市（名称、纬度、经度）；点击左上角城市名会按列表顺序循环切换
- `skin`：0–10，对应 11 套主题；`size`：0–3（小/标准/大/特大）；`font`：0–2（系统/思源黑体/霞鹜文楷）
- `x` / `y`：拖动后自动保存，删除这两个键（设为 `null`）可恢复默认右上角位置
- `weatherAlarmEnabled` / `weatherAlarmTime` / `weatherAlarmRepeat`：天气闹钟开关、24 小时制时间（`HH:mm`）与重复（`daily` / `weekdays` / `weekend`）；一般通过 `⏰` 弹窗设置，`weatherAlarmLastFired` 用于避免同一次闹钟重复触发
- 手动改完配置后禁用再启用扩展生效

## 目录

```
desktop/ubuntu/
├── install.sh
└── qingyu-weather@fuermos/
    ├── metadata.json
    ├── extension.js
    └── stylesheet.css
```

## 许可

- 代码：MIT
- 内置字体：Noto Sans SC、LXGW WenKai，SIL OFL 1.1（许可文本位于 `app/src/main/assets/licenses/`）
- 数据：Open-Meteo，CC BY 4.0