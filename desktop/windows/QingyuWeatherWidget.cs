using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using System.Drawing.Text;
using System.Globalization;
using System.IO;
using System.Net;
using System.Net.Cache;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows.Forms;
using Microsoft.Win32;
using Microsoft.VisualBasic;
#if SYSTEM_LOCATION
using Windows.Devices.Geolocation;
using Windows.Foundation;
#endif

namespace QingyuWeatherDesktop
{
    public class CityConfig
    {
        public string name = "长沙";
        public double lat = 28.23;
        public double lon = 112.94;

        public CityConfig() { }
        public CityConfig(string n, double la, double lo) { name = n; lat = la; lon = lo; }
    }

    public class AppConfig
    {
        public List<CityConfig> cities = new List<CityConfig>();
        public int cityIndex = 0;
        public int skinIndex = 0;
        public int fontIndex = 0;
        public int sizeIndex = 1;
        public int x = 0;
        public int y = 0;
        public bool hasPosition = false;
        // 旧版本遗留字段，仅用于兼容已有 config.json；组件现固定为桌面层，不再置顶。
        public bool alwaysOnTop = false;
        // 组件整体不透明度百分比（30–100）。
        public int opacity = 100;
        public int refreshMinutes = 30;
        public string lastUpdateCheck = "";
        public bool autoLocate = true;
        // 天气数据源：open_meteo（默认，Open-Meteo 开放数据）或 xiaomi（小米天气非官方接口，个人自用）。
        public string dataSource = "open_meteo";
        // 桌面天气闹钟：仅在程序运行（含托盘）时触发；时间格式 HH:mm，重复 daily/weekdays/weekend。
        public bool weatherAlarmEnabled = false;
        public string weatherAlarmTime = "07:00";
        public string weatherAlarmRepeat = "daily";
        public string weatherAlarmLastFired = "";
        // 语音播报引擎与音色（与 Android 端一致）：system（系统 TTS 离线）、edge（Edge 在线）、mili（内置精修离线）。
        public string ttsEngine = "system";
        public string ttsVoice = "zh-CN-XiaoxiaoNeural";
        public string ttsMiliVoice = "suqing";
        // 桌面扩展包：展开面板状态；默认折叠，保持原有紧凑组件体验。
        public bool extensionExpanded = false;
        // 界面语言：zh（默认简体中文）或 en（English）。
        public string language = "zh";
        // 局域网计步同步：手机/手表向 http://<本机IP>:stepPort/steps POST 步数。
        public int stepPort = 8765;
        public long stepCount = -1;
        public string stepDate = "";
        public string stepSource = "";
        public long stepUpdatedAt = 0;
    }

    public class UpdateInfo
    {
        public string version;
        public string downloadUrl;
        public long size;
        public string notes;
    }

    public class CacheFile
    {
        public string cityName;
        public double lat;
        public double lon;
        public string weatherJson;
        public string airJson;
        public long savedAt;
        // 缓存对应的数据源，切换数据源后不会误读旧源缓存。
        public string source = "open_meteo";
    }

    public class HourPoint
    {
        public string label;
        public int temp;
        public int code;
        public int precipProb;
        public bool night;
        public int hour = -1;
        public double windSpeed;
    }

    public class DayPoint
    {
        public string weekday;
        public string dateLabel;
        public int code;
        public int high;
        public int low;
        public int precipProb;
        public string sunrise = "";
        public string sunset = "";
    }

    public class WeatherSnapshot
    {
        public string cityName;
        public double lat;
        public double lon;
        public DateTime fetchedAt;
        public double currentTemp;
        public double feelsLike;
        public int humidity;
        public int code;
        public bool isDay;
        public double windSpeed;
        public double windDeg;
        public string currentTime;
        public int? aqi;
        public string source = "open_meteo";
        public List<HourPoint> hourly = new List<HourPoint>();
        public List<DayPoint> daily = new List<DayPoint>();

        public string updatedText
        {
            get
            {
                if (!string.IsNullOrEmpty(currentTime) && currentTime.Length >= 16)
                    return currentTime.Substring(11, 5);
                return fetchedAt.ToString("HH:mm");
            }
        }

        public string dateText
        {
            get
            {
                if (!string.IsNullOrEmpty(currentTime) && currentTime.Length >= 10)
                {
                    DateTime dt;
                    if (DateTime.TryParseExact(currentTime.Substring(0, 10), "yyyy-MM-dd",
                        CultureInfo.InvariantCulture, DateTimeStyles.None, out dt))
                    {
                        return ChineseCalendar.FormatDateLine(dt);
                    }
                }
                return ChineseCalendar.FormatDateLine(fetchedAt);
            }
        }

        public static string WeekdayCn(DayOfWeek d)
        {
            switch (d)
            {
                case DayOfWeek.Monday: return "周一";
                case DayOfWeek.Tuesday: return "周二";
                case DayOfWeek.Wednesday: return "周三";
                case DayOfWeek.Thursday: return "周四";
                case DayOfWeek.Friday: return "周五";
                case DayOfWeek.Saturday: return "周六";
                default: return "周日";
            }
        }
    }

    /// <summary>
    /// 离线农历与二十四节气：数据表由 lunar-java（MIT）生成，覆盖 1999–2060 年。
    /// 日期行格式：公历 + 星期 · 农历，仅当天交节气时追加节气名。
    /// </summary>
    public static class ChineseCalendar
    {
        private const int StartYear = 1999;
        private const int EndYear = 2060;
        // 每年 10 位：CNY 月日(4) + 闰月(2，00 表示无闰月) + 13 个月大小月掩码(4 位十六进制，1=30 天)
        private const string LunarData = "0216000749;0205000693;012404152B;021200052B;0201000A5B;012202155A;020900056A;0129071B55;0218000BA4;0207000B49;0126051A93;0214000A95;020300052D;0123040AAD;0210000AB5;01310915AA;02190005D2;0208000DA5;0128061D4A;0216000D4A;0205000C95;012504152E;0212000556;0201000AB5;01220215B2;02100006D2;0129060EA5;0217000725;020600064B;0126050C97;0213000CAB;020300055A;0123030AD6;0211000B69;0131111752;0219000B52;0208000B25;0128061A4B;0215000A4B;02040004AB;012405055B;02120005AD;0201000B6A;0122021B52;0210000D92;0130071D25;0217000D25;0206000A55;01260514AD;02140004B6;02020005B5;0123030DAA;0211000EC9;0201081E92;0219000E92;0208000D26;0128060A56;0215000A57;02040004D6;01240406D5;0212000755;0202000749";
        // 每年 24 节气，每项 4 位 MMDD，顺序：小寒…冬至
        private const string TermData = "010601200204021903060321040504200506052106060622070707230808082309080923100910241108112312071222;010601210204021903050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100910241108112312071222;010601210204021903050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100910241108112312071222;010601210204021903050320040404200505052106050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100810241108112312071222;010601210204021903050320040404200505052006050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100810241108112212071222;010601200204021903050320040404190505052006050621070707220807082309070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903050321040504200505052106060621070707230807082309080923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810241108112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021903050320040504200505052106060621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810241108112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052006050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100710231107112212061221;010501200203021803050320040404190505052006050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050620070607220807082209070922100710231107112112061221;010501190203021803050320040404190505052006050621070607220807082209070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903050320040504200505052106060621070707230807082309070923100810231107112212071222;010501200204021903050320040404190505052006050620070607220807082209070922100710231107112112061221;010501190203021803050320040404190505052006050621070607220807082209070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903050320040404190505052006050620070607220807082209070922100710231107112112061221;010501190203021803050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021903050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903050320040404190505052006050620070607220807082209070922100710221106112112061221";

        private static readonly string[] LunarRecords = LunarData.Split(';');
        private static readonly string[] TermRecords = TermData.Split(';');
        private static readonly string[] TermNames = new string[]
        {
            "小寒", "大寒", "立春", "雨水", "惊蛰", "春分", "清明", "谷雨",
            "立夏", "小满", "芒种", "夏至", "小暑", "大暑", "立秋", "处暑",
            "白露", "秋分", "寒露", "霜降", "立冬", "小雪", "大雪", "冬至"
        };
        private static readonly string[] LunarMonthNames = new string[]
        {
            "正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"
        };
        private static readonly string[] LunarDayNames = new string[]
        {
            "", "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
            "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
            "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
        };

        public static string FormatDateLine(DateTime date)
        {
            string fest = Festival(date);
            string term = SolarTerm(date);
            if (Loc.IsEnglish)
            {
                string[] months = new string[] { "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec" };
                string head = fest.Length > 0 ? Loc.T(fest) : Loc.T(WeatherSnapshot.WeekdayCn(date.DayOfWeek));
                StringBuilder en = new StringBuilder(months[date.Month - 1]).Append(" ").Append(date.Day).Append(" ").Append(head);
                string lunarEn = LunarText(date);
                if (lunarEn.Length > 0) en.Append(" · ").Append(lunarEn);
                if (term.Length > 0) en.Append(" · ").Append(Loc.Term(term));
                return en.ToString();
            }
            string baseText = fest.Length > 0
                ? string.Format(CultureInfo.InvariantCulture, "{0}月{1}日 {2}", date.Month, date.Day, fest)
                : string.Format(CultureInfo.InvariantCulture, "{0}月{1}日 {2}",
                    date.Month, date.Day, WeatherSnapshot.WeekdayCn(date.DayOfWeek));
            string lunar = LunarText(date);
            StringBuilder sb = new StringBuilder(baseText);
            if (lunar.Length > 0) sb.Append(" · ").Append(lunar);
            if (term.Length > 0) sb.Append(" · ").Append(term);
            return sb.ToString();
        }

        /// <summary>返回当天节日（公历节日 + 农历传统节日），同日多个节日用「、」连接。</summary>
        public static string Festival(DateTime date)
        {
            List<string> names = new List<string>();
            switch (date.Month * 100 + date.Day)
            {
                case 101: names.Add("元旦"); break;
                case 214: names.Add("情人节"); break;
                case 308: names.Add("妇女节"); break;
                case 312: names.Add("植树节"); break;
                case 501: names.Add("劳动节"); break;
                case 504: names.Add("青年节"); break;
                case 601: names.Add("儿童节"); break;
                case 910: names.Add("教师节"); break;
                case 1001: names.Add("国庆节"); break;
                case 1224: names.Add("平安夜"); break;
                case 1225: names.Add("圣诞节"); break;
            }
            int lm, ld;
            bool leap, lastDay;
            LunarTextInternal(date, out lm, out ld, out leap, out lastDay);
            if (lm > 0 && !leap)
            {
                switch (lm * 100 + ld)
                {
                    case 101: names.Add("春节"); break;
                    case 115: names.Add("元宵节"); break;
                    case 505: names.Add("端午节"); break;
                    case 707: names.Add("七夕节"); break;
                    case 815: names.Add("中秋节"); break;
                    case 909: names.Add("重阳节"); break;
                    case 1208: names.Add("腊八节"); break;
                }
            }
            if (lastDay) names.Add("除夕");
            return string.Join("、", names.ToArray());
        }

        public static string LunarText(DateTime date)
        {
            int lm, ld;
            bool leap, lastDay;
            return LunarTextInternal(date, out lm, out ld, out leap, out lastDay);
        }

        private static string LunarTextInternal(DateTime date, out int outMonth, out int outDay, out bool outLeap, out bool outLastDay)
        {
            outMonth = 0;
            outDay = 0;
            outLeap = false;
            outLastDay = false;
            try
            {
                DateTime day = date.Date;
                int gy = day.Year;
                if (gy < StartYear || gy > EndYear) return "";
                int lunarYear = gy;
                string rec = LunarRecords[lunarYear - StartYear];
                int cnyMonth = int.Parse(rec.Substring(0, 2), CultureInfo.InvariantCulture);
                int cnyDay = int.Parse(rec.Substring(2, 2), CultureInfo.InvariantCulture);
                DateTime cny = new DateTime(lunarYear, cnyMonth, cnyDay);
                if (day < cny)
                {
                    lunarYear = gy - 1;
                    if (lunarYear < StartYear) return "";
                    rec = LunarRecords[lunarYear - StartYear];
                    cnyMonth = int.Parse(rec.Substring(0, 2), CultureInfo.InvariantCulture);
                    cnyDay = int.Parse(rec.Substring(2, 2), CultureInfo.InvariantCulture);
                    cny = new DateTime(lunarYear, cnyMonth, cnyDay);
                }
                int offset = (int)(day - cny).TotalDays;
                int leap = int.Parse(rec.Substring(4, 2), CultureInfo.InvariantCulture);
                int mask = int.Parse(rec.Substring(6, 4), NumberStyles.HexNumber, CultureInfo.InvariantCulture);
                int idx = 0;
                for (int m = 1; m <= 12; m++)
                {
                    int len = ((mask >> idx) & 1) != 0 ? 30 : 29;
                    if (offset < len)
                    {
                        outMonth = m;
                        outDay = offset + 1;
                        outLastDay = m == 12 && offset + 1 == len;
                        return FormatLunar(m, offset + 1, false);
                    }
                    offset -= len;
                    idx++;
                    if (leap == m)
                    {
                        len = ((mask >> idx) & 1) != 0 ? 30 : 29;
                        if (offset < len)
                        {
                            outMonth = m;
                            outDay = offset + 1;
                            outLeap = true;
                            outLastDay = m == 12 && offset + 1 == len;
                            return FormatLunar(m, offset + 1, true);
                        }
                        offset -= len;
                        idx++;
                    }
                }
            }
            catch
            {
            }
            return "";
        }

        private static string FormatLunar(int month, int day, bool leap)
        {
            if (month < 1 || month > 12 || day < 1 || day > 30) return "";
            if (Loc.IsEnglish) return "Lunar " + (leap ? "leap " : "") + month + "/" + day;
            return "农历" + (leap ? "闰" : "") + LunarMonthNames[month - 1] + "月" + LunarDayNames[day];
        }

        /// <summary>仅在当天交节气时返回节气名，非节气日返回空。</summary>
        public static string SolarTerm(DateTime date)
        {
            try
            {
                int y = date.Year;
                if (y < StartYear || y > EndYear) return "";
                int key = date.Month * 100 + date.Day;
                string rec = TermRecords[y - StartYear];
                for (int i = 0; i < 24; i++)
                {
                    int v = int.Parse(rec.Substring(i * 4, 4), CultureInfo.InvariantCulture);
                    if (v == key) return TermNames[i];
                    if (v > key) break;
                }
                return "";
            }
            catch
            {
                return "";
            }
        }
    }

    public static class WmoWeather
    {
        public static string Text(int code)
        {
            switch (code)
            {
                case 0: return "晴";
                case 1: return "晴间多云";
                case 2: return "多云";
                case 3: return "阴";
                case 45: return "雾";
                case 48: return "雾凇";
                case 51: return "小毛毛雨";
                case 53: return "毛毛雨";
                case 55: return "浓毛毛雨";
                case 56: return "冻毛毛雨";
                case 57: return "强冻毛毛雨";
                case 61: return "小雨";
                case 63: return "中雨";
                case 65: return "大雨";
                case 66: return "冻雨";
                case 67: return "强冻雨";
                case 71: return "小雪";
                case 73: return "中雪";
                case 75: return "大雪";
                case 77: return "雪粒";
                case 80: return "阵雨";
                case 81: return "强阵雨";
                case 82: return "暴雨";
                case 85: return "阵雪";
                case 86: return "强阵雪";
                case 95: return "雷阵雨";
                case 96: return "雷暴伴冰雹";
                case 99: return "强雷暴伴冰雹";
                default: return "多云";
            }
        }

        // clear / partly / cloudy / fog / rain / snow / thunder
        public static string Category(int code)
        {
            if (code == 0) return "clear";
            if (code == 1 || code == 2) return "partly";
            if (code == 3) return "cloudy";
            if (code == 45 || code == 48) return "fog";
            if (code == 51 || code == 53 || code == 55 || code == 56 || code == 57 ||
                code == 61 || code == 63 || code == 65 || code == 66 || code == 67 ||
                code == 80 || code == 81 || code == 82) return "rain";
            if (code == 71 || code == 73 || code == 75 || code == 77 || code == 85 || code == 86) return "snow";
            if (code == 95 || code == 96 || code == 99) return "thunder";
            return "cloudy";
        }

        public static string AqiCategory(int aqi)
        {
            if (aqi <= 50) return "优";
            if (aqi <= 100) return "良";
            if (aqi <= 150) return "轻度污染";
            if (aqi <= 200) return "中度污染";
            if (aqi <= 300) return "重度污染";
            return "严重污染";
        }

        public static string WindDir(double deg)
        {
            double d = ((deg % 360) + 360) % 360;
            if (d >= 337.5 || d < 22.5) return "北风";
            if (d < 67.5) return "东北风";
            if (d < 112.5) return "东风";
            if (d < 157.5) return "东南风";
            if (d < 202.5) return "南风";
            if (d < 247.5) return "西南风";
            if (d < 292.5) return "西风";
            return "西北风";
        }

        public static int WindLevel(double kmh)
        {
            if (kmh < 1) return 0;
            if (kmh < 6) return 1;
            if (kmh < 12) return 2;
            if (kmh < 20) return 3;
            if (kmh < 29) return 4;
            if (kmh < 39) return 5;
            if (kmh < 50) return 6;
            if (kmh < 62) return 7;
            if (kmh < 75) return 8;
            if (kmh < 89) return 9;
            if (kmh < 103) return 10;
            if (kmh < 118) return 11;
            return 12;
        }
    }

    /// <summary>小米天气非官方接口（个人学习自用）的请求地址与 locationKey 解析。</summary>
    public static class XiaomiWeather
    {
        private const string BaseUrl = "https://weatherapi.market.xiaomi.com/wtr-v3/";
        private const string AppKey = "weather20151024";
        private const string Sign = "zUFJoAR2ZVrDy1vF3D07";
        private const string Locale = "zh_cn";
        public const string UserAgent = "MiWeather/1.0 Android";
        private static readonly JavaScriptSerializer Ser = new JavaScriptSerializer();

        public static string GeoUrl(double lat, double lon)
        {
            return BaseUrl + "location/city/geo?latitude=" + lat.ToString("0.####", CultureInfo.InvariantCulture) +
                "&longitude=" + lon.ToString("0.####", CultureInfo.InvariantCulture) +
                "&locale=" + Locale;
        }

        public static string WeatherUrl(double lat, double lon, string locationKey)
        {
            return BaseUrl + "weather/all?latitude=" + lat.ToString("0.####", CultureInfo.InvariantCulture) +
                "&longitude=" + lon.ToString("0.####", CultureInfo.InvariantCulture) +
                "&isLocated=false&locationKey=" + Uri.EscapeDataString(locationKey) +
                "&days=4&appKey=" + AppKey + "&sign=" + Sign + "&isGlobal=false&locale=" + Locale;
        }

        public static string ExtractLocationKey(string json)
        {
            object root = Ser.DeserializeObject(json);
            object[] arr = root as object[];
            object first = arr != null ? (arr.Length > 0 ? arr[0] : null) : root;
            Dictionary<string, object> o = first as Dictionary<string, object>;
            if (o == null || !o.ContainsKey("locationKey") || o["locationKey"] == null) return null;
            string key = Convert.ToString(o["locationKey"], CultureInfo.InvariantCulture);
            return !string.IsNullOrEmpty(key) && key.StartsWith("weathercn:", StringComparison.Ordinal) ? key : null;
        }
    }

    public static class WeatherParser
    {
        private static readonly JavaScriptSerializer Ser = new JavaScriptSerializer();

        private static Dictionary<string, object> Obj(object o)
        {
            return o as Dictionary<string, object>;
        }

        private static Dictionary<string, object> Child(Dictionary<string, object> o, string key)
        {
            if (o == null || !o.ContainsKey(key)) return null;
            return Obj(o[key]);
        }

        private static object[] Arr(object o)
        {
            return o as object[];
        }

        private static double Dbl(object o, double fallback)
        {
            if (o == null) return fallback;
            try { return Convert.ToDouble(o, CultureInfo.InvariantCulture); }
            catch { return fallback; }
        }

        private static int Int(object o, int fallback)
        {
            if (o == null) return fallback;
            try { return (int)Math.Round(Convert.ToDouble(o, CultureInfo.InvariantCulture)); }
            catch { return fallback; }
        }

        private static string Str(object o, string fallback)
        {
            if (o == null) return fallback;
            return Convert.ToString(o, CultureInfo.InvariantCulture);
        }

        public static WeatherSnapshot Parse(CityConfig city, string weatherJson, string airJson, string source = "open_meteo")
        {
            if (source == "xiaomi") return ParseXiaomi(city, weatherJson);
            Dictionary<string, object> root = Obj(Ser.DeserializeObject(weatherJson));
            if (root == null) throw new Exception("天气数据为空");
            Dictionary<string, object> cur = Obj(root.ContainsKey("current") ? root["current"] : null);
            if (cur == null) throw new Exception("天气数据缺少 current");

            WeatherSnapshot s = new WeatherSnapshot();
            s.source = "open_meteo";
            s.cityName = city.name;
            s.lat = city.lat;
            s.lon = city.lon;
            s.fetchedAt = DateTime.Now;
            s.currentTemp = Dbl(cur.ContainsKey("temperature_2m") ? cur["temperature_2m"] : null, 0);
            s.feelsLike = Dbl(cur.ContainsKey("apparent_temperature") ? cur["apparent_temperature"] : null, s.currentTemp);
            s.humidity = Int(cur.ContainsKey("relative_humidity_2m") ? cur["relative_humidity_2m"] : null, 0);
            s.code = Int(cur.ContainsKey("weather_code") ? cur["weather_code"] : null, 0);
            s.isDay = Int(cur.ContainsKey("is_day") ? cur["is_day"] : null, 1) == 1;
            s.windSpeed = Dbl(cur.ContainsKey("wind_speed_10m") ? cur["wind_speed_10m"] : null, 0);
            s.windDeg = Dbl(cur.ContainsKey("wind_direction_10m") ? cur["wind_direction_10m"] : null, 0);
            s.currentTime = Str(cur.ContainsKey("time") ? cur["time"] : null, "");

            Dictionary<string, object> hourly = Obj(root.ContainsKey("hourly") ? root["hourly"] : null);
            if (hourly != null)
            {
                object[] times = Arr(hourly.ContainsKey("time") ? hourly["time"] : null);
                object[] temps = Arr(hourly.ContainsKey("temperature_2m") ? hourly["temperature_2m"] : null);
                object[] codes = Arr(hourly.ContainsKey("weather_code") ? hourly["weather_code"] : null);
                object[] probs = Arr(hourly.ContainsKey("precipitation_probability") ? hourly["precipitation_probability"] : null);
                object[] winds = Arr(hourly.ContainsKey("wind_speed_10m") ? hourly["wind_speed_10m"] : null);
                if (times != null)
                {
                    string prefix = s.currentTime.Length >= 13 ? s.currentTime.Substring(0, 13) : "";
                    int start = -1;
                    for (int i = 0; i < times.Length; i++)
                    {
                        string t = Str(times[i], "");
                        if (t.Length >= 13 && t.Substring(0, 13) == prefix) { start = i; break; }
                    }
                    if (start < 0) start = 0;
                    for (int k = 0; k < 24 && start + k < times.Length; k++)
                    {
                        int idx = start + k;
                        string t = Str(times[idx], "");
                        int hour = 0;
                        if (t.Length >= 13) int.TryParse(t.Substring(11, 2), out hour);
                        HourPoint p = new HourPoint();
                        p.label = k == 0 ? "现在" : string.Format("{0}时", hour);
                        p.hour = hour;
                        p.temp = temps != null && idx < temps.Length ? Int(temps[idx], 0) : 0;
                        p.code = codes != null && idx < codes.Length ? Int(codes[idx], 0) : 0;
                        p.precipProb = probs != null && idx < probs.Length ? Int(probs[idx], 0) : 0;
                        p.windSpeed = winds != null && idx < winds.Length ? Dbl(winds[idx], 0) : s.windSpeed;
                        p.night = hour < 6 || hour >= 18;
                        s.hourly.Add(p);
                    }
                }
            }

            Dictionary<string, object> daily = Obj(root.ContainsKey("daily") ? root["daily"] : null);
            if (daily != null)
            {
                object[] times = Arr(daily.ContainsKey("time") ? daily["time"] : null);
                object[] codes = Arr(daily.ContainsKey("weather_code") ? daily["weather_code"] : null);
                object[] highs = Arr(daily.ContainsKey("temperature_2m_max") ? daily["temperature_2m_max"] : null);
                object[] lows = Arr(daily.ContainsKey("temperature_2m_min") ? daily["temperature_2m_min"] : null);
                object[] probs = Arr(daily.ContainsKey("precipitation_probability_max") ? daily["precipitation_probability_max"] : null);
                object[] sunrises = Arr(daily.ContainsKey("sunrise") ? daily["sunrise"] : null);
                object[] sunsets = Arr(daily.ContainsKey("sunset") ? daily["sunset"] : null);
                if (times != null)
                {
                    for (int i = 0; i < 3 && i < times.Length; i++)
                    {
                        string t = Str(times[i], "");
                        DayPoint d = new DayPoint();
                        d.sunrise = sunrises != null && i < sunrises.Length ? Str(sunrises[i], "") : "";
                        d.sunset = sunsets != null && i < sunsets.Length ? Str(sunsets[i], "") : "";
                        DateTime dt;
                        if (DateTime.TryParseExact(t, "yyyy-MM-dd", CultureInfo.InvariantCulture, DateTimeStyles.None, out dt))
                        {
                            d.dateLabel = string.Format("{0}/{1}", dt.Month, dt.Day);
                            if (i == 0) d.weekday = "今天";
                            else if (i == 1) d.weekday = "明天";
                            else d.weekday = "后天";
                        }
                        else
                        {
                            d.dateLabel = t;
                            d.weekday = i == 0 ? "今天" : (i == 1 ? "明天" : "后天");
                        }
                        d.code = codes != null && i < codes.Length ? Int(codes[i], 0) : 0;
                        d.high = highs != null && i < highs.Length ? Int(highs[i], 0) : 0;
                        d.low = lows != null && i < lows.Length ? Int(lows[i], 0) : 0;
                        d.precipProb = probs != null && i < probs.Length ? Int(probs[i], 0) : 0;
                        s.daily.Add(d);
                    }
                }
            }

            if (!string.IsNullOrEmpty(airJson))
            {
                try
                {
                    Dictionary<string, object> airRoot = Obj(Ser.DeserializeObject(airJson));
                    Dictionary<string, object> airCur = airRoot != null ? Obj(airRoot.ContainsKey("current") ? airRoot["current"] : null) : null;
                    if (airCur != null && airCur.ContainsKey("us_aqi") && airCur["us_aqi"] != null)
                        s.aqi = Int(airCur["us_aqi"], 0);
                }
                catch { }
            }
            return s;
        }

        private static double NumberOf(Dictionary<string, object> wrapper, double fallback)
        {
            if (wrapper == null || !wrapper.ContainsKey("value")) return fallback;
            return Dbl(wrapper["value"], fallback);
        }

        private static DateTimeOffset? ParseTime(string text)
        {
            DateTimeOffset dto;
            if (DateTimeOffset.TryParse(text, CultureInfo.InvariantCulture, DateTimeStyles.None, out dto)) return dto;
            return null;
        }

        // 把小米天气 0-56 天气码转换为桌面端通用的 WMO 天气码，保证图标与文案一致。
        public static int XiaomiToWmo(int code)
        {
            switch (code)
            {
                case 0: return 0;
                case 1: return 2;
                case 2: return 3;
                case 3: return 80;
                case 4: return 95;
                case 5: return 96;
                case 6: return 66;
                case 7: return 61;
                case 8: return 63;
                case 9: return 65;
                case 10:
                case 11:
                case 12: return 82;
                case 13: return 85;
                case 14: return 71;
                case 15: return 73;
                case 16:
                case 17: return 75;
                case 18: return 45;
                case 19: return 66;
                case 20:
                case 29:
                case 30:
                case 31: return 3;
                case 21: return 63;
                case 22: return 65;
                case 23:
                case 24:
                case 25: return 82;
                case 26: return 73;
                case 27:
                case 28: return 75;
                case 53:
                case 54:
                case 55:
                case 56: return 45;
                default: return 3;
            }
        }

        public static WeatherSnapshot ParseXiaomi(CityConfig city, string weatherJson)
        {
            Dictionary<string, object> root = Obj(Ser.DeserializeObject(weatherJson));
            if (root == null) throw new Exception("小米天气数据为空");
            Dictionary<string, object> cur = Child(root, "current");
            if (cur == null) throw new Exception("小米天气数据缺少 current");

            WeatherSnapshot s = new WeatherSnapshot();
            s.source = "xiaomi";
            s.cityName = city.name;
            s.lat = city.lat;
            s.lon = city.lon;
            s.fetchedAt = DateTime.Now;
            s.currentTemp = NumberOf(Child(cur, "temperature"), 0);
            s.feelsLike = NumberOf(Child(cur, "feelsLike"), s.currentTemp);
            s.humidity = (int)Math.Round(NumberOf(Child(cur, "humidity"), 0));
            s.code = XiaomiToWmo(Int(Str(cur.ContainsKey("weather") ? cur["weather"] : null, "0"), 0));
            Dictionary<string, object> wind = Child(cur, "wind");
            s.windDeg = NumberOf(Child(wind, "direction"), 0);
            s.windSpeed = NumberOf(Child(wind, "speed"), 0);

            string pubText = Str(cur.ContainsKey("pubTime") ? cur["pubTime"] : null, "");
            DateTimeOffset? pub = ParseTime(pubText);
            if (pub.HasValue)
            {
                s.currentTime = pub.Value.DateTime.ToString("yyyy-MM-dd HH:mm:ss", CultureInfo.InvariantCulture);
                int hourNow = pub.Value.Hour;
                s.isDay = hourNow >= 6 && hourNow < 18;
            }
            else
            {
                DateTime now = DateTime.Now;
                s.currentTime = now.ToString("yyyy-MM-dd HH:mm:ss", CultureInfo.InvariantCulture);
                s.isDay = now.Hour >= 6 && now.Hour < 18;
            }

            Dictionary<string, object> aqi = Child(root, "aqi");
            if (aqi == null) aqi = Child(cur, "aqi");
            if (aqi != null && aqi.ContainsKey("aqi") && aqi["aqi"] != null)
            {
                int aqiValue;
                if (int.TryParse(Str(aqi["aqi"], ""), NumberStyles.Integer, CultureInfo.InvariantCulture, out aqiValue))
                    s.aqi = aqiValue;
            }

            Dictionary<string, object> hourly = Child(root, "forecastHourly");
            if (hourly != null)
            {
                Dictionary<string, object> ht = Child(hourly, "temperature");
                Dictionary<string, object> hw = Child(hourly, "weather");
                object[] temps = ht != null && ht.ContainsKey("value") ? Arr(ht["value"]) : null;
                object[] codes = hw != null && hw.ContainsKey("value") ? Arr(hw["value"]) : null;
                DateTimeOffset? baseHour = null;
                if (ht != null && ht.ContainsKey("pubTime")) baseHour = ParseTime(Str(ht["pubTime"], ""));
                if (!baseHour.HasValue && hw != null && hw.ContainsKey("pubTime")) baseHour = ParseTime(Str(hw["pubTime"], ""));
                if (!baseHour.HasValue) baseHour = pub;
                DateTime refTime = baseHour.HasValue ? baseHour.Value.DateTime : DateTime.Now;
                DateTime startHour = new DateTime(refTime.Year, refTime.Month, refTime.Day, refTime.Hour, 0, 0);
                DateTime nowHour = pub.HasValue ? pub.Value.DateTime : DateTime.Now;
                nowHour = new DateTime(nowHour.Year, nowHour.Month, nowHour.Day, nowHour.Hour, 0, 0);
                int count = 0;
                if (temps != null) count = temps.Length;
                if (codes != null && (count == 0 || codes.Length < count)) count = codes.Length;
                int idx = 0;
                while (idx < count && startHour.AddHours(idx) < nowHour) idx++;
                if (idx < count && startHour.AddHours(idx) == nowHour)
                {
                    HourPoint p = new HourPoint();
                    p.label = "现在";
                    p.hour = nowHour.Hour;
                    p.temp = Int(temps[idx], 0);
                    p.code = XiaomiToWmo(Int(codes[idx], 0));
                    p.precipProb = 0;
                    p.windSpeed = s.windSpeed;
                    p.night = nowHour.Hour < 6 || nowHour.Hour >= 18;
                    s.hourly.Add(p);
                    idx++;
                }
                else
                {
                    HourPoint p = new HourPoint();
                    p.label = "现在";
                    p.hour = nowHour.Hour;
                    p.temp = (int)Math.Round(s.currentTemp);
                    p.code = s.code;
                    p.precipProb = 0;
                    p.windSpeed = s.windSpeed;
                    p.night = nowHour.Hour < 6 || nowHour.Hour >= 18;
                    s.hourly.Add(p);
                }
                while (s.hourly.Count < 24 && idx < count)
                {
                    DateTime dt = startHour.AddHours(idx);
                    HourPoint p = new HourPoint();
                    p.label = string.Format("{0}时", dt.Hour);
                    p.hour = dt.Hour;
                    p.temp = Int(temps[idx], 0);
                    p.code = XiaomiToWmo(Int(codes[idx], 0));
                    p.precipProb = 0;
                    p.windSpeed = s.windSpeed;
                    p.night = dt.Hour < 6 || dt.Hour >= 18;
                    s.hourly.Add(p);
                    idx++;
                }
            }

            Dictionary<string, object> daily = Child(root, "forecastDaily");
            if (daily != null)
            {
                object[] codes = null;
                object[] tempWraps = null;
                object[] probs = null;
                Dictionary<string, object> dw = Child(daily, "weather");
                if (dw != null && dw.ContainsKey("value")) codes = Arr(dw["value"]);
                Dictionary<string, object> dt = Child(daily, "temperature");
                if (dt != null && dt.ContainsKey("value")) tempWraps = Arr(dt["value"]);
                Dictionary<string, object> dp = Child(daily, "precipitationProbability");
                if (dp != null && dp.ContainsKey("value")) probs = Arr(dp["value"]);
                DateTime baseDate = DateTime.Today;
                if (daily.ContainsKey("pubTime"))
                {
                    DateTimeOffset? dpub = ParseTime(Str(daily["pubTime"], ""));
                    if (dpub.HasValue) baseDate = dpub.Value.Date;
                }
                int count = 0;
                if (codes != null) count = codes.Length;
                if (tempWraps != null && (count == 0 || tempWraps.Length < count)) count = tempWraps.Length;
                for (int i = 0; i < 3 && i < count; i++)
                {
                    Dictionary<string, object> w = Obj(codes[i]);
                    Dictionary<string, object> t = Obj(tempWraps[i]);
                    DayPoint d = new DayPoint();
                    DateTime date = baseDate.AddDays(i);
                    d.dateLabel = string.Format("{0}/{1}", date.Month, date.Day);
                    int diff = (int)(date.Date - DateTime.Today).Days;
                    if (diff == 0) d.weekday = "今天";
                    else if (diff == 1) d.weekday = "明天";
                    else if (diff == 2) d.weekday = "后天";
                    else
                    {
                        string[] names = { "周日", "周一", "周二", "周三", "周四", "周五", "周六" };
                        d.weekday = names[(int)date.DayOfWeek];
                    }
                    d.code = XiaomiToWmo(w != null ? Int(Str(w.ContainsKey("from") ? w["from"] : null, "0"), 0) : 0);
                    d.high = t != null ? Int(Str(t.ContainsKey("from") ? t["from"] : null, "0"), 0) : 0;
                    d.low = t != null ? Int(Str(t.ContainsKey("to") ? t["to"] : null, "0"), 0) : 0;
                    d.precipProb = probs != null && i < probs.Length ? Int(probs[i], 0) : 0;
                    s.daily.Add(d);
                }
            }
            return s;
        }
    }

    public class ButtonHit
    {
        public string id;
        public RectangleF rect;
        public ButtonHit(string i, RectangleF r) { id = i; rect = r; }
    }

    public class Skin
    {
        public string name;
        public Color bgTop;
        public Color bgBottom;
        public Color border;
        public Color primary;
        public Color secondary;
        public Color accent;
        public Color accentText;
        public Color panelBg;
        public Color buttonBg;
        public Color buttonHover;
        public Color shadow;
        public string pattern = "none";
        public Color patternColor;

        public static Color C(int a, int r, int g, int b) { return Color.FromArgb(a, r, g, b); }

        public static Skin[] All()
        {
            return new Skin[]
            {
                new Skin { name = "深色玻璃", bgTop = C(244, 24, 32, 48), bgBottom = C(242, 18, 26, 40), border = C(40, 255, 255, 255), primary = C(255, 255, 255, 255), secondary = C(190, 204, 224, 240), accent = C(255, 112, 178, 255), accentText = C(255, 12, 24, 42), panelBg = C(22, 255, 255, 255), buttonBg = C(26, 255, 255, 255), buttonHover = C(46, 255, 255, 255), shadow = C(48, 0, 0, 0) },
                new Skin { name = "浅色卡片", bgTop = C(248, 252, 254, 255), bgBottom = C(242, 246, 251, 255), border = C(38, 24, 44, 74), primary = C(255, 24, 38, 60), secondary = C(255, 92, 110, 134), accent = C(255, 62, 124, 255), accentText = C(255, 255, 255, 255), panelBg = C(18, 20, 50, 100), buttonBg = C(20, 20, 50, 100), buttonHover = C(38, 20, 50, 100), shadow = C(38, 15, 30, 60) },
                new Skin { name = "暖阳橘", bgTop = C(248, 255, 246, 230), bgBottom = C(248, 252, 232, 208), border = C(48, 196, 124, 40), primary = C(255, 82, 46, 18), secondary = C(255, 140, 100, 64), accent = C(255, 240, 138, 45), accentText = C(255, 255, 255, 255), panelBg = C(26, 240, 138, 45), buttonBg = C(32, 240, 138, 45), buttonHover = C(52, 240, 138, 45), shadow = C(40, 90, 50, 10) },
                new Skin { name = "深海蓝", bgTop = C(244, 16, 46, 90), bgBottom = C(244, 10, 32, 68), border = C(60, 118, 178, 255), primary = C(255, 255, 255, 255), secondary = C(196, 216, 244, 236), accent = C(255, 88, 168, 255), accentText = C(255, 255, 255, 255), panelBg = C(26, 255, 255, 255), buttonBg = C(30, 255, 255, 255), buttonHover = C(52, 255, 255, 255), shadow = C(52, 0, 14, 42) },
                new Skin { name = "极简灰", bgTop = C(244, 242, 244, 248), bgBottom = C(244, 232, 235, 241), border = C(34, 70, 80, 96), primary = C(255, 34, 40, 48), secondary = C(255, 104, 112, 124), accent = C(255, 76, 92, 114), accentText = C(255, 255, 255, 255), panelBg = C(18, 70, 80, 96), buttonBg = C(22, 70, 80, 96), buttonHover = C(40, 70, 80, 96), shadow = C(36, 20, 25, 35) },
                new Skin { name = "赛博霓虹", bgTop = C(248, 16, 10, 40), bgBottom = C(248, 58, 10, 80), border = C(150, 70, 235, 255), primary = C(255, 255, 255, 255), secondary = C(205, 215, 255, 240), accent = C(255, 72, 240, 255), accentText = C(255, 8, 12, 34), panelBg = C(28, 90, 235, 255), buttonBg = C(34, 255, 255, 255), buttonHover = C(56, 120, 235, 255), shadow = C(70, 0, 0, 0), pattern = "grid", patternColor = C(52, 72, 235, 255) },
                new Skin { name = "林境冒险", bgTop = C(246, 12, 42, 34), bgBottom = C(246, 22, 66, 44), border = C(140, 206, 176, 104), primary = C(255, 246, 250, 236), secondary = C(255, 190, 218, 192), accent = C(255, 244, 202, 96), accentText = C(255, 28, 42, 22), panelBg = C(24, 255, 255, 255), buttonBg = C(28, 255, 255, 255), buttonHover = C(48, 255, 255, 255), shadow = C(56, 0, 12, 8), pattern = "orbs", patternColor = C(48, 246, 210, 120) },
                new Skin { name = "精灵乐园", bgTop = C(250, 198, 232, 255), bgBottom = C(250, 255, 244, 210), border = C(200, 255, 255, 255), primary = C(255, 26, 54, 96), secondary = C(255, 76, 102, 140), accent = C(255, 255, 92, 108), accentText = C(255, 255, 255, 255), panelBg = C(120, 255, 255, 255), buttonBg = C(100, 255, 255, 255), buttonHover = C(170, 255, 255, 255), shadow = C(40, 40, 70, 100), pattern = "dots", patternColor = C(120, 255, 255, 255) },
                new Skin { name = "史诗符文", bgTop = C(250, 32, 24, 20), bgBottom = C(250, 62, 36, 18), border = C(145, 214, 166, 84), primary = C(255, 252, 240, 214), secondary = C(255, 206, 174, 128), accent = C(255, 255, 176, 72), accentText = C(255, 38, 20, 8), panelBg = C(22, 255, 200, 120), buttonBg = C(26, 255, 220, 160), buttonHover = C(48, 255, 200, 120), shadow = C(66, 0, 0, 0), pattern = "runes", patternColor = C(58, 255, 190, 90) },
                new Skin { name = "粉彩少女", bgTop = C(250, 255, 226, 242), bgBottom = C(250, 238, 226, 255), border = C(190, 255, 255, 255), primary = C(255, 92, 52, 94), secondary = C(255, 138, 102, 148), accent = C(255, 255, 100, 170), accentText = C(255, 255, 255, 255), panelBg = C(126, 255, 255, 255), buttonBg = C(110, 255, 255, 255), buttonHover = C(180, 255, 255, 255), shadow = C(42, 100, 60, 110), pattern = "bubbles", patternColor = C(100, 255, 170, 220) },
                new Skin { name = "国风青瓷", bgTop = C(250, 247, 242, 228), bgBottom = C(250, 226, 236, 224), border = C(110, 120, 152, 132), primary = C(255, 42, 46, 40), secondary = C(255, 104, 110, 96), accent = C(255, 60, 128, 108), accentText = C(255, 255, 255, 255), panelBg = C(22, 60, 110, 92), buttonBg = C(22, 60, 110, 92), buttonHover = C(44, 60, 110, 92), shadow = C(42, 40, 60, 40), pattern = "ink", patternColor = C(60, 70, 104, 90) }
            };
        }
    }

    public class WebClientEx : WebClient
    {
        public int TimeoutMs = 15000;

        protected override WebRequest GetWebRequest(Uri address)
        {
            WebRequest req = base.GetWebRequest(address);
            req.Timeout = TimeoutMs;
            HttpWebRequest http = req as HttpWebRequest;
            if (http != null)
            {
                http.ReadWriteTimeout = TimeoutMs;
                http.CachePolicy = new HttpRequestCachePolicy(HttpRequestCacheLevel.NoCacheNoStore);
            }
            return req;
        }
    }

    public partial class WidgetForm : Form
    {
        // 版本号统一来自仓库根目录 VERSION，由 build.ps1 生成 AssemblyVersion.g.cs 注入，避免多处手改不同步。
        private static readonly string AppVersion = typeof(WidgetForm).Assembly.GetName().Version.ToString(3);
        private const string ReleasesApiUrl = "https://api.github.com/repos/fuermos/qingyu-weather/releases?per_page=30";
        private const float LW = 440f;
        private const float LH = 312f;
        private const float CW = 432f;
        private const float CH = 304f;

        private const int WM_NCHITTEST = 0x0084;
        private const int HWND_BOTTOM = 1;
        private const int HWND_TOPMOST = -1;
        private const int HWND_NOTOPMOST = -2;
        private const uint SWP_NOSIZE = 0x0001;
        private const uint SWP_NOMOVE = 0x0002;
        private const uint SWP_NOACTIVATE = 0x0010;
        private const int WS_EX_LAYERED = 0x00080000;
        private const int WS_EX_TOOLWINDOW = 0x00000080;
        private const int WS_EX_NOACTIVATE = 0x08000000;
        private const byte AC_SRC_OVER = 0;
        private const byte AC_SRC_ALPHA = 1;
        private const int ULW_ALPHA = 2;

        [StructLayout(LayoutKind.Sequential)]
        private struct POINT { public int X; public int Y; public POINT(int x, int y) { X = x; Y = y; } }

        [StructLayout(LayoutKind.Sequential)]
        private struct SIZE { public int cx; public int cy; public SIZE(int x, int y) { cx = x; cy = y; } }

        [StructLayout(LayoutKind.Sequential, Pack = 1)]
        private struct BLENDFUNCTION
        {
            public byte BlendOp;
            public byte BlendFlags;
            public byte SourceConstantAlpha;
            public byte AlphaFormat;
        }

        [DllImport("user32.dll", SetLastError = true)]
        private static extern bool UpdateLayeredWindow(IntPtr hwnd, IntPtr hdcDst, IntPtr pptDst, ref SIZE psize,
            IntPtr hdcSrc, ref POINT pptSrc, int crKey, ref BLENDFUNCTION pblend, int dwFlags);

        [DllImport("user32.dll", SetLastError = true)]
        private static extern bool SetWindowPos(IntPtr hWnd, int hWndInsertAfter, int x, int y, int cx, int cy, uint flags);

        [DllImport("user32.dll")]
        private static extern IntPtr GetDC(IntPtr hWnd);

        [DllImport("user32.dll")]
        private static extern int ReleaseDC(IntPtr hWnd, IntPtr hDC);

        [DllImport("gdi32.dll")]
        private static extern IntPtr CreateCompatibleDC(IntPtr hDC);

        [DllImport("gdi32.dll")]
        private static extern bool DeleteDC(IntPtr hdc);

        [DllImport("gdi32.dll")]
        private static extern IntPtr SelectObject(IntPtr hDC, IntPtr hObject);

        [DllImport("gdi32.dll")]
        private static extern bool DeleteObject(IntPtr hObject);

        [DllImport("user32.dll")]
        private static extern bool SetProcessDPIAware();

        private readonly string configDir;
        private readonly string configPath;
        private readonly string cacheDir;
        private readonly JavaScriptSerializer serializer = new JavaScriptSerializer();
        private readonly Skin[] skins = Skin.All();
        private readonly float[] sizeScales = new float[] { 0.9f, 1.0f, 1.15f, 1.35f, 1.6f };
        private readonly string[] sizeNames = new string[] { "小", "标准", "大", "特大", "超大" };
        private readonly string[] fontNames = new string[] { "系统默认", "思源黑体", "霞鹜文楷" };

        private AppConfig config;
        private volatile WeatherSnapshot snapshot;
        private bool loading;
        private bool locating;
        private string errorMessage;
        private int requestSerial;
        private string hoverId = "";
        private string pressedId = "";
        private bool dragging;
        private Point dragOffset;
        private Point dragStartMouse;
        private int dragStartLeft;
        private int dragStartTop;
        private bool movedDuringDrag;

        private float dpiScale = 1f;
        private int pixelW = 440;
        private int pixelH = 296;
        private float angle = 0f;
        private readonly List<ButtonHit> buttons = new List<ButtonHit>();

        private System.Windows.Forms.Timer refreshTimer;
        private System.Windows.Forms.Timer animTimer;
        private System.Windows.Forms.Timer toastTimer;
        private DateTime toastUntil = DateTime.MinValue;
        private string toastText = "";
        private ContextMenuStrip menu;
        private NotifyIcon tray;
        private Icon trayIconObj;
        private Bitmap trayBitmap;
        private bool checkingUpdate;
        private System.Windows.Forms.Timer updateTimer;
        private System.Windows.Forms.Timer alarmTimer;
        private DateTime nextWeatherAlarmAt = DateTime.MinValue;
        private DateTime weatherAlarmPreparedFor = DateTime.MinValue;
        private int alarmRunSerial;
        private string exitReason = "正常退出";

        private PrivateFontCollection pfcNoto;
        private PrivateFontCollection pfcWenKai;
        private readonly List<IntPtr> fontMemory = new List<IntPtr>();
        private FontFamily systemFamily;
        private FontFamily notoFamily;
        private FontFamily wenkaiFamily;

        private static readonly Color ColorRain = Color.FromArgb(255, 112, 186, 255);
        private static readonly Color ColorSnow = Color.FromArgb(255, 226, 242, 255);
        private static readonly Color ColorSun = Color.FromArgb(255, 255, 196, 74);
        private static readonly Color ColorMoon = Color.FromArgb(255, 244, 240, 214);
        private static readonly Color ColorBolt = Color.FromArgb(255, 255, 210, 74);

        public WidgetForm()
        {
            configDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "QingyuWeatherDesktop");
            configPath = Path.Combine(configDir, "config.json");
            cacheDir = Path.Combine(configDir, "cache");
            Directory.CreateDirectory(configDir);
            Directory.CreateDirectory(cacheDir);

            FormBorderStyle = FormBorderStyle.None;
            ShowInTaskbar = false;
            StartPosition = FormStartPosition.Manual;
            Text = "晴屿天气桌面组件";
            AutoScaleMode = AutoScaleMode.None;
            DoubleBuffered = true;
            SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer, true);
            AllowDrop = false;

            try
            {
                using (Graphics g = Graphics.FromHwnd(IntPtr.Zero))
                {
                    dpiScale = Math.Max(1f, g.DpiX / 96f);
                }
            }
            catch { dpiScale = 1f; }

            LoadConfig();
            Text = Loc.T("晴屿天气桌面组件");
            LoadEmbeddedFonts();
            RuntimeLog.Info("配置", "已加载配置：当前城市=" + CurrentCity.name +
                "，城市数=" + config.cities.Count +
                "，皮肤=" + skins[config.skinIndex].name +
                "，字体=" + fontNames[config.fontIndex] +
                "，字号=" + sizeNames[config.sizeIndex] +
                "，透明度=" + config.opacity + "%" +
                "，启动自动定位=" + config.autoLocate +
                "，刷新间隔=" + config.refreshMinutes + " 分钟" +
                "，开机自启=" + IsStartupEnabled() +
                "，计步端口=" + config.stepPort +
                "，天气闹钟=" + (config.weatherAlarmEnabled ? (AlarmRepeatLabel(config.weatherAlarmRepeat) + " " + config.weatherAlarmTime) : "关闭"));
            // 必须先构建菜单再创建托盘图标，否则 tray.ContextMenuStrip 会绑定到 null，
            // 导致托盘图标右键没有菜单（也就看不到“退出”）。
            BuildMenu();
            BuildTrayIcon();
            LoadCachedWeather();

            refreshTimer = new System.Windows.Forms.Timer();
            refreshTimer.Interval = Math.Max(5, config.refreshMinutes) * 60 * 1000;
            refreshTimer.Tick += delegate { RefreshWeather(false); };
            refreshTimer.Start();

            animTimer = new System.Windows.Forms.Timer();
            animTimer.Interval = 90;
            animTimer.Tick += delegate
            {
                angle = (angle + 24f) % 360f;
                UpdateLayered();
            };

            updateTimer = new System.Windows.Forms.Timer();
            updateTimer.Interval = 6000;
            updateTimer.Tick += delegate
            {
                updateTimer.Stop();
                if (config.lastUpdateCheck != DateTime.Now.ToString("yyyy-MM-dd")) CheckForUpdate(false);
            };
            updateTimer.Start();

            alarmTimer = new System.Windows.Forms.Timer();
            alarmTimer.Interval = 1000;
            alarmTimer.Tick += delegate { CheckWeatherAlarm(); };
            alarmTimer.Start();
            SyncWeatherAlarmSchedule();

            toastTimer = new System.Windows.Forms.Timer();
            toastTimer.Interval = 2300;
            toastTimer.Tick += delegate { toastTimer.Stop(); UpdateLayered(); };

            MouseDown += OnWidgetMouseDown;
            MouseMove += OnWidgetMouseMove;
            MouseUp += OnWidgetMouseUp;
            MouseLeave += delegate { if (hoverId != "") { hoverId = ""; Cursor = Cursors.Default; UpdateLayered(); } };
            FormClosing += delegate
            {
                SaveConfig();
                RuntimeLog.Info("退出", "程序关闭：" + exitReason + "，当前城市=" + CurrentCity.name);
                animTimer.Stop();
                refreshTimer.Stop();
                if (toastTimer != null) toastTimer.Stop();
                if (updateTimer != null) updateTimer.Stop();
                if (alarmTimer != null) alarmTimer.Stop();
                StopStepListener();
                if (tray != null) { tray.Visible = false; tray.Dispose(); }
            };
        }

        protected override CreateParams CreateParams
        {
            get
            {
                CreateParams cp = base.CreateParams;
                cp.ExStyle |= WS_EX_LAYERED | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE;
                return cp;
            }
        }

        protected override void OnPaintBackground(PaintEventArgs e) { }
        protected override void OnPaint(PaintEventArgs e) { }

        protected override void OnShown(EventArgs e)
        {
            base.OnShown(e);
            ApplyZOrder();
            UpdateLayered();
            RuntimeLog.Info("界面", "组件已显示：位置=" + Left + "," + Top +
                "，DPI缩放=" + dpiScale.ToString("0.##", CultureInfo.InvariantCulture) +
                "，字号=" + sizeNames[config.sizeIndex] + "（" + SizePercent(config.sizeIndex) + "%）" +
                "，屏幕=" + pixelW + "x" + pixelH);
            RefreshWeather(false);
            if (config.autoLocate) LocateCurrentCity(false);
        }

        // ---------------- config / cache ----------------

        private void LoadConfig()
        {
            try
            {
                if (File.Exists(configPath))
                {
                    config = serializer.Deserialize<AppConfig>(File.ReadAllText(configPath, Encoding.UTF8));
                }
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("配置", "读取 config.json 失败，已使用默认配置", ex);
                config = null;
            }
            if (config == null) config = new AppConfig();
            if (config.cities == null || config.cities.Count == 0)
            {
                config.cities = new List<CityConfig>();
                config.cities.Add(new CityConfig("长沙", 28.23, 112.94));
                config.cities.Add(new CityConfig("北京", 39.90, 116.40));
                config.cities.Add(new CityConfig("上海", 31.23, 121.47));
                config.cities.Add(new CityConfig("广州", 23.13, 113.26));
                config.cities.Add(new CityConfig("深圳", 22.54, 114.06));
                config.cities.Add(new CityConfig("成都", 30.57, 104.07));
                config.cities.Add(new CityConfig("杭州", 30.27, 120.15));
                config.cities.Add(new CityConfig("武汉", 30.59, 114.31));
            }
            if (config.cityIndex < 0 || config.cityIndex >= config.cities.Count) config.cityIndex = 0;
            if (config.skinIndex < 0 || config.skinIndex >= skins.Length) config.skinIndex = 0;
            if (config.fontIndex < 0 || config.fontIndex >= fontNames.Length) config.fontIndex = 0;
            if (config.sizeIndex < 0 || config.sizeIndex >= sizeScales.Length) config.sizeIndex = 1;
            if (config.refreshMinutes != 30 && config.refreshMinutes != 60 && config.refreshMinutes != 120)
                config.refreshMinutes = 30;
            // 迁移旧配置：此前开启过「窗口置顶」的用户统一改为固定在桌面层，不再遮挡其他窗口。
            config.alwaysOnTop = false;
            config.opacity = Math.Max(30, Math.Min(100, (config.opacity / 10) * 10));
            config.dataSource = NormalizeDataSource(config.dataSource);
            config.weatherAlarmTime = NormalizeAlarmTime(config.weatherAlarmTime);
            config.weatherAlarmRepeat = NormalizeAlarmRepeat(config.weatherAlarmRepeat);
            if (config.weatherAlarmLastFired == null) config.weatherAlarmLastFired = "";
            config.language = Loc.Normalize(config.language);
            if (config.stepPort < 1024 || config.stepPort > 65535) config.stepPort = 8765;
            if (config.stepCount < 0) config.stepCount = -1;
            if (config.stepDate == null) config.stepDate = "";
            if (config.stepSource == null) config.stepSource = "";
            Loc.SetLanguage(config.language);
        }

        private static string NormalizeDataSource(string value)
        {
            return value == "xiaomi" ? "xiaomi" : "open_meteo";
        }

        private static string NormalizeAlarmRepeat(string value)
        {
            if (value == "weekdays" || value == "weekend") return value;
            return "daily";
        }

        private static string AlarmRepeatLabel(string value)
        {
            if (value == "weekdays") return "工作日";
            if (value == "weekend") return "周末";
            return "每天";
        }

        private static string NormalizeAlarmTime(string value)
        {
            int hour;
            int minute;
            if (TryParseAlarmTime(value, out hour, out minute))
                return hour.ToString("00", CultureInfo.InvariantCulture) + ":" + minute.ToString("00", CultureInfo.InvariantCulture);
            return "07:00";
        }

        private static bool TryParseAlarmTime(string value, out int hour, out int minute)
        {
            hour = 0;
            minute = 0;
            string text = (value ?? "").Trim().Replace('：', ':');
            string[] parts = text.Split(':');
            if (parts.Length != 2) return false;
            if (!int.TryParse(parts[0], NumberStyles.Integer, CultureInfo.InvariantCulture, out hour)) return false;
            if (!int.TryParse(parts[1], NumberStyles.Integer, CultureInfo.InvariantCulture, out minute)) return false;
            return hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59;
        }

        private static string DataSourceLabel(string value)
        {
            return NormalizeDataSource(value) == "xiaomi" ? "小米天气" : "Open-Meteo";
        }

        private void SwitchDataSource(string id)
        {
            string next = NormalizeDataSource(id);
            if (config.dataSource == next) return;
            config.dataSource = next;
            SaveConfig();
            RuntimeLog.Info("设置", "切换天气数据源：" + DataSourceLabel(next));
            requestSerial++;
            loading = false;
            errorMessage = null;
            snapshot = null;
            LoadCachedWeather();
            RefreshWeather(true);
        }

        private void SaveConfig()
        {
            try
            {
                File.WriteAllText(configPath, serializer.Serialize(config), Encoding.UTF8);
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("配置", "保存 config.json 失败", ex);
            }
        }

        private CityConfig CurrentCity
        {
            get
            {
                if (config.cities.Count == 0) config.cities.Add(new CityConfig());
                if (config.cityIndex < 0 || config.cityIndex >= config.cities.Count) config.cityIndex = 0;
                return config.cities[config.cityIndex];
            }
        }

        private string CachePath(CityConfig city)
        {
            string key = string.Format(CultureInfo.InvariantCulture, "{0:0.####},{1:0.####}", city.lat, city.lon);
            using (MD5 md5 = MD5.Create())
            {
                byte[] hash = md5.ComputeHash(Encoding.UTF8.GetBytes(key));
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < hash.Length; i++) sb.Append(hash[i].ToString("x2"));
                return Path.Combine(cacheDir, "cache_" + sb.ToString() + ".json");
            }
        }

        private void LoadCachedWeather()
        {
            CityConfig city = CurrentCity;
            try
            {
                string path = CachePath(city);
                if (!File.Exists(path))
                {
                    RuntimeLog.Info("缓存", "未找到 " + city.name + " 的天气缓存");
                    return;
                }
                CacheFile c = serializer.Deserialize<CacheFile>(File.ReadAllText(path, Encoding.UTF8));
                if (c == null || string.IsNullOrEmpty(c.weatherJson))
                {
                    RuntimeLog.Warn("缓存", "天气缓存内容为空：" + city.name);
                    return;
                }
                string cacheSource = string.IsNullOrEmpty(c.source) ? "open_meteo" : NormalizeDataSource(c.source);
                string currentSource = NormalizeDataSource(config.dataSource);
                if (cacheSource != currentSource)
                {
                    snapshot = null;
                    RuntimeLog.Info("缓存", "忽略其他天气源的缓存：" + city.name + "（缓存=" + DataSourceLabel(cacheSource) + "，当前=" + DataSourceLabel(currentSource) + "）");
                    return;
                }
                snapshot = WeatherParser.Parse(city, c.weatherJson, c.airJson, cacheSource);
                snapshot.fetchedAt = new DateTime(c.savedAt, DateTimeKind.Local);
                snapshot.cityName = city.name;
                RuntimeLog.Info("缓存", "已载入 " + city.name + " 的天气缓存，保存时间=" +
                    snapshot.fetchedAt.ToString("yyyy-MM-dd HH:mm"));
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("缓存", "读取天气缓存失败：" + city.name, ex);
                snapshot = null;
            }
        }

        private void SaveCache(CityConfig city, string weatherJson, string airJson, DateTime fetchedAt, string source)
        {
            try
            {
                CacheFile c = new CacheFile();
                c.cityName = city.name;
                c.lat = city.lat;
                c.lon = city.lon;
                c.weatherJson = weatherJson;
                c.airJson = airJson;
                c.savedAt = fetchedAt.Ticks;
                c.source = NormalizeDataSource(source);
                File.WriteAllText(CachePath(city), serializer.Serialize(c), Encoding.UTF8);
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("缓存", "保存天气缓存失败：" + city.name, ex);
            }
        }

        // ---------------- fonts ----------------

        private void LoadEmbeddedFonts()
        {
            try { systemFamily = new FontFamily("Microsoft YaHei UI"); }
            catch
            {
                try { systemFamily = new FontFamily("Microsoft YaHei"); }
                catch { systemFamily = FontFamily.GenericSansSerif; }
            }
            try
            {
                pfcNoto = new PrivateFontCollection();
                if (AddEmbeddedFont(pfcNoto, "NotoSansSC.otf") && pfcNoto.Families.Length > 0)
                    notoFamily = pfcNoto.Families[0];
                else
                    RuntimeLog.Warn("字体", "思源黑体未加载成功，将回退系统字体");
            }
            catch (Exception ex)
            {
                notoFamily = null;
                RuntimeLog.Warn("字体", "加载思源黑体失败，将回退系统字体", ex);
            }
            try
            {
                pfcWenKai = new PrivateFontCollection();
                if (AddEmbeddedFont(pfcWenKai, "LXGWWenKai.ttf") && pfcWenKai.Families.Length > 0)
                    wenkaiFamily = pfcWenKai.Families[0];
                else
                    RuntimeLog.Warn("字体", "霞鹜文楷未加载成功，将回退系统字体");
            }
            catch (Exception ex)
            {
                wenkaiFamily = null;
                RuntimeLog.Warn("字体", "加载霞鹜文楷失败，将回退系统字体", ex);
            }
        }

        private bool AddEmbeddedFont(PrivateFontCollection pfc, string resourceName)
        {
            using (Stream s = typeof(WidgetForm).Assembly.GetManifestResourceStream(resourceName))
            {
                if (s == null)
                {
                    RuntimeLog.Warn("字体", "缺少内嵌字体资源：" + resourceName);
                    return false;
                }
                byte[] data = new byte[s.Length];
                int offset = 0;
                while (offset < data.Length)
                {
                    int n = s.Read(data, offset, data.Length - offset);
                    if (n <= 0) break;
                    offset += n;
                }
                IntPtr ptr = Marshal.AllocHGlobal(data.Length);
                Marshal.Copy(data, 0, ptr, data.Length);
                fontMemory.Add(ptr);
                pfc.AddMemoryFont(ptr, data.Length);
                return true;
            }
        }

        private FontFamily ActiveFamily
        {
            get
            {
                if (config.fontIndex == 1 && notoFamily != null) return notoFamily;
                if (config.fontIndex == 2 && wenkaiFamily != null) return wenkaiFamily;
                return systemFamily ?? FontFamily.GenericSansSerif;
            }
        }

        // ---------------- tray / menu ----------------

        private void BuildTrayIcon()
        {
            try
            {
                trayBitmap = new Bitmap(32, 32, PixelFormat.Format32bppArgb);
                using (Graphics g = Graphics.FromImage(trayBitmap))
                {
                    g.SmoothingMode = SmoothingMode.AntiAlias;
                    using (GraphicsPath path = RoundedRect(new RectangleF(1, 1, 30, 30), 8f))
                    using (SolidBrush bg = new SolidBrush(Color.FromArgb(255, 64, 132, 255)))
                        g.FillPath(bg, path);
                    using (SolidBrush sun = new SolidBrush(Color.FromArgb(255, 255, 205, 82)))
                        g.FillEllipse(sun, 16, 6, 11, 11);
                    using (SolidBrush cloud = new SolidBrush(Color.White))
                    {
                        g.FillEllipse(cloud, 5, 14, 13, 13);
                        g.FillEllipse(cloud, 11, 10, 16, 16);
                        g.FillEllipse(cloud, 17, 15, 11, 11);
                        g.FillRectangle(cloud, 10, 18, 16, 8);
                    }
                }
                IntPtr hIcon = trayBitmap.GetHicon();
                trayIconObj = Icon.FromHandle(hIcon);
                tray = new NotifyIcon();
                tray.Icon = trayIconObj;
                tray.Text = Loc.T("晴屿天气桌面组件");
                tray.Visible = true;
                if (menu != null) tray.ContextMenuStrip = menu;
                tray.DoubleClick += delegate { ShowWidget(); };
            }
            catch (Exception ex)
            {
                RuntimeLog.Error("托盘", "创建托盘图标失败", ex);
            }
        }

        private void ShowWidget()
        {
            if (!Visible) Show();
            ApplyZOrder();
            UpdateLayered();
        }

        private void BuildMenu()
        {
            menu = new ContextMenuStrip();
            menu.Opening += delegate { RebuildMenuItems(); };
            menu.Closed += delegate { ApplyZOrder(); };
            RebuildMenuItems();
        }

        private void RebuildMenuItems()
        {
            menu.Items.Clear();
            menu.Items.Add("刷新天气", null, delegate { RefreshWeather(true); });
            if (Visible)
                menu.Items.Add("隐藏到托盘", null, delegate { Hide(); });
            else
                menu.Items.Add("显示组件", null, delegate { ShowWidget(); });

            ToolStripMenuItem cityMenu = new ToolStripMenuItem("切换城市");
            PopulateCityMenu(cityMenu.DropDownItems);
            menu.Items.Add(cityMenu);

            ToolStripMenuItem sourceMenu = new ToolStripMenuItem("天气数据源");
            string currentSource = NormalizeDataSource(config.dataSource);
            ToolStripMenuItem openMeteoItem = new ToolStripMenuItem("Open-Meteo（推荐，开放许可）");
            openMeteoItem.Checked = currentSource == "open_meteo";
            openMeteoItem.Click += delegate { SwitchDataSource("open_meteo"); };
            sourceMenu.DropDownItems.Add(openMeteoItem);
            ToolStripMenuItem xiaomiItem = new ToolStripMenuItem("小米天气（非官方接口，个人自用）");
            xiaomiItem.Checked = currentSource == "xiaomi";
            xiaomiItem.Click += delegate { SwitchDataSource("xiaomi"); };
            sourceMenu.DropDownItems.Add(xiaomiItem);
            menu.Items.Add(sourceMenu);

            ToolStripMenuItem alarmMenu = new ToolStripMenuItem(config.weatherAlarmEnabled
                ? "天气闹钟（" + AlarmRepeatLabel(config.weatherAlarmRepeat) + " " + config.weatherAlarmTime + "）"
                : "天气闹钟（未开启）");
            ToolStripMenuItem alarmToggle = new ToolStripMenuItem("开启天气闹钟");
            alarmToggle.Checked = config.weatherAlarmEnabled;
            alarmToggle.Click += delegate { SetWeatherAlarmEnabled(!config.weatherAlarmEnabled); };
            alarmMenu.DropDownItems.Add(alarmToggle);
            alarmMenu.DropDownItems.Add("设置时间…（当前 " + config.weatherAlarmTime + "）", null, delegate
            {
                if (IsHandleCreated && !IsDisposed) BeginInvoke((Action)SetWeatherAlarmTimeDialog);
            });
            ToolStripMenuItem alarmRepeatMenu = new ToolStripMenuItem("重复");
            string[] repeatValues = new string[] { "daily", "weekdays", "weekend" };
            for (int i = 0; i < repeatValues.Length; i++)
            {
                string repeatValue = repeatValues[i];
                ToolStripMenuItem repeatItem = new ToolStripMenuItem(AlarmRepeatLabel(repeatValue));
                repeatItem.Checked = NormalizeAlarmRepeat(config.weatherAlarmRepeat) == repeatValue;
                repeatItem.Click += delegate { SetWeatherAlarmRepeat(repeatValue); };
                alarmRepeatMenu.DropDownItems.Add(repeatItem);
            }
            alarmMenu.DropDownItems.Add(alarmRepeatMenu);
            alarmMenu.DropDownItems.Add(new ToolStripSeparator());

            string currentEngine = VoiceTts.NormalizeEngine(config.ttsEngine);
            ToolStripMenuItem voiceEngineMenu = new ToolStripMenuItem("语音引擎（当前：" + VoiceTts.EngineSummaryZh(currentEngine, config.ttsVoice, config.ttsMiliVoice) + "）");
            ToolStripMenuItem systemVoiceItem = new ToolStripMenuItem("系统语音（离线）");
            systemVoiceItem.Checked = currentEngine == VoiceTts.EngineSystem;
            systemVoiceItem.Click += delegate { SetVoiceChoice(VoiceTts.EngineSystem, null, null); };
            voiceEngineMenu.DropDownItems.Add(systemVoiceItem);
            voiceEngineMenu.DropDownItems.Add(new ToolStripSeparator());
            for (int i = 0; i < VoiceTts.MiliVoices.Length; i++)
            {
                VoiceTts.VoiceOption option = VoiceTts.MiliVoices[i];
                ToolStripMenuItem item = new ToolStripMenuItem("内置精修（离线）· " + option.Label);
                item.Checked = currentEngine == VoiceTts.EngineMili && VoiceTts.NormalizeMiliVoice(config.ttsMiliVoice) == option.Id;
                string voiceId = option.Id;
                item.Click += delegate { SetVoiceChoice(VoiceTts.EngineMili, null, voiceId); };
                voiceEngineMenu.DropDownItems.Add(item);
            }
            voiceEngineMenu.DropDownItems.Add(new ToolStripSeparator());
            for (int i = 0; i < EdgeTtsOptions.Voices.Length; i++)
            {
                EdgeVoiceOption option = EdgeTtsOptions.Voices[i];
                ToolStripMenuItem item = new ToolStripMenuItem("Edge 在线音色 · " + option.Label);
                item.Checked = currentEngine == VoiceTts.EngineEdge && VoiceTts.NormalizeEdgeVoice(config.ttsVoice) == option.Id;
                string voiceId = option.Id;
                item.Click += delegate { SetVoiceChoice(VoiceTts.EngineEdge, voiceId, null); };
                voiceEngineMenu.DropDownItems.Add(item);
            }
            alarmMenu.DropDownItems.Add(voiceEngineMenu);

            alarmMenu.DropDownItems.Add(new ToolStripSeparator());
            alarmMenu.DropDownItems.Add("试听天气播报（刷新当前城市）", null, delegate
            {
                if (IsHandleCreated && !IsDisposed) BeginInvoke((Action)PreviewWeatherAlarm);
            });
            ToolStripMenuItem alarmHint = new ToolStripMenuItem("需保持程序运行（可隐藏到托盘）");
            alarmHint.Enabled = false;
            alarmMenu.DropDownItems.Add(alarmHint);
            ToolStripMenuItem voiceHint = new ToolStripMenuItem("Edge 在线需联网；内置精修与系统语音可离线使用");
            voiceHint.Enabled = false;
            alarmMenu.DropDownItems.Add(voiceHint);
            menu.Items.Add(alarmMenu);

            string stepSummary = HasTodaySteps()
                ? (Loc.IsEnglish ? config.stepCount + " steps" : config.stepCount + " 步")
                : Loc.T("未同步");
            ToolStripMenuItem stepMenu = new ToolStripMenuItem("计步同步（" + stepSummary + "）");
            ToolStripMenuItem stepAddr = new ToolStripMenuItem("推送地址：" + StepPushUrl());
            stepAddr.Enabled = false;
            stepMenu.DropDownItems.Add(stepAddr);
            ToolStripMenuItem stepStatus = new ToolStripMenuItem(StepDetailLine());
            stepStatus.Enabled = false;
            stepMenu.DropDownItems.Add(stepStatus);
            stepMenu.DropDownItems.Add("复制推送地址", null, delegate
            {
                try
                {
                    Clipboard.SetText(StepPushUrl());
                    ShowToast("已复制计步推送地址", 2500);
                }
                catch { }
            });
            ToolStripMenuItem stepHint = new ToolStripMenuItem("接口：POST /steps，JSON {\"steps\":1234,\"source\":\"phone\"}");
            stepHint.Enabled = false;
            stepMenu.DropDownItems.Add(stepHint);
            menu.Items.Add(stepMenu);

            ToolStripMenuItem skinMenu = new ToolStripMenuItem("主题皮肤");
            for (int i = 0; i < skins.Length; i++)
            {
                int idx = i;
                ToolStripMenuItem item = new ToolStripMenuItem(skins[i].name);
                item.Checked = idx == config.skinIndex;
                item.Click += delegate { ApplySkin(idx); };
                skinMenu.DropDownItems.Add(item);
            }
            menu.Items.Add(skinMenu);

            ToolStripMenuItem fontMenu = new ToolStripMenuItem("字体");
            for (int i = 0; i < fontNames.Length; i++)
            {
                int idx = i;
                ToolStripMenuItem item = new ToolStripMenuItem(fontNames[i]);
                item.Checked = idx == config.fontIndex;
                item.Click += delegate
                {
                    config.fontIndex = idx;
                    SaveConfig();
                    RuntimeLog.Info("设置", "切换字体：" + fontNames[idx]);
                    UpdateLayered();
                };
                fontMenu.DropDownItems.Add(item);
            }
            menu.Items.Add(fontMenu);

            ToolStripMenuItem sizeMenu = new ToolStripMenuItem("字体大小");
            for (int i = 0; i < sizeNames.Length; i++)
            {
                int idx = i;
                ToolStripMenuItem item = new ToolStripMenuItem(sizeNames[i] + "（" + SizePercent(i) + "%）");
                item.Checked = idx == config.sizeIndex;
                item.Click += delegate { SetSizeIndex(idx); };
                sizeMenu.DropDownItems.Add(item);
            }
            menu.Items.Add(sizeMenu);

            ToolStripMenuItem intervalMenu = new ToolStripMenuItem("刷新间隔");
            int[] mins = new int[] { 30, 60, 120 };
            string[] labels = new string[] { "每 30 分钟", "每 1 小时", "每 2 小时" };
            for (int i = 0; i < mins.Length; i++)
            {
                int m = mins[i];
                ToolStripMenuItem item = new ToolStripMenuItem(labels[i]);
                item.Checked = config.refreshMinutes == m;
                item.Click += delegate
                {
                    config.refreshMinutes = m;
                    refreshTimer.Interval = m * 60 * 1000;
                    SaveConfig();
                    RuntimeLog.Info("设置", "刷新间隔：" + m + " 分钟");
                };
                intervalMenu.DropDownItems.Add(item);
            }
            menu.Items.Add(intervalMenu);

            menu.Items.Add(new ToolStripSeparator());

            ToolStripMenuItem desktopPinItem = new ToolStripMenuItem("固定在桌面（不遮挡其他窗口）");
            desktopPinItem.Checked = true;
            desktopPinItem.Enabled = false;
            menu.Items.Add(desktopPinItem);

            ToolStripMenuItem opacityMenu = new ToolStripMenuItem("窗口透明度");
            int[] opacityValues = new int[] { 100, 90, 80, 70, 60, 50, 40, 30 };
            for (int i = 0; i < opacityValues.Length; i++)
            {
                int value = opacityValues[i];
                ToolStripMenuItem item = new ToolStripMenuItem(value + "%");
                item.Checked = config.opacity == value;
                item.Click += delegate
                {
                    config.opacity = value;
                    SaveConfig();
                    RuntimeLog.Info("设置", "窗口透明度：" + value + "%");
                    UpdateLayered();
                };
                opacityMenu.DropDownItems.Add(item);
            }
            menu.Items.Add(opacityMenu);

            bool startup = IsStartupEnabled();
            ToolStripMenuItem startupItem = new ToolStripMenuItem("开机自动启动");
            startupItem.Checked = startup;
            startupItem.Click += delegate { SetStartup(!IsStartupEnabled()); };
            menu.Items.Add(startupItem);

            ToolStripMenuItem updateItem = new ToolStripMenuItem("检查更新（当前 v" + AppVersion + "）");
            updateItem.Click += delegate { CheckForUpdate(true); };
            menu.Items.Add(updateItem);

            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add("查看运行日志（runtime.log）", null, delegate { OpenRuntimeLog(); });
            menu.Items.Add("开源许可与数据来源", null, delegate
            {
                Loc.Show(
                    Loc.LicenseText(),
                    "关于晴屿天气桌面组件",
                    MessageBoxButtons.OK,
                    MessageBoxIcon.Information);
            });
            ToolStripMenuItem languageMenu = new ToolStripMenuItem("语言 / Language");
            ToolStripMenuItem zhItem = new ToolStripMenuItem("简体中文");
            zhItem.Checked = Loc.Language == "zh";
            zhItem.Click += delegate { ApplyLanguage("zh"); };
            languageMenu.DropDownItems.Add(zhItem);
            ToolStripMenuItem enItem = new ToolStripMenuItem("English");
            enItem.Checked = Loc.Language == "en";
            enItem.Click += delegate { ApplyLanguage("en"); };
            languageMenu.DropDownItems.Add(enItem);
            menu.Items.Add(languageMenu);

            menu.Items.Add("退出", null, delegate
            {
                exitReason = "托盘菜单退出";
                RuntimeLog.Info("退出", "用户从托盘菜单选择退出");
                SaveConfig();
                if (tray != null) tray.Visible = false;
                Application.Exit();
            });
            Loc.ApplyMenu(menu.Items);
        }

        private void ApplyLanguage(string id)
        {
            string next = Loc.Normalize(id);
            if (config.language == next) return;
            config.language = next;
            Loc.SetLanguage(next);
            SaveConfig();
            RuntimeLog.Info("设置", "切换界面语言：" + next);
            Text = Loc.T("晴屿天气桌面组件");
            if (tray != null) tray.Text = Text;
            RebuildMenuItems();
            UpdateLayered();
        }

        private void OpenRuntimeLog()
        {
            try
            {
                RuntimeLog.Info("日志", "用户打开运行日志");
                if (!File.Exists(RuntimeLog.FilePath))
                    RuntimeLog.Info("日志", "运行日志已创建");
                System.Diagnostics.ProcessStartInfo psi = new System.Diagnostics.ProcessStartInfo();
                psi.FileName = "notepad.exe";
                psi.Arguments = "\"" + RuntimeLog.FilePath + "\"";
                psi.UseShellExecute = false;
                System.Diagnostics.Process.Start(psi);
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("日志", "用记事本打开运行日志失败，改为打开日志目录", ex);
                try
                {
                    System.Diagnostics.Process.Start("explorer.exe", "\"" + RuntimeLog.DirectoryPath + "\"");
                }
                catch (Exception ex2)
                {
                    RuntimeLog.Error("日志", "打开日志目录失败", ex2);
                    Loc.Show("打开运行日志失败：" + ex.Message + "\n日志路径：" + RuntimeLog.FilePath,
                        "晴屿天气", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                }
            }
        }

        private void PopulateCityMenu(ToolStripItemCollection items)
        {
            ToolStripMenuItem locateItem = new ToolStripMenuItem(locating ? "正在定位…" : "自动定位当前位置");
            locateItem.Enabled = !locating;
            locateItem.Click += delegate { LocateCurrentCity(true); };
            items.Add(locateItem);
            ToolStripMenuItem autoLocateItem = new ToolStripMenuItem("启动时自动定位");
            autoLocateItem.Checked = config.autoLocate;
            autoLocateItem.Click += delegate
            {
                config.autoLocate = !config.autoLocate;
                SaveConfig();
                RuntimeLog.Info("设置", "启动时自动定位：" + (config.autoLocate ? "开启" : "关闭"));
            };
            items.Add(autoLocateItem);
            items.Add(new ToolStripSeparator());
            for (int i = 0; i < config.cities.Count; i++)
            {
                int idx = i;
                ToolStripMenuItem item = new ToolStripMenuItem(config.cities[i].name);
                item.Checked = idx == config.cityIndex;
                item.Click += delegate { SwitchCity(idx); };
                items.Add(item);
            }
            items.Add(new ToolStripSeparator());
            items.Add(new ToolStripMenuItem("添加城市…", null, delegate
            {
                // 先让下拉菜单的点击事件返回并完成关闭，再打开模态输入框，
                // 避免菜单关闭流程与模态弹窗争夺消息循环导致 ObjectDisposedException。
                if (IsHandleCreated && !IsDisposed) BeginInvoke((Action)AddCityDialog);
            }));
        }

        private void ShowCityDropdown()
        {
            ContextMenuStrip popup = new ContextMenuStrip();
            PopulateCityMenu(popup.Items);
            popup.Closed += delegate
            {
                // 不能在 Closed 中同步 Dispose：此时 ToolStripManager 仍在处理点击/关闭，
                // 会访问已释放的 ContextMenuStrip 并抛出 ObjectDisposedException。
                // 延迟 300ms 再释放，确保菜单关闭流程与点击回调全部退出。
                System.Windows.Forms.Timer cleanup = new System.Windows.Forms.Timer();
                cleanup.Interval = 300;
                cleanup.Tick += delegate
                {
                    cleanup.Stop();
                    cleanup.Dispose();
                    try { popup.Dispose(); } catch { }
                    ApplyZOrder();
                };
                cleanup.Start();
            };
            float s = TotalScale;
            Point origin = PointToScreen(new Point((int)(18 * s), (int)(44 * s)));
            Rectangle wa = Screen.FromControl(this).WorkingArea;
            int px = Math.Max(wa.Left + 4, Math.Min(origin.X, wa.Right - 180));
            popup.Show(new Point(px, origin.Y), ToolStripDropDownDirection.BelowRight);
        }

        private void ApplySkin(int idx)
        {
            if (idx < 0 || idx >= skins.Length) return;
            config.skinIndex = idx;
            SaveConfig();
            RuntimeLog.Info("设置", "切换主题皮肤：" + skins[idx].name);
            ShowToast("主题已切换：" + skins[idx].name, 2300);
            UpdateLayered();
        }

        private int SizePercent(int idx)
        {
            idx = Math.Max(0, Math.Min(sizeScales.Length - 1, idx));
            return (int)Math.Round(sizeScales[idx] * 100f);
        }

        private void SetSizeIndex(int idx)
        {
            config.sizeIndex = Math.Max(0, Math.Min(sizeScales.Length - 1, idx));
            SaveConfig();
            string label = sizeNames[config.sizeIndex] + "（" + SizePercent(config.sizeIndex) + "%）";
            RuntimeLog.Info("设置", "切换字体大小：" + label);
            ClampAndUpdateSize(false);
            // 字号按钮为无边框自绘，没有系统 tooltip；切换后在状态行短暂提示当前档位与百分比，
            // 避免用户点了 Aa 只看到卡片变化却不确定是否生效。
            ShowToast("字号：" + sizeNames[config.sizeIndex] + " " + SizePercent(config.sizeIndex) + "%", 2200);
        }

        // ---------------- weather alarm ----------------

        private static bool AlarmRepeatMatches(string repeat, DayOfWeek day)
        {
            if (repeat == "weekdays") return day != DayOfWeek.Saturday && day != DayOfWeek.Sunday;
            if (repeat == "weekend") return day == DayOfWeek.Saturday || day == DayOfWeek.Sunday;
            return true;
        }

        private static string AlarmKey(DateTime time)
        {
            return time.ToString("yyyy-MM-dd HH:mm", CultureInfo.InvariantCulture);
        }

        private DateTime ComputeNextWeatherAlarm(DateTime now)
        {
            int hour;
            int minute;
            if (!TryParseAlarmTime(config.weatherAlarmTime, out hour, out minute))
            {
                hour = 7;
                minute = 0;
            }
            DateTime baseTime = now.Date.AddHours(hour).AddMinutes(minute);
            for (int i = 0; i <= 8; i++)
            {
                DateTime candidate = baseTime.AddDays(i);
                if (candidate <= now) continue;
                if (!AlarmRepeatMatches(NormalizeAlarmRepeat(config.weatherAlarmRepeat), candidate.DayOfWeek)) continue;
                if (AlarmKey(candidate) == (config.weatherAlarmLastFired ?? "")) continue;
                return candidate;
            }
            return now.Date.AddDays(1).AddHours(hour).AddMinutes(minute);
        }

        private void SyncWeatherAlarmSchedule()
        {
            weatherAlarmPreparedFor = DateTime.MinValue;
            if (!config.weatherAlarmEnabled)
            {
                nextWeatherAlarmAt = DateTime.MinValue;
                return;
            }
            nextWeatherAlarmAt = ComputeNextWeatherAlarm(DateTime.Now);
            RuntimeLog.Info("闹钟", "下一次天气闹钟：" + AlarmKey(nextWeatherAlarmAt) +
                "（" + AlarmRepeatLabel(config.weatherAlarmRepeat) + " " + config.weatherAlarmTime + "；提前 1 分钟刷新数据）");
        }

        private void SetWeatherAlarmEnabled(bool enabled)
        {
            config.weatherAlarmEnabled = enabled;
            if (enabled) config.weatherAlarmLastFired = "";
            SaveConfig();
            SyncWeatherAlarmSchedule();
            RuntimeLog.Info("设置", "天气闹钟：" + (enabled ? "开启（" + AlarmRepeatLabel(config.weatherAlarmRepeat) + " " + config.weatherAlarmTime + "）" : "关闭"));
            ShowToast(enabled ? "天气闹钟：" + AlarmRepeatLabel(config.weatherAlarmRepeat) + " " + config.weatherAlarmTime : "天气闹钟已关闭", 2600);
        }

        private void SetWeatherAlarmRepeat(string repeat)
        {
            string next = NormalizeAlarmRepeat(repeat);
            if (NormalizeAlarmRepeat(config.weatherAlarmRepeat) == next) return;
            config.weatherAlarmRepeat = next;
            config.weatherAlarmLastFired = "";
            SaveConfig();
            SyncWeatherAlarmSchedule();
            RuntimeLog.Info("设置", "天气闹钟重复：" + AlarmRepeatLabel(next));
            ShowToast("天气闹钟重复：" + AlarmRepeatLabel(next), 2200);
        }

        private void SetWeatherAlarmTimeDialog()
        {
            string input = Interaction.InputBox(Loc.T("请输入闹钟时间（24 小时制，例如 06:20）："), Loc.T("天气闹钟时间"), config.weatherAlarmTime, -1, -1);
            if (input == null) return;
            int hour;
            int minute;
            if (!TryParseAlarmTime(input, out hour, out minute))
            {
                Loc.Show("时间格式不正确，请输入 00:00 到 23:59 之间的 24 小时制时间，例如 06:20。",
                    "天气闹钟", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                return;
            }
            string next = hour.ToString("00", CultureInfo.InvariantCulture) + ":" + minute.ToString("00", CultureInfo.InvariantCulture);
            if (next == config.weatherAlarmTime) return;
            config.weatherAlarmTime = next;
            config.weatherAlarmLastFired = "";
            SaveConfig();
            SyncWeatherAlarmSchedule();
            RuntimeLog.Info("设置", "天气闹钟时间：" + next);
            ShowToast("天气闹钟时间：" + next, 2400);
        }

        private void CheckWeatherAlarm()
        {
            if (!config.weatherAlarmEnabled) return;
            DateTime now = DateTime.Now;
            if (nextWeatherAlarmAt == DateTime.MinValue)
            {
                SyncWeatherAlarmSchedule();
                return;
            }
            // 系统时间被大幅调整（向前/向后）时重新计算，避免旧目标长期不触发或误触发。
            if (nextWeatherAlarmAt > now.AddDays(9) || nextWeatherAlarmAt < now.AddDays(-2))
            {
                SyncWeatherAlarmSchedule();
                return;
            }
            // 提前 1 分钟刷新当前城市，到点直接用已更新的数据播报，不在播报前等待网络。
            DateTime target = nextWeatherAlarmAt;
            DateTime preAt = target.AddMinutes(-1);
            if (now >= preAt && now < target)
            {
                if (weatherAlarmPreparedFor != target)
                {
                    weatherAlarmPreparedFor = target;
                    RuntimeLog.Info("闹钟", "提前 1 分钟刷新天气数据：" + AlarmKey(target));
                    try
                    {
                        RefreshWeather(false, delegate
                        {
                            RuntimeLog.Info("闹钟", "闹钟前刷新结束（目标 " + AlarmKey(target) + "），到点将直接播报");
                        });
                    }
                    catch (Exception ex)
                    {
                        RuntimeLog.Warn("闹钟", "闹钟前刷新启动失败，到点将使用现有缓存播报", ex);
                    }
                }
                return;
            }
            if (now < target) return;
            TimeSpan late = now - target;
            if (late > TimeSpan.FromMinutes(15))
            {
                RuntimeLog.Warn("闹钟", "已错过天气闹钟 " + AlarmKey(target) + "（延迟 " + (int)late.TotalMinutes + " 分钟），不补播");
                nextWeatherAlarmAt = ComputeNextWeatherAlarm(now);
                return;
            }
            config.weatherAlarmLastFired = AlarmKey(target);
            SaveConfig();
            nextWeatherAlarmAt = ComputeNextWeatherAlarm(now);
            weatherAlarmPreparedFor = DateTime.MinValue;
            RuntimeLog.Info("闹钟", "天气闹钟触发：" + AlarmKey(target) + "，实际=" + now.ToString("HH:mm:ss") +
                "，延迟=" + (int)Math.Max(0, late.TotalSeconds) + " 秒");
            RunWeatherAlarm(false);
        }

        private void SetVoiceChoice(string engine, string edgeVoice, string miliVoice)
        {
            string normalized = VoiceTts.NormalizeEngine(engine);
            if (edgeVoice != null) config.ttsVoice = VoiceTts.NormalizeEdgeVoice(edgeVoice);
            if (miliVoice != null) config.ttsMiliVoice = VoiceTts.NormalizeMiliVoice(miliVoice);
            config.ttsEngine = normalized;
            SaveConfig();
            string summary = VoiceTts.EngineSummaryZh(normalized, config.ttsVoice, config.ttsMiliVoice);
            RuntimeLog.Info("设置", "语音引擎：" + summary);
            ShowToast("语音引擎：" + summary, 2600);
        }

        private void PreviewWeatherAlarm()
        {
            RuntimeLog.Info("闹钟", "用户试听天气播报");
            RunWeatherAlarm(true);
        }

        private void RunWeatherAlarm(bool preview)
        {
            int serial = ++alarmRunSerial;
            string fallbackCity = CurrentCity.name;
            bool refreshStillRunning = !preview && loading;
            ManualResetEventSlim refreshDone = null;
            if (preview)
            {
                // 试听是用户主动操作，允许先刷新再播报；正式闹钟到点直接使用提前 1 分钟刷新好的数据。
                refreshDone = new ManualResetEventSlim(false);
                ManualResetEventSlim previewDone = refreshDone;
                Action onFinished = delegate { try { previewDone.Set(); } catch { } };
                try
                {
                    RefreshWeather(false, onFinished);
                }
                catch
                {
                    try { previewDone.Set(); } catch { }
                }
            }
            ThreadPool.QueueUserWorkItem(delegate
            {
                if (preview && refreshDone != null)
                {
                    bool refreshed = false;
                    try { refreshed = refreshDone.Wait(12000); } catch { }
                    if (!refreshed) RuntimeLog.Warn("闹钟", "试听前刷新天气超过 12 秒，使用现有数据播报");
                }
                else if (refreshStillRunning)
                {
                    RuntimeLog.Warn("闹钟", "到点前天气刷新尚未完成，直接用现有缓存准时播报，不等待网络");
                }
                WeatherSnapshot snap = snapshot;
                string cityName = (snap != null && !string.IsNullOrEmpty(snap.cityName)) ? snap.cityName : fallbackCity;
                string text = BuildWeatherAlarmText(snap, cityName, DateTime.Now);
                if (preview) text = Loc.T("你好，这是晴屿天气的语音播报试听。") + text;
                if (serial != alarmRunSerial) return;
                SafeInvoke(delegate
                {
                    if (serial != alarmRunSerial) return;
                    string balloon = text.Length > 240 ? text.Substring(0, 238) + "…" : text;
                    try
                    {
                        if (tray != null)
                            tray.ShowBalloonTip(10000, Loc.T("晴屿天气 · 天气闹钟"), balloon, ToolTipIcon.Info);
                    }
                    catch { }
                    RuntimeLog.Info("闹钟", "播报文本：" + text);
                });
                SpeakWeatherAlarmText(text, preview);
            });
        }

        private static string AlarmGreeting(int hour)
        {
            if (hour >= 5 && hour <= 8) return "早上好";
            if (hour >= 9 && hour <= 11) return "上午好";
            if (hour >= 12 && hour <= 13) return "中午好";
            if (hour >= 14 && hour <= 17) return "下午好";
            if (hour >= 18 && hour <= 22) return "晚上好";
            return "夜深了";
        }

        private static string BuildWeatherAlarmText(WeatherSnapshot snap, string cityName, DateTime now)
        {
            if (Loc.IsEnglish) return BuildWeatherAlarmTextEnglish(snap, cityName, now);
            StringBuilder sb = new StringBuilder();
            sb.Append(AlarmGreeting(now.Hour)).Append("，");
            if (snap == null)
            {
                sb.Append("暂时没有最新的天气数据，请打开晴屿天气查看。");
                return sb.ToString();
            }
            sb.Append(cityName).Append("今天").Append(WmoWeather.Text(snap.code));
            DayPoint today = (snap.daily != null && snap.daily.Count > 0) ? snap.daily[0] : null;
            int current = (int)Math.Round(snap.currentTemp);
            if (today != null)
            {
                sb.Append("，气温").Append(today.low).Append("到").Append(today.high).Append("度");
                sb.Append("，当前").Append(current).Append("度");
                int maxProb = today.precipProb;
                if (snap.hourly != null)
                {
                    for (int i = 0; i < snap.hourly.Count; i++)
                    {
                        if (snap.hourly[i].precipProb > maxProb) maxProb = snap.hourly[i].precipProb;
                    }
                }
                if (maxProb >= 50) sb.Append("，降水概率约").Append(maxProb).Append("%，出门记得带伞");
            }
            else
            {
                sb.Append("，当前气温").Append(current).Append("度");
                if (snap.humidity > 0) sb.Append("，湿度").Append(snap.humidity).Append("%");
            }
            sb.Append("。祝你今天顺利。");
            return sb.ToString();
        }

        private static string BuildWeatherAlarmTextEnglish(WeatherSnapshot snap, string cityName, DateTime now)
        {
            int hour = now.Hour;
            string greeting = hour >= 5 && hour <= 11 ? "Good morning" : (hour >= 12 && hour <= 17 ? "Good afternoon" : (hour >= 18 && hour <= 22 ? "Good evening" : "Late night"));
            StringBuilder sb = new StringBuilder();
            sb.Append(greeting).Append(". ");
            if (snap == null)
            {
                sb.Append("No fresh weather data yet. Please open Qingyu Weather to check.");
                return sb.ToString();
            }
            sb.Append(cityName).Append(" today: ").Append(Loc.T(WmoWeather.Text(snap.code)));
            DayPoint today = (snap.daily != null && snap.daily.Count > 0) ? snap.daily[0] : null;
            int current = (int)Math.Round(snap.currentTemp);
            if (today != null)
            {
                sb.Append(", low ").Append(today.low).Append(" to high ").Append(today.high).Append(" degrees");
                sb.Append(", now ").Append(current).Append(" degrees");
                int maxProb = today.precipProb;
                if (snap.hourly != null)
                {
                    for (int i = 0; i < snap.hourly.Count; i++)
                    {
                        if (snap.hourly[i].precipProb > maxProb) maxProb = snap.hourly[i].precipProb;
                    }
                }
                if (maxProb >= 50) sb.Append(". Rain chance about ").Append(maxProb).Append(" percent, remember an umbrella");
            }
            else
            {
                sb.Append(", currently ").Append(current).Append(" degrees");
                if (snap.humidity > 0) sb.Append(", humidity ").Append(snap.humidity).Append("%");
            }
            sb.Append(". Have a great day.");
            return sb.ToString();
        }

        private static string FindInstalledVoice(System.Speech.Synthesis.SpeechSynthesizer synth, string prefix)
        {
            try
            {
                foreach (System.Speech.Synthesis.InstalledVoice voice in synth.GetInstalledVoices())
                {
                    if (!voice.Enabled) continue;
                    string culture = voice.VoiceInfo.Culture != null ? voice.VoiceInfo.Culture.Name : "";
                    if (culture.StartsWith(prefix, StringComparison.OrdinalIgnoreCase)) return voice.VoiceInfo.Name;
                }
            }
            catch { }
            return null;
        }

        private void SpeakWeatherAlarmText(string text, bool preview)
        {
            string engine = VoiceTts.NormalizeEngine(config.ttsEngine);
            if (engine == VoiceTts.EngineMili)
            {
                string miliVoice = VoiceTts.NormalizeMiliVoice(config.ttsMiliVoice);
                try
                {
                    RuntimeLog.Info("闹钟", "使用内置精修语音（" + VoiceTts.MiliVoiceLabel(miliVoice) + "）合成播报");
                    VoiceTts.SpeakMili(text, miliVoice);
                    RuntimeLog.Info("闹钟", (preview ? "试听" : "天气闹钟") + "语音播报完成（内置精修）");
                    return;
                }
                catch (Exception ex)
                {
                    RuntimeLog.Warn("闹钟", "内置精修语音不可用，回退系统 TTS", ex);
                }
            }
            else if (engine == VoiceTts.EngineEdge)
            {
                try
                {
                    string actualVoice = EdgeTtsOptions.VoiceForLanguage(config.ttsVoice, Loc.IsEnglish);
                    RuntimeLog.Info("闹钟", "使用 Edge 在线语音（" + actualVoice + "）合成播报");
                    VoiceTts.SpeakEdge(text, config.ttsVoice, Loc.IsEnglish);
                    RuntimeLog.Info("闹钟", (preview ? "试听" : "天气闹钟") + "语音播报完成（Edge 在线）");
                    return;
                }
                catch (Exception ex)
                {
                    RuntimeLog.Warn("闹钟", "Edge 在线语音不可用，回退系统 TTS", ex);
                }
            }
            try
            {
                using (System.Speech.Synthesis.SpeechSynthesizer synth = new System.Speech.Synthesis.SpeechSynthesizer())
                {
                    string voice = FindInstalledVoice(synth, Loc.IsEnglish ? "en" : "zh");
                    if (!string.IsNullOrEmpty(voice))
                    {
                        try { synth.SelectVoice(voice); } catch { }
                    }
                    synth.Rate = 0;
                    synth.Volume = 100;
                    synth.SetOutputToDefaultAudioDevice();
                    synth.Speak(text);
                }
                RuntimeLog.Info("闹钟", (preview ? "试听" : "天气闹钟") + "语音播报完成（系统语音）");
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("闹钟", "系统 TTS 不可用，改用提示音鸣响 6 秒", ex);
                PlayAlarmFallbackSound();
            }
        }

        private static void PlayAlarmFallbackSound()
        {
            try
            {
                DateTime until = DateTime.UtcNow.AddSeconds(6);
                while (DateTime.UtcNow < until)
                {
                    System.Media.SystemSounds.Exclamation.Play();
                    Thread.Sleep(750);
                }
            }
            catch { }
        }

        // ---------------- actions ----------------

        private void SwitchCity(int idx, bool manualSelection = true)
        {
            if (idx < 0 || idx >= config.cities.Count) return;
            requestSerial++;
            loading = false;
            animTimer.Stop();
            errorMessage = null;
            config.cityIndex = idx;
            // 用户手动选城后关闭启动自动定位，避免下次启动又被不准确的 IP 结果覆盖。
            if (manualSelection) config.autoLocate = false;
            SaveConfig();
            RuntimeLog.Info("城市", "切换城市：" + CurrentCity.name + (manualSelection ? "（手动）" : "（自动）"));
            snapshot = null;
            LoadCachedWeather();
            UpdateLayered();
            RefreshWeather(false);
        }

        // 保留用于兼容旧快捷键调用；城市标题点击已改为下拉菜单。
        private void CycleCity()
        {
            if (config.cities.Count <= 1) return;
            SwitchCity((config.cityIndex + 1) % config.cities.Count);
        }

        private void AddCityDialog()
        {
            string query = Interaction.InputBox(Loc.T("输入城市 / 区县名（例如：宁乡、长沙、北京、上海）："), Loc.T("添加城市（支持全国城市与区县）"), "", -1, -1);
            if (query == null) return;
            query = query.Trim();
            if (query.Length == 0) return;
            RuntimeLog.Info("城市", "开始搜索城市：" + query);
            int serial = ++requestSerial;
            ThreadPool.QueueUserWorkItem(delegate
            {
                try
                {
                    string name;
                    double lat, lon;
                    if (!TrySearchCity(query, out name, out lat, out lon))
                    {
                        RuntimeLog.Warn("城市", "未找到城市：" + query);
                        throw new Exception("没有找到该城市，请换个名称试试（支持中文城市 / 区县名或拼音）");
                    }
                    RuntimeLog.Info("城市", "搜索成功：" + query + " -> " + name);
                    SafeInvoke(delegate
                    {
                        if (serial != requestSerial) return;
                        int existing = -1;
                        for (int i = 0; i < config.cities.Count; i++)
                        {
                            CityConfig c = config.cities[i];
                            if (c.name == name || (Math.Abs(c.lat - lat) < 0.25 && Math.Abs(c.lon - lon) < 0.25))
                            {
                                existing = i;
                                break;
                            }
                        }
                        if (existing >= 0)
                        {
                            RuntimeLog.Info("城市", "城市已在列表中：" + name + "，直接切换");
                            SwitchCity(existing);
                        }
                        else
                        {
                            config.cities.Add(new CityConfig(name, lat, lon));
                            int idx = config.cities.Count - 1;
                            RuntimeLog.Info("城市", "已添加城市：" + name);
                            SwitchCity(idx);
                        }
                    });
                }
                catch (Exception ex)
                {
                    RuntimeLog.Warn("城市", "添加城市失败：" + query, ex);
                    SafeInvoke(delegate
                    {
                        Loc.Show("添加城市失败：" + ex.Message, "晴屿天气", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                    });
                }
            });
        }

        private void ShowToast(string text, int durationMs)
        {
            if (IsDisposed || !IsHandleCreated || toastTimer == null) return;
            toastText = Loc.T(text ?? "");
            if (toastText == "") return;
            toastUntil = DateTime.Now.AddMilliseconds(durationMs);
            toastTimer.Stop();
            toastTimer.Interval = Math.Max(800, durationMs);
            toastTimer.Start();
            UpdateLayered();
        }

        private void LocateCurrentCity(bool userInitiated)
        {
            if (locating) return;
            locating = true;
            RuntimeLog.Info("定位", "开始定位：" + (userInitiated ? "手动触发" : "启动自动定位"));
            if (userInitiated) ShowToast("正在定位…", 6000);
            ThreadPool.QueueUserWorkItem(delegate
            {
                try
                {
                    RunLocateCurrentCity(userInitiated);
                }
                catch (Exception ex)
                {
                    try { Program.AppendCrashLog("定位线程异常", ex); } catch { }
                    SafeInvoke(delegate
                    {
                        locating = false;
                        if (userInitiated)
                            Loc.Show("自动定位失败：" + ex.Message + "\n已保留当前城市；请检查网络或直接在「添加城市…」中手动添加。",
                                "晴屿天气", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                    });
                }
            });
        }

        private void RunLocateCurrentCity(bool userInitiated)
        {
            string name = "";
            double lat = 0;
            double lon = 0;
            string source = "";
            string error = null;
            double slat, slon;
            string systemError;
            if (TryGetSystemLocation(out slat, out slon, out systemError))
            {
                lat = slat;
                lon = slon;
                source = "系统定位";
                name = ReverseGeocodeCity(lat, lon);
                if (string.IsNullOrEmpty(name)) name = "当前位置";
                RuntimeLog.Info("定位", "系统定位成功，城市结果=" + name);
            }
            else
            {
                RuntimeLog.Warn("定位", "系统定位不可用：" + (string.IsNullOrEmpty(systemError) ? "未知原因" : systemError) + "，尝试 IP 定位");
                string ipName;
                double ilat, ilon;
                string ipError;
                if (TryLocateByIp(out ipName, out ilat, out ilon, out ipError))
                {
                    name = ipName;
                    lat = ilat;
                    lon = ilon;
                    source = "IP 定位";
                    RuntimeLog.Info("定位", "IP 定位成功，城市结果=" + name);
                }
                else
                {
                    error = string.IsNullOrEmpty(systemError) ? ipError : (string.IsNullOrEmpty(ipError) ? systemError : systemError + "；" + ipError);
                    RuntimeLog.Warn("定位", "定位失败：" + (error ?? "未知原因"));
                }
            }

            SafeInvoke(delegate
            {
                locating = false;
                if (!string.IsNullOrEmpty(error))
                {
                    if (userInitiated)
                        Loc.Show("自动定位失败：" + error + "\n请检查网络；也可在 Windows 设置 → 隐私 → 位置中允许桌面应用访问位置，或手动选择城市。",
                            "晴屿天气", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                    return;
                }
                int existing = -1;
                for (int i = 0; i < config.cities.Count; i++)
                {
                    CityConfig c = config.cities[i];
                    if (c.name == name ||
                        (Math.Abs(c.lat - lat) < 0.25 && Math.Abs(c.lon - lon) < 0.25))
                    {
                        existing = i;
                        break;
                    }
                }
                if (existing >= 0)
                {
                    CityConfig found = config.cities[existing];
                    if (found.name != name && name != "" && name != "当前位置")
                    {
                        found.name = name;
                        SaveConfig();
                    }
                    bool switched = false;
                    if (existing != config.cityIndex)
                    {
                        SwitchCity(existing, false);
                        switched = true;
                    }
                    else if (!loading && snapshot == null)
                    {
                        LoadCachedWeather();
                        if (!loading) RefreshWeather(false);
                    }
                    if (switched || userInitiated)
                        ShowToast("已定位到 " + found.name + (userInitiated ? "（" + source + "）" : ""), 2800);
                    RuntimeLog.Info("定位", "定位结果匹配已有城市：" + found.name + "，来源=" + source);
                }
                else
                {
                    config.cities.Add(new CityConfig(name, lat, lon));
                    int idx = config.cities.Count - 1;
                    RuntimeLog.Info("定位", "已添加并切换到定位城市：" + name + "，来源=" + source);
                    SwitchCity(idx, false);
                    ShowToast("已定位到 " + name + (userInitiated ? "（" + source + "）" : ""), 2800);
                }
            });
        }

        private bool TryGetSystemLocation(out double lat, out double lon, out string error)
        {
            lat = 0;
            lon = 0;
            error = null;
#if SYSTEM_LOCATION
            try
            {
                // 不调用 RequestAccessAsync：部分桌面环境会等待系统授权弹窗而长期不返回；
                // 直接请求位置，未授权时 GetGeopositionAsync 会立即返回 Error，由外部回退 IP 定位。
                Geolocator loc = new Geolocator();
                try { loc.DesiredAccuracyInMeters = 3000; } catch { }
                IAsyncOperation<Geoposition> op = loc.GetGeopositionAsync(TimeSpan.FromMinutes(2), TimeSpan.FromSeconds(8));
                int waited = 0;
                while (op.Status == AsyncStatus.Started && waited < 12000)
                {
                    Thread.Sleep(100);
                    waited += 100;
                }
                if (op.Status != AsyncStatus.Completed)
                {
                    try { op.Cancel(); } catch { }
                    error = op.Status == AsyncStatus.Started ? "系统定位超时" : "系统定位不可用或未授权";
                    return false;
                }
                Geoposition pos = op.GetResults();
                lat = pos.Coordinate.Point.Position.Latitude;
                lon = pos.Coordinate.Point.Position.Longitude;
                if (double.IsNaN(lat) || double.IsNaN(lon) || (lat == 0 && lon == 0))
                {
                    error = "系统定位结果无效";
                    return false;
                }
                return true;
            }
            catch (Exception ex)
            {
                error = ex.Message;
                return false;
            }
#else
            error = "当前构建未启用系统定位";
            return false;
#endif
        }

        private string ReverseGeocodeCity(double lat, double lon)
        {
            try
            {
                string url = "https://photon.komoot.io/reverse?lon=" +
                    lon.ToString("0.######", CultureInfo.InvariantCulture) + "&lat=" +
                    lat.ToString("0.######", CultureInfo.InvariantCulture) + "&limit=3";
                string json = DownloadString(url);
                Dictionary<string, object> root = serializer.DeserializeObject(json) as Dictionary<string, object>;
                object[] features = root != null && root.ContainsKey("features") ? root["features"] as object[] : null;
                if (features == null) return "";
                for (int i = 0; i < features.Length; i++)
                {
                    Dictionary<string, object> f = features[i] as Dictionary<string, object>;
                    Dictionary<string, object> props = f != null && f.ContainsKey("properties") ? f["properties"] as Dictionary<string, object> : null;
                    if (props == null) continue;
                    string name = CleanCityName(GetJsonString(props, "city"));
                    if (name == "") name = CleanCityName(GetJsonString(props, "county"));
                    if (name == "") name = CleanCityName(GetJsonString(props, "district"));
                    if (name != "") return name;
                }
                return "";
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("定位", "逆地理编码失败，将使用“当前位置”", ex);
                return "";
            }
        }

        private bool TrySearchCity(string query, out string name, out double lat, out double lon)
        {
            name = "";
            lat = 0;
            lon = 0;
            if (TrySearchCityPhoton(query, out name, out lat, out lon)) return true;
            return TrySearchCityOpenMeteo(query, out name, out lat, out lon);
        }

        private bool TrySearchCityPhoton(string query, out string name, out double lat, out double lon)
        {
            name = "";
            lat = 0;
            lon = 0;
            try
            {
                string url = "https://photon.komoot.io/api/?q=" + Uri.EscapeDataString(query) +
                    "&limit=15&osm_tag=place";
                string json = DownloadString(url);
                Dictionary<string, object> root = serializer.DeserializeObject(json) as Dictionary<string, object>;
                object[] features = root != null && root.ContainsKey("features") ? root["features"] as object[] : null;
                if (features == null || features.Length == 0) return false;
                double bestScore = -1;
                for (int i = 0; i < features.Length; i++)
                {
                    Dictionary<string, object> f = features[i] as Dictionary<string, object>;
                    if (f == null) continue;
                    Dictionary<string, object> props = f.ContainsKey("properties") ? f["properties"] as Dictionary<string, object> : null;
                    Dictionary<string, object> geom = f.ContainsKey("geometry") ? f["geometry"] as Dictionary<string, object> : null;
                    if (props == null || geom == null) continue;
                    string rawName = GetJsonString(props, "name");
                    if (rawName == "") continue;
                    string osmValue = GetJsonString(props, "osm_value").ToLowerInvariant();
                    double score = PhotonPlaceScore(rawName, query, osmValue, i);
                    if (score < 0) continue;
                    object[] coords = geom.ContainsKey("coordinates") ? geom["coordinates"] as object[] : null;
                    if (coords == null || coords.Length < 2) continue;
                    double flon = Convert.ToDouble(coords[0], CultureInfo.InvariantCulture);
                    double flat = Convert.ToDouble(coords[1], CultureInfo.InvariantCulture);
                    if (double.IsNaN(flon) || double.IsNaN(flat)) continue;
                    if (score > bestScore)
                    {
                        bestScore = score;
                        name = CleanCityName(rawName);
                        lat = flat;
                        lon = flon;
                    }
                }
                return bestScore >= 0 && name != "";
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("城市", "Photon 城市搜索异常：" + query, ex);
                return false;
            }
        }

        private static double PhotonPlaceScore(string rawName, string query, string osmValue, int index)
        {
            double baseScore;
            switch (osmValue)
            {
                case "city": baseScore = 90; break;
                case "county": baseScore = 80; break;
                case "district": baseScore = 70; break;
                case "town": baseScore = 55; break;
                case "village": baseScore = 35; break;
                case "suburb":
                case "quarter":
                case "neighbourhood":
                case "locality": baseScore = 25; break;
                case "hamlet": baseScore = 20; break;
                case "province":
                case "state":
                case "region":
                case "country":
                case "continent":
                case "island":
                case "islet":
                case "archipelago":
                case "sea":
                case "ocean": return -1;
                default: baseScore = 15; break;
            }
            string q = (query ?? "").Trim();
            string n = (rawName ?? "").Trim();
            if (n == q) baseScore += 40;
            else if (n == q + "市" || n == q + "区") baseScore += 35;
            else if (n.StartsWith(q, StringComparison.Ordinal)) baseScore += 10;
            baseScore += Math.Max(0, 15 - index) * 0.1;
            return baseScore;
        }

        private bool TrySearchCityOpenMeteo(string query, out string name, out double lat, out double lon)
        {
            name = "";
            lat = 0;
            lon = 0;
            try
            {
                string url = "https://geocoding-api.open-meteo.com/v1/search?name=" +
                    Uri.EscapeDataString(query) + "&count=1&language=zh&format=json";
                string json = DownloadString(url);
                Dictionary<string, object> root = serializer.DeserializeObject(json) as Dictionary<string, object>;
                object[] results = root != null && root.ContainsKey("results") ? root["results"] as object[] : null;
                if (results == null || results.Length == 0) return false;
                Dictionary<string, object> first = results[0] as Dictionary<string, object>;
                if (first == null) return false;
                name = CleanCityName(first.ContainsKey("name") ? Convert.ToString(first["name"]) : query);
                lat = Convert.ToDouble(first["latitude"], CultureInfo.InvariantCulture);
                lon = Convert.ToDouble(first["longitude"], CultureInfo.InvariantCulture);
                return name != "";
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("城市", "Open-Meteo 城市搜索兜底异常：" + query, ex);
                return false;
            }
        }

        private bool TryLocateByIp(out string name, out double lat, out double lon, out string error)
        {
            name = "";
            lat = 0;
            lon = 0;
            error = null;
            // 1) 国内 IP 库优先，通常比海外 IP 库更贴近国内城市
            try
            {
                string json = DownloadString("https://whois.pconline.com.cn/ipJson.jsp?json=true", Encoding.GetEncoding("GB18030"));
                Dictionary<string, object> root = serializer.DeserializeObject(json) as Dictionary<string, object>;
                string city = CleanCityName(GetJsonString(root, "city"));
                double gla, glo;
                if (city != "" && TryGeocodeCity(city, out gla, out glo))
                {
                    name = city;
                    lat = gla;
                    lon = glo;
                    return true;
                }
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("定位", "IP 库 pconline 定位失败", ex);
            }
            // 2) 备用中文 IP 库
            try
            {
                string json = DownloadString("https://api.vore.top/api/IPdata");
                Dictionary<string, object> root = serializer.DeserializeObject(json) as Dictionary<string, object>;
                Dictionary<string, object> ipdata = root != null && root.ContainsKey("ipdata") ? root["ipdata"] as Dictionary<string, object> : null;
                string city = CleanCityName(GetJsonString(ipdata, "info2"));
                double gla, glo;
                if (city != "" && TryGeocodeCity(city, out gla, out glo))
                {
                    name = city;
                    lat = gla;
                    lon = glo;
                    return true;
                }
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("定位", "IP 库 vore.top 定位失败", ex);
            }
            // 3) 海外 IP 库兜底（直接返回经纬度）
            try
            {
                string json = DownloadString("https://ipwho.is/?lang=zh-CN");
                Dictionary<string, object> root = serializer.DeserializeObject(json) as Dictionary<string, object>;
                if (root == null) throw new Exception("定位数据格式异常");
                if (root.ContainsKey("success") && !Convert.ToBoolean(root["success"]))
                    throw new Exception(root.ContainsKey("message") ? Convert.ToString(root["message"]) : "IP 定位服务返回失败");
                if (!root.ContainsKey("latitude") || !root.ContainsKey("longitude"))
                    throw new Exception("未获取到经纬度");
                lat = Convert.ToDouble(root["latitude"], CultureInfo.InvariantCulture);
                lon = Convert.ToDouble(root["longitude"], CultureInfo.InvariantCulture);
                name = CleanCityName(GetJsonString(root, "city"));
                if (name == "") name = CleanCityName(GetJsonString(root, "region"));
                if (name == "") name = "当前位置";
                if (double.IsNaN(lat) || double.IsNaN(lon) || (lat == 0 && lon == 0))
                    throw new Exception("经纬度数据无效");
                return true;
            }
            catch (Exception ex)
            {
                error = ex.Message;
                RuntimeLog.Warn("定位", "IP 库 ipwho.is 定位失败", ex);
            }
            if (string.IsNullOrEmpty(error)) error = "IP 定位失败";
            return false;
        }

        private bool TryGeocodeCity(string city, out double lat, out double lon)
        {
            string ignored;
            return TrySearchCity(city, out ignored, out lat, out lon);
        }

        private static string GetJsonString(Dictionary<string, object> dict, string key)
        {
            if (dict == null || !dict.ContainsKey(key) || dict[key] == null) return "";
            return Convert.ToString(dict[key]).Trim();
        }

        private static string CleanCityName(string raw)
        {
            string name = (raw ?? "").Trim();
            if (name.EndsWith("市", StringComparison.Ordinal) && name.Length > 1)
                name = name.Substring(0, name.Length - 1);
            return name;
        }

        private void SafeInvoke(Action action)
        {
            try
            {
                if (IsDisposed || !IsHandleCreated) return;
                BeginInvoke(action);
            }
            catch { }
        }

        private string DownloadString(string url)
        {
            return DownloadString(url, Encoding.UTF8);
        }

        private string DownloadString(string url, Encoding encoding, string userAgent = null)
        {
            try
            {
                using (WebClientEx wc = new WebClientEx())
                {
                    wc.Encoding = encoding ?? Encoding.UTF8;
                    wc.Headers.Add("User-Agent", userAgent ?? ("QingyuWeatherDesktop/" + AppVersion + " (https://github.com/fuermos/qingyu-weather)"));
                    return wc.DownloadString(url);
                }
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("网络", "请求失败：" + SafeUrlForLog(url) + "：" + ex.Message);
                throw;
            }
        }

        private static string SafeUrlForLog(string url)
        {
            try
            {
                Uri uri = new Uri(url);
                // 只记录主机与路径，避免把经纬度、搜索词等查询参数写进日志。
                return uri.Host + uri.AbsolutePath;
            }
            catch { return "(无效地址)"; }
        }

        // ---------------- self update ----------------

        private void CheckForUpdate(bool userInitiated)
        {
            if (checkingUpdate) return;
            checkingUpdate = true;
            RuntimeLog.Info("更新", "开始检查更新" + (userInitiated ? "（手动）" : "（启动自动）"));
            config.lastUpdateCheck = DateTime.Now.ToString("yyyy-MM-dd");
            SaveConfig();
            ThreadPool.QueueUserWorkItem(delegate
            {
                UpdateInfo info = null;
                string error = null;
                try { info = FetchLatestDesktopRelease(); }
                catch (Exception ex) { error = ex.Message; }
                SafeInvoke(delegate
                {
                    checkingUpdate = false;
                    if (info == null)
                    {
                        RuntimeLog.Warn("更新", "检查更新失败：" + (error ?? "未找到桌面版发布记录"));
                        if (userInitiated)
                            Loc.Show("检查更新失败：" + (error ?? "未找到桌面版发布记录") + "\n请检查网络后重试。",
                                "检查更新", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                        return;
                    }
                    if (!IsNewerVersion(info.version, AppVersion))
                    {
                        RuntimeLog.Info("更新", "当前已是最新版本 v" + AppVersion);
                        if (userInitiated)
                            Loc.Show("当前已是最新版本 v" + AppVersion + "。", "检查更新",
                                MessageBoxButtons.OK, MessageBoxIcon.Information);
                        return;
                    }
                    RuntimeLog.Info("更新", "发现新版本 v" + info.version + "（当前 v" + AppVersion + "）");
                    if (!userInitiated)
                    {
                        if (tray != null)
                            tray.ShowBalloonTip(6000, "晴屿天气桌面组件",
                                "发现新版本 v" + info.version + "，右键托盘图标 →「检查更新」即可自动升级。",
                                ToolTipIcon.Info);
                        return;
                    }
                    string notes = string.IsNullOrEmpty(info.notes) ? "" : ("\n" + info.notes + "\n");
                    DialogResult r = Loc.Show(
                        "发现新版本 v" + info.version + "（当前 v" + AppVersion + "）\n" + notes +
                        "\n是否立即下载并自动升级？升级完成后组件会自动重启，配置与缓存保留。",
                        "发现新版本", MessageBoxButtons.YesNo, MessageBoxIcon.Information);
                    if (r == DialogResult.Yes) DownloadAndApplyUpdate(info);
                });
            });
        }

        private UpdateInfo FetchLatestDesktopRelease()
        {
            string json = DownloadString(ReleasesApiUrl);
            object[] releases = serializer.DeserializeObject(json) as object[];
            if (releases == null) return null;
            UpdateInfo best = null;
            foreach (object obj in releases)
            {
                Dictionary<string, object> rel = obj as Dictionary<string, object>;
                if (rel == null) continue;
                if (rel.ContainsKey("draft") && Convert.ToBoolean(rel["draft"])) continue;
                if (rel.ContainsKey("prerelease") && Convert.ToBoolean(rel["prerelease"])) continue;
                string tag = rel.ContainsKey("tag_name") ? Convert.ToString(rel["tag_name"]) : "";
                string ver = null;
                // 统一发布使用 v1.10.0 这类 tag；同时兼容旧桌面专用 desktop-v1.0.0。
                if (tag != null && tag.Length > 1 && (tag[0] == 'v' || tag[0] == 'V') && char.IsDigit(tag[1]))
                    ver = tag.Substring(1);
                else if (tag != null && tag.StartsWith("desktop-v", StringComparison.OrdinalIgnoreCase))
                    ver = tag.Substring("desktop-v".Length);
                if (string.IsNullOrEmpty(ver)) continue;
                object[] assets = rel.ContainsKey("assets") ? rel["assets"] as object[] : null;
                if (assets == null) continue;
                string url = null;
                long size = 0;
                foreach (object a in assets)
                {
                    Dictionary<string, object> asset = a as Dictionary<string, object>;
                    if (asset == null) continue;
                    string name = asset.ContainsKey("name") ? Convert.ToString(asset["name"]) : "";
                    if (name == null || !name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) continue;
                    if (name.IndexOf("win", StringComparison.OrdinalIgnoreCase) < 0) continue;
                    url = asset.ContainsKey("browser_download_url") ? Convert.ToString(asset["browser_download_url"]) : null;
                    size = asset.ContainsKey("size") ? Convert.ToInt64(asset["size"]) : 0;
                    break;
                }
                if (string.IsNullOrEmpty(url)) continue;
                if (best == null || IsNewerVersion(ver, best.version))
                {
                    best = new UpdateInfo();
                    best.version = ver;
                    best.downloadUrl = url;
                    best.size = size;
                    best.notes = rel.ContainsKey("body") ? Convert.ToString(rel["body"]) : "";
                }
            }
            return best;
        }

        private static int[] ParseVersion(string v)
        {
            string[] parts = (v ?? "").Trim().TrimStart('v', 'V').Split('.');
            int[] nums = new int[3];
            for (int i = 0; i < 3 && i < parts.Length; i++)
            {
                int n;
                int.TryParse(parts[i], out n);
                nums[i] = Math.Max(0, n);
            }
            return nums;
        }

        private static bool IsNewerVersion(string candidate, string current)
        {
            int[] a = ParseVersion(candidate);
            int[] b = ParseVersion(current);
            for (int i = 0; i < 3; i++)
            {
                if (a[i] != b[i]) return a[i] > b[i];
            }
            return false;
        }

        private void DownloadAndApplyUpdate(UpdateInfo info)
        {
            RuntimeLog.Info("更新", "开始下载更新 v" + info.version + "：" + SafeUrlForLog(info.downloadUrl));
            if (tray != null)
                tray.ShowBalloonTip(4000, Loc.T("晴屿天气桌面组件"), Loc.T("正在下载新版本 v" + info.version + "…"), ToolTipIcon.Info);
            ThreadPool.QueueUserWorkItem(delegate
            {
                try
                {
                    string currentExe = Application.ExecutablePath;
                    string tempExe = Path.Combine(Path.GetTempPath(), "QingyuWeatherDesktop-update-" + info.version + ".exe");
                    using (WebClientEx wc = new WebClientEx())
                    {
                        wc.TimeoutMs = 180000;
                        wc.Headers.Add("User-Agent", "QingyuWeatherDesktop/" + AppVersion + " (https://github.com/fuermos/qingyu-weather)");
                        wc.DownloadFile(info.downloadUrl, tempExe);
                    }
                    long length = new FileInfo(tempExe).Length;
                    if (length < 100000 || (info.size > 0 && length != info.size))
                        throw new Exception("下载的更新文件不完整");
                    RuntimeLog.Info("更新", "更新包下载完成：v" + info.version + "，大小=" + length + " 字节");

                    int pid = System.Diagnostics.Process.GetCurrentProcess().Id;
                    string scriptPath = Path.Combine(Path.GetTempPath(), "qingyu-weather-update.ps1");
                    string logPath = Path.Combine(configDir, "update_error.log");
                    string ps = "$ErrorActionPreference = 'Stop'\r\n" +
                        "$targetPid = " + pid + "\r\n" +
                        "$newExe = '" + tempExe.Replace("'", "''") + "'\r\n" +
                        "$oldExe = '" + currentExe.Replace("'", "''") + "'\r\n" +
                        "$log = '" + logPath.Replace("'", "''") + "'\r\n" +
                        "for ($i = 0; $i -lt 120; $i++) {\r\n" +
                        "    if (-not (Get-Process -Id $targetPid -ErrorAction SilentlyContinue)) { break }\r\n" +
                        "    Start-Sleep -Milliseconds 500\r\n" +
                        "}\r\n" +
                        "Start-Sleep -Milliseconds 400\r\n" +
                        "try {\r\n" +
                        "    Copy-Item -LiteralPath $newExe -Destination $oldExe -Force\r\n" +
                        "    Remove-Item -LiteralPath $newExe -Force -ErrorAction SilentlyContinue\r\n" +
                        "} catch {\r\n" +
                        "    Set-Content -LiteralPath $log -Value ((Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + ' ' + $_.Exception.Message) -Encoding UTF8\r\n" +
                        "}\r\n" +
                        "Start-Process -FilePath $oldExe\r\n";
                    File.WriteAllText(scriptPath, ps, new UTF8Encoding(true));

                    System.Diagnostics.ProcessStartInfo psi = new System.Diagnostics.ProcessStartInfo();
                    psi.FileName = Path.Combine(Environment.SystemDirectory, @"WindowsPowerShell\v1.0\powershell.exe");
                    psi.Arguments = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File \"" + scriptPath + "\"";
                    psi.UseShellExecute = false;
                    psi.CreateNoWindow = true;
                    System.Diagnostics.Process.Start(psi);
                    RuntimeLog.Info("更新", "已启动更新替换脚本，准备退出并重启到 v" + info.version);

                    SafeInvoke(delegate
                    {
                        exitReason = "自动更新重启到 v" + info.version;
                        if (tray != null) tray.Visible = false;
                        Application.Exit();
                    });
                }
                catch (Exception ex)
                {
                    RuntimeLog.Error("更新", "下载或应用更新失败 v" + info.version, ex);
                    try { File.Delete(Path.Combine(Path.GetTempPath(), "QingyuWeatherDesktop-update-" + info.version + ".exe")); } catch { }
                    SafeInvoke(delegate
                    {
                        Loc.Show("下载更新失败：" + ex.Message + "\n请检查网络后重试。", "检查更新",
                            MessageBoxButtons.OK, MessageBoxIcon.Warning);
                    });
                }
            });
        }

        private void RefreshWeather(bool userInitiated, Action onFinished = null)
        {
            if (loading)
            {
                if (onFinished != null) SafeInvoke(onFinished);
                return;
            }
            CityConfig city = CurrentCity;
            string source = NormalizeDataSource(config.dataSource);
            bool useXiaomi = source == "xiaomi";
            loading = true;
            errorMessage = null;
            int serial = ++requestSerial;
            RuntimeLog.Info("天气", "开始刷新：" + city.name + "，数据源=" + DataSourceLabel(source) + (userInitiated ? "（手动）" : "（自动/定时）"));
            if (snapshot == null || snapshot.cityName != city.name || NormalizeDataSource(snapshot.source) != source)
            {
                snapshot = null;
                LoadCachedWeather();
            }
            animTimer.Start();
            UpdateLayered();

            string lat = city.lat.ToString("0.####", CultureInfo.InvariantCulture);
            string lon = city.lon.ToString("0.####", CultureInfo.InvariantCulture);
            string weatherUrl = "https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m,is_day" +
                "&hourly=temperature_2m,weather_code,precipitation_probability,wind_speed_10m" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset" +
                "&timezone=auto&forecast_days=4&wind_speed_unit=kmh";
            string airUrl = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=" + lat + "&longitude=" + lon +
                "&current=us_aqi&timezone=auto";

            ThreadPool.QueueUserWorkItem(delegate
            {
                DateTime requestStarted = DateTime.UtcNow;
                try
                {
                    string weatherJson;
                    string airJson = "";
                    if (useXiaomi)
                    {
                        string geoJson = DownloadString(XiaomiWeather.GeoUrl(city.lat, city.lon), Encoding.UTF8, XiaomiWeather.UserAgent);
                        string locationKey = XiaomiWeather.ExtractLocationKey(geoJson);
                        if (string.IsNullOrEmpty(locationKey)) throw new Exception("小米天气未找到该城市的 locationKey");
                        RuntimeLog.Info("天气", "小米天气城市标识：" + locationKey + "（" + city.name + "）");
                        weatherJson = DownloadString(XiaomiWeather.WeatherUrl(city.lat, city.lon, locationKey), Encoding.UTF8, XiaomiWeather.UserAgent);
                    }
                    else
                    {
                        weatherJson = DownloadString(weatherUrl);
                        try { airJson = DownloadString(airUrl); }
                        catch (Exception airEx)
                        {
                            airJson = "";
                            RuntimeLog.Warn("天气", "空气质量获取失败，仅更新天气数据：" + city.name + "：" + airEx.Message);
                        }
                    }
                    if (serial != requestSerial)
                    {
                        RuntimeLog.Info("天气", "已忽略过期的刷新结果（请求 " + serial + "，当前 " + requestSerial + "）");
                        if (onFinished != null) onFinished();
                        return;
                    }
                    WeatherSnapshot fresh = WeatherParser.Parse(city, weatherJson, airJson, source);
                    SaveCache(city, weatherJson, airJson, fresh.fetchedAt, source);
                    int elapsed = (int)(DateTime.UtcNow - requestStarted).TotalMilliseconds;
                    RuntimeLog.Info("天气", "刷新成功：" + city.name +
                        "，数据源=" + DataSourceLabel(source) +
                        "，温度=" + fresh.currentTemp.ToString("0.#", CultureInfo.InvariantCulture) + "°C" +
                        "，天气码=" + fresh.code +
                        "，AQI=" + (fresh.aqi.HasValue ? fresh.aqi.Value.ToString(CultureInfo.InvariantCulture) : "无") +
                        "，耗时=" + elapsed + "ms");
                    SafeInvoke(delegate
                    {
                        if (serial != requestSerial)
                        {
                            RuntimeLog.Info("天气", "已忽略过期的刷新结果（请求 " + serial + "，当前 " + requestSerial + "）");
                            if (onFinished != null) onFinished();
                            return;
                        }
                        snapshot = fresh;
                        loading = false;
                        errorMessage = null;
                        animTimer.Stop();
                        UpdateLayered();
                        if (onFinished != null) onFinished();
                    });
                }
                catch (Exception ex)
                {
                    RuntimeLog.Error("天气", "刷新失败：" + city.name + "，数据源=" + DataSourceLabel(source), ex);
                    try
                    {
                        File.WriteAllText(Path.Combine(configDir, "last_error.log"),
                            DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss") + "\r\n" + ex.ToString(), Encoding.UTF8);
                    }
                    catch { }
                    SafeInvoke(delegate
                    {
                        if (serial != requestSerial)
                        {
                            if (onFinished != null) onFinished();
                            return;
                        }
                        loading = false;
                        animTimer.Stop();
                        errorMessage = snapshot != null ? "更新失败，已保留上次数据" : "获取天气失败，请检查网络或切换天气数据源后重试";
                        UpdateLayered();
                        if (onFinished != null) onFinished();
                    });
                }
            });
        }

        // ---------------- z-order / startup ----------------

        private void ApplyZOrder()
        {
            if (!IsHandleCreated) return;
            // 桌面小组件固定在桌面层：始终置于普通窗口下方，不抢占焦点、不遮挡其他窗口。
            // 即使旧配置里 alwaysOnTop=true，也统一按桌面层处理。
            config.alwaysOnTop = false;
            TopMost = false;
            SetWindowPos(Handle, HWND_BOTTOM, 0, 0, 0, 0, SWP_NOMOVE | SWP_NOSIZE | SWP_NOACTIVATE);
        }

        private bool IsStartupEnabled()
        {
            try
            {
                using (RegistryKey key = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Run", false))
                {
                    if (key == null) return false;
                    object v = key.GetValue("QingyuWeatherDesktop");
                    return v != null;
                }
            }
            catch { return false; }
        }

        private void SetStartup(bool enabled)
        {
            try
            {
                using (RegistryKey key = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Run", true))
                {
                    if (key == null)
                    {
                        RuntimeLog.Warn("设置", "无法打开开机启动注册表项");
                        return;
                    }
                    if (enabled)
                    {
                        string exe = Application.ExecutablePath;
                        key.SetValue("QingyuWeatherDesktop", "\"" + exe + "\" --autostart");
                    }
                    else
                    {
                        key.DeleteValue("QingyuWeatherDesktop", false);
                    }
                    RuntimeLog.Info("设置", "开机自动启动：" + (enabled ? "开启" : "关闭"));
                }
            }
            catch (Exception ex)
            {
                RuntimeLog.Error("设置", "设置开机启动失败", ex);
                Loc.Show("设置开机启动失败：" + ex.Message, "晴屿天气", MessageBoxButtons.OK, MessageBoxIcon.Warning);
            }
        }

        // ---------------- mouse ----------------

        private float TotalScale
        {
            get { return dpiScale * sizeScales[config.sizeIndex]; }
        }

        private PointF ToLogical(Point p)
        {
            float s = TotalScale;
            return new PointF(p.X / s, p.Y / s);
        }

        private ButtonHit HitButton(PointF logical)
        {
            for (int i = 0; i < buttons.Count; i++)
            {
                if (buttons[i].rect.Contains(logical)) return buttons[i];
            }
            return null;
        }

        private void OnWidgetMouseDown(object sender, MouseEventArgs e)
        {
            PointF p = ToLogical(e.Location);
            if (e.Button == MouseButtons.Right)
            {
                menu.Show(this, e.Location);
                return;
            }
            if (e.Button != MouseButtons.Left) return;
            ButtonHit hit = HitButton(p);
            if (hit != null)
            {
                pressedId = hit.id;
                UpdateLayered();
                return;
            }
            dragging = true;
            movedDuringDrag = false;
            dragStartMouse = Cursor.Position;
            dragStartLeft = Left;
            dragStartTop = Top;
            dragOffset = new Point(Cursor.Position.X - Left, Cursor.Position.Y - Top);
        }

        private void OnWidgetMouseMove(object sender, MouseEventArgs e)
        {
            if (dragging)
            {
                Point cur = Cursor.Position;
                if (!movedDuringDrag && Math.Abs(cur.X - dragStartMouse.X) + Math.Abs(cur.Y - dragStartMouse.Y) > 2)
                    movedDuringDrag = true;
                if (movedDuringDrag)
                {
                    int nx = dragStartLeft + (cur.X - dragStartMouse.X);
                    int ny = dragStartTop + (cur.Y - dragStartMouse.Y);
                    Location = new Point(nx, ny);
                }
                return;
            }
            PointF p = ToLogical(e.Location);
            ButtonHit hit = HitButton(p);
            string newHover = hit != null ? hit.id : "";
            if (newHover != hoverId)
            {
                hoverId = newHover;
                Cursor = hit != null ? Cursors.Hand : Cursors.SizeAll;
                UpdateLayered();
            }
        }

        private void OnWidgetMouseUp(object sender, MouseEventArgs e)
        {
            if (e.Button != MouseButtons.Left) return;
            if (dragging)
            {
                dragging = false;
                if (movedDuringDrag)
                {
                    Rectangle r = ClampPosition(Left, Top, pixelW, pixelH);
                    Location = new Point(r.X, r.Y);
                    config.x = Left;
                    config.y = Top;
                    config.hasPosition = true;
                    SaveConfig();
                }
                ApplyZOrder();
                return;
            }
            if (pressedId != "")
            {
                PointF p = ToLogical(e.Location);
                ButtonHit hit = HitButton(p);
                string id = pressedId;
                pressedId = "";
                if (hit != null && hit.id == id)
                {
                    HandleButton(id);
                }
                else
                {
                    UpdateLayered();
                }
            }
        }

        private void HandleButton(string id)
        {
            if (id == "refresh")
            {
                RefreshWeather(true);
            }
            else if (id == "skin")
            {
                ApplySkin((config.skinIndex + 1) % skins.Length);
            }
            else if (id == "font")
            {
                config.fontIndex = (config.fontIndex + 1) % fontNames.Length;
                SaveConfig();
                UpdateLayered();
            }
            else if (id == "size")
            {
                SetSizeIndex((config.sizeIndex + 1) % sizeScales.Length);
            }
            else if (id == "city")
            {
                ShowCityDropdown();
            }
            else if (id == "expand")
            {
                ToggleExtensionPanel();
            }
        }

        private Rectangle ClampPosition(int x, int y, int w, int h)
        {
            Rectangle vs = SystemInformation.VirtualScreen;
            Rectangle primary = Screen.PrimaryScreen.WorkingArea;
            if (x + w < vs.Left + 40 || x > vs.Right - 40 || y + h < vs.Top + 40 || y > vs.Bottom - 40)
            {
                x = primary.Right - w - 36;
                y = primary.Top + 48;
            }
            Screen scr = Screen.FromPoint(new Point(x + w / 2, y + h / 2));
            Rectangle wa = scr.WorkingArea;
            if (x < wa.Left) x = wa.Left;
            if (x + w > wa.Right) x = wa.Right - w;
            if (y < wa.Top) y = wa.Top;
            if (y + h > wa.Bottom) y = wa.Bottom - h;
            return new Rectangle(x, y, w, h);
        }

        private void ClampAndUpdateSize(bool initial)
        {
            int nw = (int)Math.Round(LW * TotalScale);
            int nh = (int)Math.Round(LogicalWidgetHeight * TotalScale);
            if (initial)
            {
                if (config.hasPosition)
                {
                    Rectangle r = ClampPosition(config.x, config.y, nw, nh);
                    Location = new Point(r.X, r.Y);
                }
                else
                {
                    Rectangle wa = Screen.PrimaryScreen.WorkingArea;
                    Location = new Point(wa.Right - nw - 36, wa.Top + 48);
                }
            }
            else
            {
                Rectangle r = ClampPosition(Left, Top, nw, nh);
                Location = new Point(r.X, r.Y);
            }
        }

        // ---------------- drawing ----------------

        private static GraphicsPath RoundedRect(RectangleF r, float radius)
        {
            GraphicsPath path = new GraphicsPath();
            float d = radius * 2f;
            if (d > r.Width) d = r.Width;
            if (d > r.Height) d = r.Height;
            path.AddArc(r.X, r.Y, d, d, 180, 90);
            path.AddArc(r.Right - d, r.Y, d, d, 270, 90);
            path.AddArc(r.Right - d, r.Bottom - d, d, d, 0, 90);
            path.AddArc(r.X, r.Bottom - d, d, d, 90, 90);
            path.CloseFigure();
            return path;
        }

        private Font MakeFont(float px, FontStyle style)
        {
            return new Font(ActiveFamily, px, style, GraphicsUnit.Pixel);
        }

        private void DrawText(Graphics g, string text, float px, FontStyle style, Color color, RectangleF rect,
            StringAlignment hAlign, StringAlignment vAlign)
        {
            if (string.IsNullOrEmpty(text)) return;
            text = Loc.T(text);
            using (Font f = MakeFont(px, style))
            using (SolidBrush b = new SolidBrush(color))
            using (StringFormat sf = new StringFormat())
            {
                sf.Alignment = hAlign;
                sf.LineAlignment = vAlign;
                sf.Trimming = StringTrimming.EllipsisCharacter;
                sf.FormatFlags = StringFormatFlags.NoWrap;
                g.DrawString(text, f, b, rect, sf);
            }
        }

        private void FillRound(Graphics g, RectangleF r, float radius, Color color)
        {
            using (GraphicsPath p = RoundedRect(r, radius))
            using (SolidBrush b = new SolidBrush(color))
                g.FillPath(b, p);
        }

        private void StrokeRound(Graphics g, RectangleF r, float radius, Color color, float width)
        {
            using (GraphicsPath p = RoundedRect(r, radius))
            using (Pen pen = new Pen(color, width))
                g.DrawPath(pen, p);
        }

        private void DrawWeatherIcon(Graphics g, RectangleF r, int code, bool night, Skin skin)
        {
            string cat = WmoWeather.Category(code);
            Color cloudColor = skin.primary;
            Color cloudShade = Color.FromArgb(200, skin.secondary);
            float cx = r.X + r.Width / 2f;
            float cy = r.Y + r.Height / 2f;
            float s = Math.Min(r.Width, r.Height);

            if (cat == "clear" || cat == "partly")
            {
                Color orb = night ? ColorMoon : ColorSun;
                float orbSize = cat == "clear" ? s * 0.55f : s * 0.40f;
                float ox = cat == "clear" ? cx - orbSize / 2f : r.X + s * 0.14f;
                float oy = cat == "clear" ? cy - orbSize / 2f : r.Y + s * 0.14f;
                if (!night)
                {
                    using (Pen ray = new Pen(orb, Math.Max(1.4f, s * 0.055f)))
                    {
                        ray.StartCap = LineCap.Round;
                        ray.EndCap = LineCap.Round;
                        for (int i = 0; i < 8; i++)
                        {
                            double a = Math.PI / 4 * i;
                            float r1 = orbSize * 0.66f;
                            float r2 = orbSize * 0.92f;
                            g.DrawLine(ray, ox + orbSize / 2f + (float)Math.Cos(a) * r1, oy + orbSize / 2f + (float)Math.Sin(a) * r1,
                                ox + orbSize / 2f + (float)Math.Cos(a) * r2, oy + orbSize / 2f + (float)Math.Sin(a) * r2);
                        }
                    }
                }
                using (SolidBrush orbBrush = new SolidBrush(orb))
                {
                    g.FillEllipse(orbBrush, ox, oy, orbSize, orbSize);
                }
                if (cat == "clear") return;
            }

            if (cat == "partly" || cat == "cloudy" || cat == "fog" || cat == "rain" || cat == "snow" || cat == "thunder")
            {
                float bx = r.X + s * 0.10f;
                float by = r.Y + s * 0.34f;
                float bw = s * 0.80f;
                float bh = s * 0.44f;
                using (SolidBrush cloud = new SolidBrush(cloudColor))
                {
                    g.FillEllipse(cloud, bx + bw * 0.02f, by + bh * 0.24f, bw * 0.40f, bh * 0.72f);
                    g.FillEllipse(cloud, bx + bw * 0.22f, by - bh * 0.10f, bw * 0.48f, bh * 0.94f);
                    g.FillEllipse(cloud, bx + bw * 0.54f, by + bh * 0.22f, bw * 0.44f, bh * 0.74f);
                    g.FillRectangle(cloud, bx + bw * 0.20f, by + bh * 0.42f, bw * 0.62f, bh * 0.46f);
                }
                if (cat == "fog")
                {
                    using (Pen p = new Pen(skin.secondary, Math.Max(1.2f, s * 0.045f)))
                    {
                        p.StartCap = LineCap.Round; p.EndCap = LineCap.Round;
                        g.DrawLine(p, r.X + s * 0.14f, r.Y + s * 0.86f, r.X + s * 0.86f, r.Y + s * 0.86f);
                        g.DrawLine(p, r.X + s * 0.24f, r.Y + s * 0.96f, r.X + s * 0.72f, r.Y + s * 0.96f);
                    }
                }
                else if (cat == "rain")
                {
                    using (Pen drop = new Pen(ColorRain, Math.Max(1.6f, s * 0.065f)))
                    {
                        drop.StartCap = LineCap.Round; drop.EndCap = LineCap.Round;
                        float y1 = r.Y + s * 0.80f;
                        float y2 = r.Y + s * 0.98f;
                        g.DrawLine(drop, r.X + s * 0.30f, y1, r.X + s * 0.25f, y2);
                        g.DrawLine(drop, r.X + s * 0.52f, y1, r.X + s * 0.47f, y2);
                        g.DrawLine(drop, r.X + s * 0.74f, y1, r.X + s * 0.69f, y2);
                    }
                }
                else if (cat == "snow")
                {
                    using (Pen flake = new Pen(ColorSnow, Math.Max(1.3f, s * 0.05f)))
                    {
                        flake.StartCap = LineCap.Round; flake.EndCap = LineCap.Round;
                        DrawFlake(g, flake, r.X + s * 0.30f, r.Y + s * 0.88f, s * 0.075f);
                        DrawFlake(g, flake, r.X + s * 0.52f, r.Y + s * 0.96f, s * 0.075f);
                        DrawFlake(g, flake, r.X + s * 0.74f, r.Y + s * 0.88f, s * 0.075f);
                    }
                }
                else if (cat == "thunder")
                {
                    PointF[] bolt = new PointF[]
                    {
                        new PointF(r.X + s * 0.54f, r.Y + s * 0.68f),
                        new PointF(r.X + s * 0.40f, r.Y + s * 0.88f),
                        new PointF(r.X + s * 0.52f, r.Y + s * 0.88f),
                        new PointF(r.X + s * 0.45f, r.Y + s * 1.03f),
                        new PointF(r.X + s * 0.66f, r.Y + s * 0.80f),
                        new PointF(r.X + s * 0.54f, r.Y + s * 0.80f)
                    };
                    using (SolidBrush b = new SolidBrush(ColorBolt))
                        g.FillPolygon(b, bolt);
                }
            }
        }

        private void DrawFlake(Graphics g, Pen pen, float cx, float cy, float radius)
        {
            for (int i = 0; i < 3; i++)
            {
                double a = Math.PI / 3 * i;
                float dx = (float)Math.Cos(a) * radius;
                float dy = (float)Math.Sin(a) * radius;
                g.DrawLine(pen, cx - dx, cy - dy, cx + dx, cy + dy);
            }
        }

        private void UpdateLayered()
        {
            if (!IsHandleCreated) return;
            float scale = TotalScale;
            int pw = Math.Max(1, (int)Math.Round(LW * scale));
            int ph = Math.Max(1, (int)Math.Round(LogicalWidgetHeight * scale));
            pixelW = pw;
            pixelH = ph;

            using (Bitmap bmp = new Bitmap(pw, ph, PixelFormat.Format32bppPArgb))
            {
                using (Graphics g = Graphics.FromImage(bmp))
                {
                    g.Clear(Color.Transparent);
                    g.SmoothingMode = SmoothingMode.AntiAlias;
                    g.PixelOffsetMode = PixelOffsetMode.HighQuality;
                    g.TextRenderingHint = TextRenderingHint.AntiAlias;
                    g.InterpolationMode = InterpolationMode.HighQualityBicubic;
                    g.ScaleTransform(scale, scale);
                    DrawWidget(g);
                }

                IntPtr screenDc = GetDC(IntPtr.Zero);
                IntPtr memDc = CreateCompatibleDC(screenDc);
                IntPtr hBitmap = IntPtr.Zero;
                IntPtr oldBitmap = IntPtr.Zero;
                try
                {
                    hBitmap = bmp.GetHbitmap(Color.FromArgb(0));
                    oldBitmap = SelectObject(memDc, hBitmap);
                    SIZE size = new SIZE(pw, ph);
                    POINT src = new POINT(0, 0);
                    BLENDFUNCTION blend = new BLENDFUNCTION();
                    blend.BlendOp = AC_SRC_OVER;
                    blend.BlendFlags = 0;
                    blend.SourceConstantAlpha = (byte)(Math.Max(30, Math.Min(100, config.opacity)) * 255 / 100);
                    blend.AlphaFormat = AC_SRC_ALPHA;
                    UpdateLayeredWindow(Handle, screenDc, IntPtr.Zero, ref size, memDc, ref src, 0, ref blend, ULW_ALPHA);
                }
                finally
                {
                    if (oldBitmap != IntPtr.Zero) SelectObject(memDc, oldBitmap);
                    if (hBitmap != IntPtr.Zero) DeleteObject(hBitmap);
                    DeleteDC(memDc);
                    ReleaseDC(IntPtr.Zero, screenDc);
                }
            }
        }

        private void DrawPattern(Graphics g, Skin skin)
        {
            if (skin.pattern == "none" || skin.patternColor.A == 0) return;
            Color pc = skin.patternColor;
            if (skin.pattern == "grid")
            {
                using (Pen pen = new Pen(pc, 1f))
                {
                    for (float x = 14f; x < CW; x += 28f)
                        g.DrawLine(pen, x, 0, x, CH - 4);
                    for (float y = 12f; y < CH - 4; y += 24f)
                        g.DrawLine(pen, 0, y, CW, y);
                }
                using (Pen neon = new Pen(Color.FromArgb(Math.Min(255, pc.A + 24), 255, 72, 240), 1.4f))
                {
                    g.DrawLine(neon, CW - 150, 0, CW - 70, 78);
                    g.DrawLine(neon, CW - 70, 78, CW - 118, 78);
                }
            }
            else if (skin.pattern == "orbs")
            {
                using (SolidBrush b1 = new SolidBrush(Color.FromArgb(pc.A + 16, pc.R, pc.G, pc.B)))
                    g.FillEllipse(b1, CW - 190, -80, 260, 260);
                using (SolidBrush b2 = new SolidBrush(Color.FromArgb(Math.Max(10, pc.A - 12), pc.R, pc.G, pc.B)))
                {
                    g.FillEllipse(b2, CW - 290, CH - 150, 190, 190);
                    g.FillEllipse(b2, -70, CH - 130, 150, 150);
                }
                using (Pen ring = new Pen(Color.FromArgb(pc.A + 20, pc.R, pc.G, pc.B), 1.4f))
                {
                    g.DrawEllipse(ring, CW - 172, -62, 224, 224);
                    g.DrawEllipse(ring, CW - 272, CH - 132, 154, 154);
                }
            }
            else if (skin.pattern == "dots")
            {
                using (SolidBrush soft = new SolidBrush(Color.FromArgb(70, pc.R, pc.G, pc.B)))
                {
                    g.FillEllipse(soft, CW - 170, -70, 230, 230);
                    g.FillEllipse(soft, -80, CH - 170, 210, 210);
                }
                using (SolidBrush dot = new SolidBrush(Color.FromArgb(95, pc.R, pc.G, pc.B)))
                {
                    int row = 0;
                    for (float y = 18f; y < CH - 12f; y += 30f)
                    {
                        float offset = (row % 2 == 0) ? 0f : 17f;
                        for (float x = 16f + offset; x < CW - 8f; x += 34f)
                            g.FillEllipse(dot, x, y, 4.4f, 4.4f);
                        row++;
                    }
                }
            }
            else if (skin.pattern == "runes")
            {
                using (Pen pen = new Pen(pc, 1.6f))
                {
                    float cx = CW - 70f;
                    float cy = 72f;
                    PointF[] diamond = new PointF[]
                    {
                        new PointF(cx, cy - 42), new PointF(cx + 36, cy), new PointF(cx, cy + 42), new PointF(cx - 36, cy)
                    };
                    g.DrawPolygon(pen, diamond);
                    PointF[] inner = new PointF[]
                    {
                        new PointF(cx, cy - 24), new PointF(cx + 20, cy), new PointF(cx, cy + 24), new PointF(cx - 20, cy)
                    };
                    g.DrawPolygon(pen, inner);
                    g.DrawLine(pen, cx, cy - 42, cx, cy + 42);
                    g.DrawLine(pen, cx - 36, cy, cx + 36, cy);
                    for (int i = 0; i < 3; i++)
                    {
                        float x = 28f + i * 26f;
                        float y = CH - 64f - i * 18f;
                        g.DrawLine(pen, x, y, x + 12, y - 12);
                        g.DrawLine(pen, x + 12, y - 12, x + 24, y);
                    }
                    g.DrawLine(pen, 26f, 34f, 66f, 34f);
                    g.DrawLine(pen, 46f, 18f, 46f, 50f);
                }
            }
            else if (skin.pattern == "bubbles")
            {
                using (SolidBrush b = new SolidBrush(Color.FromArgb(70, pc.R, pc.G, pc.B)))
                {
                    g.FillEllipse(b, CW - 150, -55, 210, 210);
                    g.FillEllipse(b, -70, CH - 150, 170, 170);
                }
                using (Pen pen = new Pen(Color.FromArgb(115, pc.R, pc.G, pc.B), 1.5f))
                {
                    g.DrawEllipse(pen, CW - 138, 30, 44, 44);
                    g.DrawEllipse(pen, CW - 188, 96, 26, 26);
                    g.DrawEllipse(pen, 34, CH - 132, 38, 38);
                    g.DrawEllipse(pen, 96, CH - 96, 18, 18);
                    g.DrawEllipse(pen, CW - 92, CH - 110, 22, 22);
                }
            }
            else if (skin.pattern == "ink")
            {
                using (SolidBrush sun = new SolidBrush(Color.FromArgb(34, skin.accent.R, skin.accent.G, skin.accent.B)))
                    g.FillEllipse(sun, CW - 128, 30, 76, 76);
                using (GraphicsPath hills = new GraphicsPath())
                {
                    hills.StartFigure();
                    hills.AddBezier(0, CH - 86, 82, CH - 142, 138, CH - 62, 226, CH - 108);
                    hills.AddBezier(226, CH - 108, 292, CH - 144, 340, CH - 198, CW, CH - 132);
                    hills.AddLine(new PointF(CW, CH - 4), new PointF(0, CH - 4));
                    hills.CloseFigure();
                    using (SolidBrush b = new SolidBrush(pc))
                        g.FillPath(b, hills);
                }
                using (Pen water = new Pen(Color.FromArgb(Math.Max(10, pc.A - 24), pc.R, pc.G, pc.B), 1.2f))
                {
                    g.DrawLine(water, 38, CH - 44, 124, CH - 44);
                    g.DrawLine(water, 56, CH - 34, 110, CH - 34);
                    g.DrawLine(water, CW - 150, CH - 52, CW - 70, CH - 52);
                }
            }
        }

        private void DrawWidget(Graphics g)
        {
            Skin skin = skins[config.skinIndex];
            buttons.Clear();

            float cardH = CH - 4 + (extensionExpanded ? ExtensionPanelHeight : 0f);

            // shadow + card (gradient + theme pattern)
            FillRound(g, new RectangleF(3, 5, CW - 3, cardH), 21, skin.shadow);
            FillRound(g, new RectangleF(1, 3, CW - 3, cardH - 1), 20, Color.FromArgb((int)(skin.shadow.A * 0.55f), skin.shadow));
            RectangleF cardRect = new RectangleF(0, 0, CW, cardH);
            using (GraphicsPath cardPath = RoundedRect(cardRect, 20))
            using (LinearGradientBrush bgBrush = new LinearGradientBrush(cardRect, skin.bgTop, skin.bgBottom, LinearGradientMode.Vertical))
                g.FillPath(bgBrush, cardPath);
            using (GraphicsPath clipPath = RoundedRect(cardRect, 20))
            {
                GraphicsState oldState = g.Save();
                g.SetClip(clipPath);
                DrawPattern(g, skin);
                g.Restore(oldState);
            }
            StrokeRound(g, new RectangleF(0.5f, 0.5f, CW - 1f, cardH - 1f), 20, skin.border, 1f);

            float x0 = 18f;
            float right = CW - 18f;
            CityConfig city = CurrentCity;

            // header buttons: font, size, skin, refresh, expand
            float btnSize = 28f;
            float gap = 6f;
            float[] bx = new float[5];
            for (int i = 0; i < 5; i++) bx[i] = right - (5 - i) * btnSize - (4 - i) * gap;
            RectangleF cityRect = new RectangleF(x0, 11, bx[0] - x0 - 8, 30);
            buttons.Add(new ButtonHit("city", cityRect));
            if (hoverId == "city" || pressedId == "city")
                FillRound(g, cityRect, 9, skin.buttonHover);
            DrawText(g, city.name + "  ▾", 18f, FontStyle.Bold, skin.primary,
                new RectangleF(cityRect.X + 8, cityRect.Y, cityRect.Width - 8, cityRect.Height),
                StringAlignment.Near, StringAlignment.Center);

            string[] ids = new string[] { "font", "size", "skin", "refresh", "expand" };
            for (int i = 0; i < 5; i++)
            {
                RectangleF br = new RectangleF(bx[i], 12, btnSize, btnSize);
                buttons.Add(new ButtonHit(ids[i], br));
                bool hot = hoverId == ids[i] || pressedId == ids[i];
                if (hot) FillRound(g, br, 9, skin.buttonHover);
                float ccx = br.X + br.Width / 2f;
                float ccy = br.Y + br.Height / 2f;
                if (ids[i] == "font")
                {
                    DrawText(g, "文", 14f, FontStyle.Bold, skin.primary, br, StringAlignment.Center, StringAlignment.Center);
                }
                else if (ids[i] == "size")
                {
                    DrawText(g, "Aa", 13f, FontStyle.Bold, skin.primary, br, StringAlignment.Center, StringAlignment.Center);
                }
                else if (ids[i] == "skin")
                {
                    using (Pen p = new Pen(skin.primary, 1.7f))
                    using (SolidBrush b = new SolidBrush(skin.primary))
                    {
                        g.DrawEllipse(p, ccx - 6.5f, ccy - 6.5f, 13f, 13f);
                        g.FillPie(b, ccx - 6.5f, ccy - 6.5f, 13f, 13f, 90f, 180f);
                    }
                }
                else if (ids[i] == "refresh")
                {
                    Color rc = loading ? skin.accent : skin.primary;
                    using (Pen p = new Pen(rc, 1.8f))
                    using (SolidBrush b = new SolidBrush(rc))
                    {
                        p.StartCap = LineCap.Round;
                        p.EndCap = LineCap.Round;
                        RectangleF arcRect = new RectangleF(ccx - 6f, ccy - 6f, 12f, 12f);
                        g.DrawArc(p, arcRect, angle, 285f);
                        double a = (angle + 285 - 8) * Math.PI / 180.0;
                        float ax = ccx + (float)Math.Cos(a) * 6f;
                        float ay = ccy + (float)Math.Sin(a) * 6f;
                        float tx = (float)(-Math.Sin(a));
                        float ty = (float)(Math.Cos(a));
                        float nx = (float)Math.Cos(a);
                        float ny = (float)Math.Sin(a);
                        PointF[] tri = new PointF[]
                        {
                            new PointF(ax + tx * 4.2f, ay + ty * 4.2f),
                            new PointF(ax + nx * 3.2f - tx * 2.2f, ay + ny * 3.2f - ty * 2.2f),
                            new PointF(ax - nx * 3.2f - tx * 2.2f, ay - ny * 3.2f - ty * 2.2f)
                        };
                        g.FillPolygon(b, tri);
                    }
                }
                else if (ids[i] == "expand")
                {
                    DrawText(g, extensionExpanded ? "▴" : "▾", 15f, FontStyle.Bold, skin.primary, br,
                        StringAlignment.Center, StringAlignment.Center);
                }
            }

            // meta row
            string meta;
            Color metaColor;
            if (DateTime.Now < toastUntil && toastText != "")
            {
                meta = toastText;
                metaColor = skin.accent;
            }
            else if (loading)
            {
                meta = "正在更新…";
                metaColor = skin.secondary;
            }
            else if (!string.IsNullOrEmpty(errorMessage))
            {
                meta = errorMessage;
                metaColor = skin.accent;
            }
            else if (snapshot != null)
            {
                meta = snapshot.dateText + " · " + snapshot.updatedText + " 更新";
                metaColor = skin.secondary;
            }
            else
            {
                meta = "等待刷新";
                metaColor = skin.secondary;
            }
            DrawText(g, meta, 11.5f, FontStyle.Regular, metaColor,
                new RectangleF(x0, 43, right - x0 - 118, 20), StringAlignment.Near, StringAlignment.Center);

            if (snapshot != null && snapshot.aqi.HasValue)
            {
                string aqiText = string.Format("AQI {0} {1}", snapshot.aqi.Value, WmoWeather.AqiCategory(snapshot.aqi.Value));
                float pw2 = 112f;
                RectangleF pill = new RectangleF(right - pw2, 43, pw2, 20);
                FillRound(g, pill, 10, Color.FromArgb(40, skin.accent.R, skin.accent.G, skin.accent.B));
                DrawText(g, aqiText, 10.5f, FontStyle.Bold, skin.accent, pill, StringAlignment.Center, StringAlignment.Center);
            }

            if (snapshot == null)
            {
                string msg = loading ? "正在获取最新天气…" : (string.IsNullOrEmpty(errorMessage) ? "暂无天气数据" : errorMessage);
                DrawText(g, msg, 16f, FontStyle.Regular, skin.primary,
                    new RectangleF(x0, 100, CW - x0 * 2, 80), StringAlignment.Center, StringAlignment.Center);
                DrawText(g, "点击右上角刷新按钮重试，或右键打开菜单", 12f, FontStyle.Regular, skin.secondary,
                    new RectangleF(x0, 178, CW - x0 * 2, 30), StringAlignment.Center, StringAlignment.Center);
                DrawFooter(g, skin, x0, right);
                if (extensionExpanded) DrawExtensionPanel(g, skin, x0, right);
                return;
            }

            // main block
            int curTemp = (int)Math.Round(snapshot.currentTemp);
            DrawText(g, curTemp + "°", 56f, FontStyle.Bold, skin.primary,
                new RectangleF(x0 - 1, 63, 112, 68), StringAlignment.Near, StringAlignment.Center);
            DrawWeatherIcon(g, new RectangleF(x0 + 112, 64, 66, 66), snapshot.code, !snapshot.isDay, skin);

            float infoX = x0 + 196;
            float infoW = right - infoX;
            DrawText(g, WmoWeather.Text(snapshot.code), 17f, FontStyle.Bold, skin.primary,
                new RectangleF(infoX, 64, infoW, 24), StringAlignment.Near, StringAlignment.Center);
            DrawText(g, string.Format(CultureInfo.InvariantCulture, "体感 {0}° · 湿度 {1}%",
                (int)Math.Round(snapshot.feelsLike), snapshot.humidity),
                11.5f, FontStyle.Regular, skin.secondary,
                new RectangleF(infoX, 88, infoW, 18), StringAlignment.Near, StringAlignment.Center);
            string highLow = "";
            if (snapshot.daily.Count > 0)
                highLow = string.Format("最高 {0}° / 最低 {1}°", snapshot.daily[0].high, snapshot.daily[0].low);
            DrawText(g, highLow, 11.5f, FontStyle.Regular, skin.secondary,
                new RectangleF(infoX, 105, infoW, 18), StringAlignment.Near, StringAlignment.Center);
            string wind = string.Format(CultureInfo.InvariantCulture, "{0} {1}级 · {2:0} km/h",
                WmoWeather.WindDir(snapshot.windDeg), WmoWeather.WindLevel(snapshot.windSpeed), snapshot.windSpeed);
            DrawText(g, wind, 11.5f, FontStyle.Regular, skin.secondary,
                new RectangleF(infoX, 122, infoW, 18), StringAlignment.Near, StringAlignment.Center);

            // hourly panel
            RectangleF hourlyRect = new RectangleF(x0, 143, right - x0, 68);
            FillRound(g, hourlyRect, 14, skin.panelBg);
            int hCount = Math.Min(6, snapshot.hourly.Count);
            if (hCount > 0)
            {
                float cellW = (hourlyRect.Width - 12f) / 6f;
                for (int i = 0; i < hCount; i++)
                {
                    HourPoint hp = snapshot.hourly[i];
                    float cx = hourlyRect.X + 6f + cellW * (i + 0.5f);
                    DrawText(g, hp.label, 10.5f, FontStyle.Regular, skin.secondary,
                        new RectangleF(cx - cellW / 2f, 146, cellW, 15), StringAlignment.Center, StringAlignment.Center);
                    DrawWeatherIcon(g, new RectangleF(cx - 11f, 162, 22, 22), hp.code, hp.night, skin);
                    DrawText(g, hp.temp + "°", 12.5f, FontStyle.Bold, skin.primary,
                        new RectangleF(cx - cellW / 2f, 183, cellW, 16), StringAlignment.Center, StringAlignment.Center);
                    if (hp.precipProb >= 20)
                    {
                        DrawText(g, hp.precipProb + "%", 9.5f, FontStyle.Bold, ColorRain,
                            new RectangleF(cx - cellW / 2f, 197, cellW, 12), StringAlignment.Center, StringAlignment.Center);
                    }
                }
            }

            // daily panel
            RectangleF dailyRect = new RectangleF(x0, 219, right - x0, 50);
            FillRound(g, dailyRect, 14, skin.panelBg);
            int dCount = Math.Min(3, snapshot.daily.Count);
            if (dCount > 0)
            {
                float cellW = dailyRect.Width / 3f;
                for (int i = 0; i < dCount; i++)
                {
                    DayPoint dp = snapshot.daily[i];
                    float left = dailyRect.X + cellW * i;
                    if (i > 0)
                    {
                        using (Pen p = new Pen(Color.FromArgb(50, skin.primary.R, skin.primary.G, skin.primary.B), 1f))
                            g.DrawLine(p, left, dailyRect.Y + 12, left, dailyRect.Bottom - 12);
                    }
                    DrawText(g, Loc.CompactDay(dp.weekday), 12f, FontStyle.Bold, skin.primary,
                        new RectangleF(left + 10, dailyRect.Y + 1, 42, dailyRect.Height),
                        StringAlignment.Near, StringAlignment.Center);
                    DrawWeatherIcon(g, new RectangleF(left + cellW / 2f - 8, dailyRect.Y + 8, 22, 22), dp.code, false, skin);
                    DrawText(g, string.Format("{0}° / {1}°", dp.low, dp.high), 12f, FontStyle.Regular, skin.secondary,
                        new RectangleF(left + 60, dailyRect.Y + 1, cellW - 68, dailyRect.Height),
                        StringAlignment.Far, StringAlignment.Center);
                }
            }

            DrawFooter(g, skin, x0, right);
            if (extensionExpanded) DrawExtensionPanel(g, skin, x0, right);
        }

        private void DrawFooter(Graphics g, Skin skin, float x0, float right)
        {
            Color footColor = Color.FromArgb(150, skin.secondary.R, skin.secondary.G, skin.secondary.B);
            string footText = NormalizeDataSource(config.dataSource) == "xiaomi"
                ? "天气数据：小米天气 · 非官方接口"
                : "天气数据：Open-Meteo · CC BY 4.0";
            DrawText(g, footText, 9.5f, FontStyle.Regular, footColor,
                new RectangleF(x0, 278, 260, 14), StringAlignment.Near, StringAlignment.Center);
            string stepFooter = StepFooterText();
            string footRight = stepFooter != "" ? stepFooter : "右键菜单 · 可拖动";
            DrawText(g, footRight, 9.5f, FontStyle.Regular, footColor,
                new RectangleF(right - 140, 278, 140, 14), StringAlignment.Far, StringAlignment.Center);
        }

        protected override void OnLoad(EventArgs e)
        {
            base.OnLoad(e);
            StartStepListener();
            extensionExpanded = config != null && config.extensionExpanded;
            if (extensionExpanded)
            {
                StartExtensionMachineTimer();
                RefreshExtensionMachineAsync();
            }
            ClampAndUpdateSize(true);
        }
    }

    internal static class RuntimeLog
    {
        private static readonly object SyncRoot = new object();
        private const long MaxBytes = 2 * 1024 * 1024;
        internal static readonly string DirectoryPath = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "QingyuWeatherDesktop");
        internal static readonly string FilePath = Path.Combine(DirectoryPath, "runtime.log");

        internal static void Info(string category, string message)
        {
            Write("INFO", category, message, null);
        }

        internal static void Warn(string category, string message, Exception ex = null)
        {
            Write("WARN", category, message, ex);
        }

        internal static void Error(string category, string message, Exception ex = null)
        {
            Write("ERROR", category, message, ex);
        }

        private static void Write(string level, string category, string message, Exception ex)
        {
            try
            {
                lock (SyncRoot)
                {
                    Directory.CreateDirectory(DirectoryPath);
                    RotateIfNeeded();
                    StringBuilder sb = new StringBuilder();
                    sb.Append(DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss.fff"));
                    sb.Append(" [").Append(level).Append("] [").Append(category ?? "运行").Append("] ");
                    sb.Append(message ?? "");
                    if (ex != null)
                    {
                        sb.AppendLine();
                        sb.Append(ex.ToString());
                    }
                    sb.AppendLine();
                    File.AppendAllText(FilePath, sb.ToString(), Encoding.UTF8);
                }
            }
            catch { }
        }

        private static void RotateIfNeeded()
        {
            try
            {
                FileInfo fi = new FileInfo(FilePath);
                if (!fi.Exists || fi.Length < MaxBytes) return;
                // 达到 2 MB 后另存为带时间戳的日志，不删除历史日志。
                string stamp = DateTime.Now.ToString("yyyyMMdd-HHmmss");
                string backup = Path.Combine(DirectoryPath, "runtime-" + stamp + ".log");
                int suffix = 2;
                while (File.Exists(backup))
                {
                    backup = Path.Combine(DirectoryPath, "runtime-" + stamp + "-" + suffix + ".log");
                    suffix++;
                }
                File.Move(FilePath, backup);
            }
            catch { }
        }
    }

    static class Program
    {
        [DllImport("user32.dll")]
        private static extern bool SetProcessDPIAware();

        internal static void AppendCrashLog(string label, Exception ex)
        {
            try
            {
                string dir = RuntimeLog.DirectoryPath;
                Directory.CreateDirectory(dir);
                string text = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss") + " [" + (label ?? "错误") + "] " +
                    (ex == null ? "(无异常对象)" : ex.ToString()) + Environment.NewLine;
                File.AppendAllText(Path.Combine(dir, "crash.log"), text, Encoding.UTF8);
            }
            catch { }
            try { RuntimeLog.Error("崩溃", label ?? "错误", ex); } catch { }
        }

        [STAThread]
        static void Main()
        {
            RuntimeLog.Info("启动", "晴屿天气桌面组件启动 v" + typeof(Program).Assembly.GetName().Version.ToString(3) +
                " | 系统=" + Environment.OSVersion.VersionString +
                " | CLR=" + Environment.Version +
                " | 64位进程=" + Environment.Is64BitProcess);
            RuntimeLog.Info("启动", "程序路径=" + Application.ExecutablePath);
            string[] cmdArgs = Environment.GetCommandLineArgs();
            if (cmdArgs.Length > 1)
                RuntimeLog.Info("启动", "启动参数=" + string.Join(" ", cmdArgs, 1, cmdArgs.Length - 1));

            bool created;
            using (Mutex mutex = new Mutex(true, "QingyuWeatherDesktop_SingleInstance", out created))
            {
                if (!created)
                {
                    RuntimeLog.Warn("启动", "已有实例正在运行，本次启动退出");
                    return;
                }
                try { SetProcessDPIAware(); } catch { }
                try { ServicePointManager.SecurityProtocol = (SecurityProtocolType)(3072 | 768 | 192); } catch { }
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                Application.ThreadException += delegate(object sender, ThreadExceptionEventArgs e)
                {
                    AppendCrashLog("界面线程异常", e.Exception);
                    try
                    {
                        Loc.Show("晴屿天气遇到错误：" + (e.Exception != null ? e.Exception.Message : "未知错误") +
                            "\n当前城市与设置已保留，错误已记录到 runtime.log / crash.log。",
                            "晴屿天气", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                    }
                    catch { }
                };
                AppDomain.CurrentDomain.UnhandledException += delegate(object sender, UnhandledExceptionEventArgs e)
                {
                    AppendCrashLog("未处理异常", e.ExceptionObject as Exception);
                };
                Application.Run(new WidgetForm());
            }
            RuntimeLog.Info("退出", "进程已正常结束");
        }
    }
}