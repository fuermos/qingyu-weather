using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Reflection;
using System.Text;
using System.Text.RegularExpressions;
using System.Web.Script.Serialization;
using System.Windows.Forms;

namespace QingyuWeatherDesktop
{
    /// <summary>
    /// 桌面端轻量多语言：默认中文，英文通过共享语言包 en.json + 动态句式翻译。
    /// 语言保存在 config.language，不依赖系统区域设置。
    /// </summary>
    public static class Loc
    {
        private static string language = "zh";
        private static Dictionary<string, string> exact = new Dictionary<string, string>(StringComparer.Ordinal);
        private sealed class Rule
        {
            public Regex Pattern;
            public Func<Match, string> Render;
        }
        private static readonly List<Rule> rules = new List<Rule>();

        static Loc()
        {
            exact = LoadExact();
            BuildRules();
        }

        public static string Language { get { return language; } }
        public static bool IsEnglish { get { return language == "en"; } }

        public static string Normalize(string id)
        {
            return string.Equals((id ?? "").Trim(), "en", StringComparison.OrdinalIgnoreCase) ? "en" : "zh";
        }

        public static void SetLanguage(string id)
        {
            language = Normalize(id);
        }

        private static Dictionary<string, string> LoadExact()
        {
            Dictionary<string, string> map = new Dictionary<string, string>(StringComparer.Ordinal);
            try
            {
                using (Stream stream = Assembly.GetExecutingAssembly().GetManifestResourceStream("i18n-en.json"))
                {
                    if (stream == null) return map;
                    using (StreamReader reader = new StreamReader(stream, Encoding.UTF8))
                    {
                        JavaScriptSerializer json = new JavaScriptSerializer();
                        json.MaxJsonLength = 4 * 1024 * 1024;
                        Dictionary<string, object> raw = json.Deserialize<Dictionary<string, object>>(reader.ReadToEnd());
                        if (raw != null)
                        {
                            foreach (KeyValuePair<string, object> pair in raw)
                            {
                                string value = pair.Value as string;
                                if (!string.IsNullOrEmpty(pair.Key) && !string.IsNullOrEmpty(value))
                                    map[pair.Key] = value;
                            }
                        }
                    }
                }
            }
            catch
            {
            }
            return map;
        }

        private static void Add(string pattern, Func<Match, string> render)
        {
            rules.Add(new Rule { Pattern = new Regex(pattern, RegexOptions.Singleline | RegexOptions.CultureInvariant), Render = render });
        }

        public static string CompactDay(string zh)
        {
            if (!IsEnglish) return zh;
            switch (zh)
            {
                case "今天": return "Today";
                case "明天": return "Tmrw";
                case "后天": return "Day 2";
                default: return T(zh);
            }
        }

        private static string AqiShort(string zh)
        {
            switch (zh)
            {
                case "优": return "Good";
                case "良": return "Moderate";
                case "轻度污染": return "Light";
                case "中度污染": return "Mod.";
                case "重度污染": return "Heavy";
                case "严重污染": return "Severe";
                default: return T(zh);
            }
        }

        private static void BuildRules()
        {
            // 日期 / 日历
            Add(@"^(\d+)月(\d+)日 (.+)$", m => MonthShort(m.Groups[1].Value) + " " + m.Groups[2].Value + " " + T(m.Groups[3].Value));
            Add(@"^(\d+)/(\d+) (.+)$", m => MonthShort(m.Groups[1].Value) + "/" + m.Groups[2].Value + " " + T(m.Groups[3].Value));
            Add(@"^农历(闰?)(\d+)月(\d+)$", m => "Lunar " + m.Groups[1].Value + m.Groups[2].Value + "/" + m.Groups[3].Value);
            Add(@"^(\d+)时$", m => m.Groups[1].Value + ":00");
            Add(@"^(\d+)天(\d+)小时$", m => m.Groups[1].Value + "d " + m.Groups[2].Value + "h");
            Add(@"^(\d+)小时(\d+)分$", m => m.Groups[1].Value + "h " + m.Groups[2].Value + "m");
            Add(@"^(\d+)分钟$", m => m.Groups[1].Value + " min");
            Add(@"^日照 (\d+)小时(\d+)分$", m => "Daylight " + m.Groups[1].Value + "h " + m.Groups[2].Value + "m");
            Add(@"^日出 (.+) · 日落 (.+) · 日照 (\d+)小时(\d+)分$", m => "Sunrise " + m.Groups[1].Value + " · Sunset " + m.Groups[2].Value + " · Daylight " + m.Groups[3].Value + "h " + m.Groups[4].Value + "m");
            Add(@"^日出 (.+) · 日落 (.+)$", m => "Sunrise " + m.Groups[1].Value + " · Sunset " + m.Groups[2].Value);
            Add(@"^日出 (.+)$", m => "Sunrise " + m.Groups[1].Value);
            Add(@"^日落 (.+)$", m => "Sunset " + m.Groups[1].Value);

            // 天气组合行
            Add(@"^体感 (-?\d+)° · 湿度 (\d+)%$", m => "Feels " + m.Groups[1].Value + "° · Humidity " + m.Groups[2].Value + "%");
            Add(@"^最高 (-?\d+)° / 最低 (-?\d+)°$", m => "High " + m.Groups[1].Value + "° / Low " + m.Groups[2].Value + "°");
            Add(@"^(.+) (\d+)级 · (\d+) km/h$", m => T(m.Groups[1].Value) + " · Force " + m.Groups[2].Value + " · " + m.Groups[3].Value + " km/h");
            Add(@"^AQI (\d+) (.+)$", m => "AQI " + m.Groups[1].Value + " " + AqiShort(m.Groups[2].Value));
            Add(@"^(.+) · (.+) 更新$", m => T(m.Groups[1].Value) + " · " + T(m.Groups[2].Value));

            // 走路 / 扩展面板
            Add(@"^今天 (\d+:\d+)–(\d+:\d+) 散步$", m => "Walk today " + m.Groups[1].Value + "–" + m.Groups[2].Value);
            Add(@"^明天 (\d+:\d+)–(\d+:\d+) 散步$", m => "Walk tomorrow " + m.Groups[1].Value + "–" + m.Groups[2].Value);
            Add(@"^今天 (\d+:\d+)–(\d+:\d+) 骑摩托$", m => "Ride today " + m.Groups[1].Value + "–" + m.Groups[2].Value);
            Add(@"^明天 (\d+:\d+)–(\d+:\d+) 骑摩托$", m => "Ride tomorrow " + m.Groups[1].Value + "–" + m.Groups[2].Value);
            Add(@"^明天日出 (\d+:\d+)，白天光线充足时再骑车$", m => "Tomorrow's sunrise " + m.Groups[1].Value + ", ride again in daylight");
            Add(@"^当前 (-?\d+)°，骑行注意保暖与防风$", m => "Now " + m.Groups[1].Value + "° — dress warm and block the wind");
            Add(@"^气温 (-?\d+)°$", m => "Temp " + m.Groups[1].Value + "°");
            Add(@"^降水 (\d+)%$", m => "Rain " + m.Groups[1].Value + "%");
            Add(@"^当前 (-?\d+)°，外出注意体感温度$", m => "Now " + m.Groups[1].Value + "° — dress for how it feels");
            Add(@"^明天日出 (\d+:\d+)(，白天合适时段气温更舒适)?$", m =>
                "Tomorrow's sunrise " + m.Groups[1].Value + (m.Groups[2].Success ? ", daytime feels more comfortable" : ""));
            Add(@"^CPU (\d+)%$", m => "CPU " + m.Groups[1].Value + "%");
            Add(@"^内存 (.+)$", m => "RAM " + m.Groups[1].Value);
            Add(@"^磁盘可用 (.+) · 已运行 (.+)$", m => "Disk free " + m.Groups[1].Value + " · Uptime " + T(m.Groups[2].Value));
            Add(@"^磁盘可用 (.+)$", m => "Disk free " + m.Groups[1].Value);
            Add(@"^已运行 (.+)$", m => "Uptime " + T(m.Groups[1].Value));

            // 菜单 / 设置动态项
            Add(@"^(.+)（(\d+)%）$", m => T(m.Groups[1].Value) + " (" + m.Groups[2].Value + "%)");
            Add(@"^天气闹钟（(.+)）$", m => "Weather alarm (" + T(m.Groups[1].Value) + ")");
            Add(@"^设置时间…（当前 (.+)）$", m => "Set time… (current " + m.Groups[1].Value + ")");
            Add(@"^检查更新（当前 v(.+)）$", m => "Check for Updates (current v" + m.Groups[1].Value + ")");
            Add(@"^主题已切换：(.+)$", m => "Theme switched: " + T(m.Groups[1].Value));
            Add(@"^字号：(.+) (\d+)%$", m => "Text size: " + T(m.Groups[1].Value) + " " + m.Groups[2].Value + "%");
            Add(@"^天气闹钟：(.+)$", m => "Weather alarm: " + T(m.Groups[1].Value));
            Add(@"^天气闹钟重复：(.+)$", m => "Weather alarm repeat: " + T(m.Groups[1].Value));
            Add(@"^天气闹钟时间：(.+)$", m => "Weather alarm time: " + m.Groups[1].Value);
            Add(@"^已定位到 (.+?)(（(.+)）)?$", m => "Located: " + m.Groups[1].Value + (m.Groups[2].Success ? " (" + T(m.Groups[3].Value) + ")" : ""));

            // 对话框 / 错误提示
            Add(@"^当前已是最新版本 v(.+)。$", m => "You are on the latest version v" + m.Groups[1].Value + ".");
            Add(@"^打开运行日志失败：(.+)\n日志路径：(.+)$", m => "Failed to open runtime log: " + m.Groups[1].Value + "\nLog path: " + m.Groups[2].Value);
            Add(@"^时间格式不正确，请输入 00:00 到 23:59 之间的 24 小时制时间，例如 06:20。$", m => exact["时间格式不正确，请输入 00:00 到 23:59 之间的 24 小时制时间，例如 06:20。"]);
            Add(@"^添加城市失败：(.+)$", m => "Failed to add city: " + m.Groups[1].Value);
            Add(@"^自动定位失败：(.+)\n已保留当前城市；请检查网络或直接在「添加城市…」中手动添加。$", m =>
                "Auto-location failed: " + m.Groups[1].Value + "\nCurrent city kept. Check your network or add a city manually via Add City…");
            Add(@"^自动定位失败：(.+)\n请检查网络；也可在 Windows 设置 → 隐私 → 位置中允许桌面应用访问位置，或手动选择城市。$", m =>
                "Auto-location failed: " + m.Groups[1].Value + "\nCheck your network, allow desktop apps to access location in Windows Settings → Privacy → Location, or choose a city manually.");
            Add(@"^自动定位失败：(.+)$", m => "Auto-location failed: " + m.Groups[1].Value);
            Add(@"^检查更新失败：(.+)\n请检查网络后重试。$", m => "Update check failed: " + T(m.Groups[1].Value) + "\nCheck your network and retry.");
            Add(@"^检查更新失败：(.+)$", m => "Update check failed: " + T(m.Groups[1].Value));
            Add(@"^发现新版本 v(.+)（当前 v(.+)）\n(.+)$", m => "New version v" + m.Groups[1].Value + " (current v" + m.Groups[2].Value + ")\n" + m.Groups[3].Value);
            Add(@"^下载更新失败：(.+)\n请检查网络后重试。$", m => "Update download failed: " + m.Groups[1].Value + "\nCheck your network and retry.");
            Add(@"^设置开机启动失败：(.+)$", m => "Failed to update startup setting: " + m.Groups[1].Value);
            Add(@"^晴屿天气遇到错误：(.+)\n当前城市与设置已保留，错误已记录到 runtime.log / crash.log。$", m =>
                "Qingyu Weather encountered an error: " + m.Groups[1].Value + "\nCurrent city and settings are preserved. The error was logged to runtime.log / crash.log.");
            Add(@"^发现新版本 v(.+)，右键托盘图标 →「检查更新」即可自动升级。$", m =>
                "New version v" + m.Groups[1].Value + " available. Right-click the tray icon → Check for Updates to upgrade.");
            Add(@"^正在下载新版本 v(.+)…$", m => "Downloading new version v" + m.Groups[1].Value + "…");

            // 太阳/月亮与预警等复合标题
            Add(@"^☔ (.+) 降雨提醒$", m => "☔ Rain reminder for " + m.Groups[1].Value);
            Add(@"^❄️ (.+) 降雪提醒$", m => "❄️ Snow reminder for " + m.Groups[1].Value);
            Add(@"^(.+)预警$", m => T(m.Groups[1].Value) + " alert");

            // 计步同步
            Add(@"^计步同步（(.+)）$", m => "Step Sync (" + T(m.Groups[1].Value) + ")");
            Add(@"^推送地址：(.+)$", m => "Push URL: " + m.Groups[1].Value);
            Add(@"^(\d+) 步$", m => m.Groups[1].Value + " steps");
            Add(@"^今日步数 (\d+) 步$", m => "Steps today: " + m.Groups[1].Value);
            Add(@"^今日 (\d+) 步$", m => "Steps " + m.Groups[1].Value);

            // 语音引擎与音色
            Add(@"^语音引擎（当前：(.+)）$", m => "Voice engine (current: " + T(m.Groups[1].Value) + ")");
            Add(@"^语音引擎：(.+)$", m => "Voice engine: " + T(m.Groups[1].Value));
            Add(@"^内置精修（离线）· (.+)$", m => "Built-in (offline) · " + T(m.Groups[1].Value));
            Add(@"^Edge 在线音色 · (.+)$", m => "Edge online · " + T(m.Groups[1].Value));
            Add(@"^Edge 在线需联网；内置精修与系统语音可离线使用$", m => "Edge online needs network; built-in and System TTS work offline");
        }

        private static string MonthShort(string month)
        {
            int m;
            if (!int.TryParse(month, NumberStyles.Integer, CultureInfo.InvariantCulture, out m)) return month;
            string[] names = new string[] { "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec" };
            if (m < 1 || m > 12) return month;
            return names[m - 1];
        }

        public static string T(string text)
        {
            if (!IsEnglish || string.IsNullOrEmpty(text)) return text;
            string hit;
            if (exact.TryGetValue(text, out hit)) return hit;
            for (int i = 0; i < rules.Count; i++)
            {
                Match match = rules[i].Pattern.Match(text);
                if (match.Success)
                {
                    try { return rules[i].Render(match); }
                    catch { }
                }
            }
            return Fallback(text);
        }

        private static string Fallback(string text)
        {
            if (text == null || text.Length > 260) return text;
            string[] separators = new string[] { " · ", " / ", "、", "，", ", " };
            for (int s = 0; s < separators.Length; s++)
            {
                string sep = separators[s];
                if (text.IndexOf(sep, StringComparison.Ordinal) < 0) continue;
                string[] parts = text.Split(new string[] { sep }, StringSplitOptions.None);
                if (parts.Length < 2 || parts.Length > 8) continue;
                bool changed = false;
                for (int i = 0; i < parts.Length; i++)
                {
                    string translated = T(parts[i]);
                    if (translated != parts[i]) changed = true;
                    parts[i] = translated;
                }
                if (changed) return string.Join(sep == "，" ? ", " : sep, parts);
            }
            return text;
        }

        public static string Term(string term)
        {
            if (!IsEnglish) return term;
            if (term == "小雪") return "Minor Snow";
            if (term == "大雪") return "Major Snow";
            return T(term);
        }

        public static string LicenseText()
        {
            if (!IsEnglish)
            {
                return "晴屿天气桌面组件（MIT License）\n\n" +
                    "天气数据：Open-Meteo（CC BY 4.0，非商业使用免费），或在右键菜单「天气数据源」切换为小米天气（非官方接口，仅供个人学习自用，请勿商用；数据仅供参考）\n" +
                    "空气质量：Open-Meteo Air Quality（US AQI 参考值）；小米天气源使用接口返回的国内 AQI\n" +
                    "IP 定位兜底：太平洋电脑网 IP 库 / vore.top / ipwho.is（仅系统定位不可用时使用，城市级精度）\n" +
                    "城市搜索与逆地理编码：Photon / OpenStreetMap（© OpenStreetMap contributors，ODbL）\n" +
                    "内置字体：思源黑体 Noto Sans SC、霞鹜文楷 LXGW WenKai（均为 SIL OFL 1.1）\n\n" +
                    "内置离线语音：mili-tts v0.3.1（Apache-2.0）及 chibi-tts-flutter、mili-yomi-zh、英文前端组件（含 CMU cmudict，BSD-2-Clause）；含苏晴、林溪、陆川与 6 个自定义音色（新闻播音男声、薇薇安、瑟琳娜、干练职场女声、深夜电台女声、童声小男孩），支持中英文，无需联网\n" +
                    "Edge 在线语音：微软 Edge Read Aloud 非官方接口（Sec-MS-GEC v2 算法移植自 MIT 许可的 tts-edge-java）；需联网，播报文本会发送到微软服务，短句音频缓存在本机；失败自动回退系统语音\n\n" +
                    "数据与预报仅供参考，请以当地气象台发布为准。\n" +
                    "许可全文随程序内嵌，也可在仓库 app/src/main/assets/licenses 查看。";
            }
            return "Qingyu Weather Desktop (MIT License)\n\n" +
                "Weather data: Open-Meteo (CC BY 4.0, free for non-commercial use), or switch to Xiaomi Weather in the right-click Weather Source menu (unofficial API, personal use only; data for reference only)\n" +
                "Air quality: Open-Meteo Air Quality (US AQI reference); the Xiaomi source uses domestic AQI from its API\n" +
                "IP location fallback: PConline IP library / vore.top / ipwho.is (city-level, only when system location is unavailable)\n" +
                "City search and reverse geocoding: Photon / OpenStreetMap (© OpenStreetMap contributors, ODbL)\n" +
                "Bundled fonts: Noto Sans SC, LXGW WenKai (both SIL OFL 1.1)\n\n" +
                "Built-in offline voice: mili-tts v0.3.1 (Apache-2.0) with chibi-tts-flutter, mili-yomi-zh and the English frontend (including CMU cmudict, BSD-2-Clause); includes Suqing, Linxi, Luchuan and 6 custom voices (News Anchor, Vivian, Serena, Poised Professional, Late-Night Radio Host, Child Boy) for Chinese and English, no network required\n" +
                "Edge online voice: unofficial Microsoft Edge Read Aloud endpoint (Sec-MS-GEC v2 ported from MIT-licensed tts-edge-java); requires network, spoken text is sent to Microsoft services and short clips are cached locally; falls back to System TTS on failure\n\n" +
                "Data and forecasts are for reference only; follow local meteorological authorities.\n" +
                "Full license texts are bundled with the program and also available at app/src/main/assets/licenses in the repository.";
        }

        public static void ApplyMenu(ToolStripItemCollection items)
        {
            if (items == null) return;
            for (int i = 0; i < items.Count; i++)
            {
                ToolStripMenuItem mi = items[i] as ToolStripMenuItem;
                if (mi == null) continue;
                if (!string.IsNullOrEmpty(mi.Text)) mi.Text = T(mi.Text);
                if (mi.DropDownItems != null && mi.DropDownItems.Count > 0)
                    ApplyMenu(mi.DropDownItems);
            }
        }

        public static DialogResult Show(string text, string caption, MessageBoxButtons buttons, MessageBoxIcon icon)
        {
            return MessageBox.Show(T(text), T(caption), buttons, icon);
        }
    }
}