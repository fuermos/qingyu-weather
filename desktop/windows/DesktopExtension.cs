using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.Globalization;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Threading;
using System.Windows.Forms;

namespace QingyuWeatherDesktop
{
    /// <summary>
    /// 桌面扩展包：独立于主体天气/闹钟/主题逻辑，提供折叠式扩展面板所需的数据能力。
    /// 只有展开面板时才采样机器状态（5 秒一次），收起后停止采集。
    /// </summary>
    public class MachineStatus
    {
        public double CpuPercent;
        public ulong MemUsedMb;
        public ulong MemTotalMb;
        public ulong DiskFreeMb;
        public ulong DiskTotalMb;
        public TimeSpan Uptime;
        public DateTime SampledAt;
    }

    public class WalkingAdvice
    {
        public string Verdict = "暂不建议";
        public string Headline = "暂无散步建议";
        public string Detail = "";
        public string Sunrise = "--:--";
        public string Sunset = "--:--";
        public string Daylight = "";
        public bool HasSunTimes = false;

        public string SunLine()
        {
            if (!HasSunTimes) return "日出日落 · 当前数据源暂未提供";
            return "日出 " + Sunrise + " · 日落 " + Sunset +
                (string.IsNullOrEmpty(Daylight) ? "" : " · " + Daylight);
        }
    }

    public class RidingAdvice
    {
        public string Verdict = "暂不建议";
        public string Headline = "暂无骑行建议";
        public string Detail = "";
    }

    public static class MachineProbe
    {
        [StructLayout(LayoutKind.Sequential)]
        private struct FILETIME
        {
            public uint dwLowDateTime;
            public uint dwHighDateTime;
        }

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Auto)]
        private struct MEMORYSTATUSEX
        {
            public uint dwLength;
            public uint dwMemoryLoad;
            public ulong ullTotalPhys;
            public ulong ullAvailPhys;
            public ulong ullTotalPageFile;
            public ulong ullAvailPageFile;
            public ulong ullTotalVirtual;
            public ulong ullAvailVirtual;
            public ulong ullAvailExtendedVirtual;
        }

        [DllImport("kernel32.dll", SetLastError = true)]
        private static extern bool GetSystemTimes(out FILETIME idleTime, out FILETIME kernelTime, out FILETIME userTime);

        [DllImport("kernel32.dll", SetLastError = true)]
        private static extern bool GlobalMemoryStatusEx(ref MEMORYSTATUSEX lpBuffer);

        [DllImport("kernel32.dll")]
        private static extern ulong GetTickCount64();

        private struct CpuTimes
        {
            public ulong Idle;
            public ulong Kernel;
            public ulong User;
        }

        private static readonly object sync = new object();
        private static bool hasPrev;
        private static CpuTimes prevTimes;

        private static ulong ToUlong(FILETIME ft)
        {
            return ((ulong)ft.dwHighDateTime << 32) | ft.dwLowDateTime;
        }

        private static CpuTimes ReadCpuTimes()
        {
            FILETIME idle, kernel, user;
            CpuTimes t = new CpuTimes();
            if (GetSystemTimes(out idle, out kernel, out user))
            {
                t.Idle = ToUlong(idle);
                t.Kernel = ToUlong(kernel);
                t.User = ToUlong(user);
            }
            return t;
        }

        public static MachineStatus Sample()
        {
            MachineStatus s = new MachineStatus();
            lock (sync)
            {
                if (!hasPrev)
                {
                    prevTimes = ReadCpuTimes();
                    Thread.Sleep(120);
                }
                CpuTimes cur = ReadCpuTimes();
                ulong idleDelta = cur.Idle >= prevTimes.Idle ? cur.Idle - prevTimes.Idle : 0;
                ulong kernelDelta = cur.Kernel >= prevTimes.Kernel ? cur.Kernel - prevTimes.Kernel : 0;
                ulong userDelta = cur.User >= prevTimes.User ? cur.User - prevTimes.User : 0;
                ulong totalDelta = kernelDelta + userDelta;
                if (totalDelta > 0)
                {
                    double busy = (double)(totalDelta > idleDelta ? totalDelta - idleDelta : 0);
                    s.CpuPercent = Math.Max(0, Math.Min(100, busy * 100.0 / totalDelta));
                }
                prevTimes = cur;
                hasPrev = true;
            }

            MEMORYSTATUSEX mem = new MEMORYSTATUSEX();
            mem.dwLength = (uint)Marshal.SizeOf(typeof(MEMORYSTATUSEX));
            if (GlobalMemoryStatusEx(ref mem))
            {
                s.MemTotalMb = mem.ullTotalPhys / (1024UL * 1024UL);
                ulong availMb = mem.ullAvailPhys / (1024UL * 1024UL);
                s.MemUsedMb = s.MemTotalMb > availMb ? s.MemTotalMb - availMb : 0;
            }

            try
            {
                string root = Path.GetPathRoot(Environment.SystemDirectory);
                DriveInfo drive = new DriveInfo(root);
                if (drive.IsReady)
                {
                    s.DiskFreeMb = (ulong)(drive.AvailableFreeSpace / (1024L * 1024L));
                    s.DiskTotalMb = (ulong)(drive.TotalSize / (1024L * 1024L));
                }
            }
            catch
            {
            }
            try
            {
                s.Uptime = TimeSpan.FromMilliseconds(GetTickCount64());
            }
            catch
            {
                s.Uptime = TimeSpan.Zero;
            }
            s.SampledAt = DateTime.Now;
            return s;
        }

        public static string FormatGb(ulong mb)
        {
            double gb = mb / 1024.0;
            if (gb >= 100.0) return gb.ToString("0", CultureInfo.InvariantCulture) + " GB";
            return gb.ToString("0.0", CultureInfo.InvariantCulture) + " GB";
        }

        public static string FormatUptime(TimeSpan uptime)
        {
            if (uptime.TotalDays >= 1) return string.Format(CultureInfo.InvariantCulture, "{0}天{1}小时", (int)uptime.TotalDays, uptime.Hours);
            if (uptime.TotalHours >= 1) return string.Format(CultureInfo.InvariantCulture, "{0}小时{1}分", (int)uptime.TotalHours, uptime.Minutes);
            return Math.Max(1, uptime.Minutes) + "分钟";
        }
    }

    public static class DesktopExtensionLogic
    {
        private static int ParseClock(string raw)
        {
            if (string.IsNullOrEmpty(raw)) return -1;
            string text = raw.Trim();
            int t = text.IndexOf('T');
            if (t >= 0 && text.Length >= t + 6) text = text.Substring(t + 1, 5);
            string[] parts = text.Split(':');
            if (parts.Length < 2) return -1;
            int h, m;
            if (!int.TryParse(parts[0], NumberStyles.Integer, CultureInfo.InvariantCulture, out h)) return -1;
            if (!int.TryParse(parts[1].Length > 2 ? parts[1].Substring(0, 2) : parts[1], NumberStyles.Integer, CultureInfo.InvariantCulture, out m)) return -1;
            if (h < 0 || h > 23 || m < 0 || m > 59) return -1;
            return h * 60 + m;
        }

        private static string NormalizeClock(string raw)
        {
            int mins = ParseClock(raw);
            if (mins < 0) return "--:--";
            return string.Format(CultureInfo.InvariantCulture, "{0:00}:{1:00}", mins / 60, mins % 60);
        }

        private static string FormatClock(int mins)
        {
            int n = ((mins % 1440) + 1440) % 1440;
            return string.Format(CultureInfo.InvariantCulture, "{0:00}:{1:00}", n / 60, n % 60);
        }

        private static bool IsWetOrSevere(int code)
        {
            if (code == 45 || code == 48) return true;
            if (code >= 51 && code <= 67) return true;
            if (code >= 71 && code <= 77) return true;
            if (code >= 80 && code <= 99) return true;
            return false;
        }

        private static int HourOf(HourPoint hp, string currentTime)
        {
            if (hp.hour >= 0 && hp.hour <= 23) return hp.hour;
            if (hp.label == "现在" && currentTime != null && currentTime.Length >= 13)
            {
                int ch;
                if (int.TryParse(currentTime.Substring(11, 2), NumberStyles.Integer, CultureInfo.InvariantCulture, out ch)) return ch;
            }
            string digits = "";
            foreach (char c in hp.label ?? "")
            {
                if (c >= '0' && c <= '9') digits += c;
                else if (digits.Length > 0) break;
            }
            int h;
            if (int.TryParse(digits, NumberStyles.Integer, CultureInfo.InvariantCulture, out h) && h >= 0 && h <= 23) return h;
            return -1;
        }

        private static string ReasonFor(HourPoint hp, int temp, string verdict)
        {
            List<string> parts = new List<string>();
            parts.Add("气温 " + temp + "°");
            if (hp.precipProb >= 30) parts.Add("降水 " + hp.precipProb + "%");
            double wind = hp.windSpeed > 0 ? hp.windSpeed : 0;
            if (wind > 0)
            {
                if (wind <= 12) parts.Add("微风");
                else if (wind <= 25) parts.Add("风很轻");
                else if (wind <= 38) parts.Add("有风");
                else parts.Add("风偏大");
            }
            if (parts.Count == 0) parts.Add("天气条件适宜");
            return verdict + " · " + string.Join(" · ", parts.ToArray());
        }

        public static WalkingAdvice BuildWalkingAdvice(WeatherSnapshot snap, DateTime now)
        {
            WalkingAdvice result = new WalkingAdvice();
            if (snap == null)
            {
                result.Detail = "刷新天气后显示散步建议";
                return result;
            }

            DayPoint today = snap.daily != null && snap.daily.Count > 0 ? snap.daily[0] : null;
            DayPoint tomorrow = snap.daily != null && snap.daily.Count > 1 ? snap.daily[1] : null;
            int todaySunrise = ParseClock(today != null ? today.sunrise : null);
            int todaySunset = ParseClock(today != null ? today.sunset : null);
            bool hasTodaySun = todaySunrise >= 0 && todaySunset >= 0 && todaySunset > todaySunrise;
            result.Sunrise = NormalizeClock(today != null ? today.sunrise : null);
            result.Sunset = NormalizeClock(today != null ? today.sunset : null);
            result.HasSunTimes = hasTodaySun;
            if (hasTodaySun)
            {
                int daylight = todaySunset - todaySunrise;
                result.Daylight = "日照 " + (daylight / 60) + "小时" + (daylight % 60) + "分";
            }
            int sunrise = hasTodaySun ? todaySunrise : 6 * 60;
            int sunset = hasTodaySun ? todaySunset : 19 * 60;
            int tomorrowSunrise = ParseClock(tomorrow != null ? tomorrow.sunrise : null);
            if (tomorrowSunrise < 0) tomorrowSunrise = sunrise;
            int nowMin = now.Hour * 60 + now.Minute;

            if (snap.hourly == null || snap.hourly.Count == 0)
            {
                bool bad = IsWetOrSevere(snap.code) || snap.windSpeed > 40;
                result.Verdict = bad ? "暂不建议" : "可以散步";
                result.Headline = bad ? "当前暂不建议户外散步" : "当前可以出门走走";
                result.Detail = bad ? "有降水或风力偏大，建议室内活动" : string.Format(CultureInfo.InvariantCulture, "当前 {0}°，外出注意体感温度", (int)Math.Round(snap.currentTemp));
                return result;
            }

            int count = Math.Min(24, snap.hourly.Count);
            int[] minsArr = new int[count];
            int[] dayArr = new int[count];
            int[] scoreArr = new int[count];
            bool[] okArr = new bool[count];
            int prevMinutes = -1;
            int dayOffset = 0;
            for (int i = 0; i < count; i++)
            {
                HourPoint hp = snap.hourly[i];
                int h = HourOf(hp, snap.currentTime);
                if (h < 0)
                {
                    okArr[i] = false;
                    minsArr[i] = 0;
                    dayArr[i] = 0;
                    continue;
                }
                int mins = h * 60;
                if (i == 0)
                {
                    dayOffset = 0;
                }
                else if (mins < prevMinutes)
                {
                    dayOffset++;
                }
                prevMinutes = mins;
                minsArr[i] = mins;
                dayArr[i] = dayOffset;
                if (dayOffset > 1) continue;
                if (dayOffset == 0 && mins < nowMin) continue;
                int sunRise = dayOffset == 0 ? sunrise : tomorrowSunrise;
                int sunSet = dayOffset == 0 ? sunset : sunset;
                if (mins < sunRise || mins + 30 > sunSet) continue;
                if (IsWetOrSevere(hp.code)) continue;
                if (hp.precipProb >= 60) continue;
                if (hp.temp >= 36 || hp.temp <= -5) continue;
                double wind = hp.windSpeed > 0 ? hp.windSpeed : snap.windSpeed;
                if (wind > 50) continue;

                int score = 60;
                if (hp.temp >= 15 && hp.temp <= 26) score += 26;
                else if (hp.temp >= 10 && hp.temp <= 29) score += 12;
                else if (hp.temp >= 5 && hp.temp <= 32) score += 0;
                else score -= 18;
                if (wind <= 20) score += 8;
                else if (wind <= 35) score += 2;
                else score -= 14;
                if (hp.precipProb >= 35) score -= 12;
                int hour = mins / 60;
                bool midday = hour >= 11 && hour <= 15;
                bool sunny = hp.code == 0 || hp.code == 1;
                if (midday && sunny) score -= 10;
                if (hp.temp >= 30 && hour >= 11 && hour <= 16) score -= 16;
                if (mins <= sunRise + 120 || mins >= sunSet - 150) score += 6;
                if (score < 60) continue;
                okArr[i] = true;
                scoreArr[i] = score;
            }

            int best = -1;
            for (int i = 0; i < count; i++)
            {
                if (!okArr[i]) continue;
                if (best < 0 || scoreArr[i] > scoreArr[best] ||
                    (scoreArr[i] == scoreArr[best] && dayArr[i] * 1440 + minsArr[i] < dayArr[best] * 1440 + minsArr[best]))
                {
                    best = i;
                }
            }

            if (best >= 0)
            {
                int endIdx = best + 1 < count && okArr[best + 1] &&
                    dayArr[best + 1] == dayArr[best] && minsArr[best + 1] - minsArr[best] == 60
                    ? best + 1 : best;
                int startMin = minsArr[best];
                int endMin = Math.Min(minsArr[endIdx] + 60, dayArr[best] == 0 ? sunset : sunset);
                string dayLabel = dayArr[best] == 0 ? "今天" : "明天";
                HourPoint chosen = snap.hourly[best];
                result.Verdict = "适合散步";
                result.Headline = dayLabel + " " + FormatClock(startMin) + "–" + FormatClock(endMin) + " 散步";
                result.Detail = ReasonFor(chosen, chosen.temp, "优先时段");
                return result;
            }

            if (hasTodaySun && nowMin >= todaySunset)
            {
                result.Verdict = "今晚已过";
                result.Headline = "今天日落已过，明天再出门走走";
                result.Detail = "明天日出 " + NormalizeClock(tomorrow != null ? tomorrow.sunrise : null) +
                    (tomorrowSunrise >= 0 ? "，白天合适时段气温更舒适" : "");
                return result;
            }

            result.Verdict = "暂不建议";
            result.Headline = "今天暂不建议户外散步";
            if (IsWetOrSevere(snap.code) || (today != null && today.precipProb >= 50))
                result.Detail = "有降水，建议改为室内活动";
            else if (snap.windSpeed > 39)
                result.Detail = "风力较大，建议改为室内活动";
            else if (today != null && today.high >= 35)
                result.Detail = "午后气温过高，建议避开高温时段";
            else if (today != null && today.low <= -5)
                result.Detail = "气温过低，建议改为室内活动";
            else
                result.Detail = "剩余时段条件一般，建议选择更稳定时段或室内活动";
            return result;
        }

        public static RidingAdvice BuildRidingAdvice(WeatherSnapshot snap, DateTime now)
        {
            RidingAdvice result = new RidingAdvice();
            if (snap == null)
            {
                result.Detail = "刷新天气后显示骑行建议";
                return result;
            }

            DayPoint today = snap.daily != null && snap.daily.Count > 0 ? snap.daily[0] : null;
            DayPoint tomorrow = snap.daily != null && snap.daily.Count > 1 ? snap.daily[1] : null;
            int todaySunrise = ParseClock(today != null ? today.sunrise : null);
            int todaySunset = ParseClock(today != null ? today.sunset : null);
            bool hasTodaySun = todaySunrise >= 0 && todaySunset >= 0 && todaySunset > todaySunrise;
            int sunrise = hasTodaySun ? todaySunrise : 6 * 60;
            int sunset = hasTodaySun ? todaySunset : 19 * 60;
            int tomorrowSunrise = ParseClock(tomorrow != null ? tomorrow.sunrise : null);
            if (tomorrowSunrise < 0) tomorrowSunrise = sunrise;
            int tomorrowSunset = ParseClock(tomorrow != null ? tomorrow.sunset : null);
            if (tomorrowSunset < 0 || tomorrowSunset <= tomorrowSunrise) tomorrowSunset = sunset;
            int nowMin = now.Hour * 60 + now.Minute;

            if (snap.hourly == null || snap.hourly.Count == 0)
            {
                bool bad = IsWetOrSevere(snap.code) || snap.windSpeed > 35;
                result.Verdict = bad ? "暂不建议" : "适合骑行";
                result.Headline = bad ? "当前暂不建议骑摩托" : "当前可以骑车出发";
                result.Detail = bad
                    ? "有降水或风力偏大，请改乘其他交通"
                    : string.Format(CultureInfo.InvariantCulture, "当前 {0}°，骑行注意保暖与防风", (int)Math.Round(snap.currentTemp));
                return result;
            }

            int count = Math.Min(24, snap.hourly.Count);
            int[] minsArr = new int[count];
            int[] dayArr = new int[count];
            int[] scoreArr = new int[count];
            bool[] okArr = new bool[count];
            int prevMinutes = -1;
            int dayOffset = 0;
            for (int i = 0; i < count; i++)
            {
                HourPoint hp = snap.hourly[i];
                int h = HourOf(hp, snap.currentTime);
                if (h < 0)
                {
                    okArr[i] = false;
                    minsArr[i] = 0;
                    dayArr[i] = 0;
                    continue;
                }
                int mins = h * 60;
                if (i == 0)
                {
                    dayOffset = 0;
                }
                else if (mins < prevMinutes)
                {
                    dayOffset++;
                }
                prevMinutes = mins;
                minsArr[i] = mins;
                dayArr[i] = dayOffset;
                if (dayOffset > 1) continue;
                if (dayOffset == 0 && mins < nowMin) continue;
                int sunRise = dayOffset == 0 ? sunrise : tomorrowSunrise;
                int sunSet = dayOffset == 0 ? sunset : tomorrowSunset;
                // 骑行只在白天光线充足时推荐：日出后 1 小时到日落前 1 小时。
                if (mins < sunRise + 60 || mins + 60 > sunSet - 60) continue;
                if (IsWetOrSevere(hp.code)) continue;
                if (hp.precipProb >= 40) continue;
                if (hp.temp >= 36 || hp.temp <= 0) continue;
                double wind = hp.windSpeed > 0 ? hp.windSpeed : (snap.windSpeed > 0 ? snap.windSpeed : 0);
                if (wind > 35) continue;
                int? aqi = snap.aqi;
                if (aqi.HasValue && aqi.Value > 150) continue;

                int score = 72;
                if (hp.temp >= 15 && hp.temp <= 26) score += 18;
                else if (hp.temp >= 10 && hp.temp <= 29) score += 10;
                else if (hp.temp >= 5 && hp.temp <= 32) score += 0;
                else score -= 16;
                if (wind <= 15) score += 10;
                else if (wind <= 25) score += 4;
                else score -= 10;
                if (aqi.HasValue)
                {
                    if (aqi.Value <= 50) score += 8;
                    else if (aqi.Value <= 100) score += 2;
                    else score -= 12;
                }
                if (hp.precipProb <= 10) score += 6;
                else if (hp.precipProb >= 25) score -= 10;
                int hour = mins / 60;
                if (hp.temp >= 30 && hour >= 11 && hour <= 16) score -= 12;
                if (score < 68) continue;
                okArr[i] = true;
                scoreArr[i] = score;
            }

            int best = -1;
            for (int i = 0; i < count; i++)
            {
                if (!okArr[i]) continue;
                if (best < 0 || scoreArr[i] > scoreArr[best] ||
                    (scoreArr[i] == scoreArr[best] && dayArr[i] * 1440 + minsArr[i] < dayArr[best] * 1440 + minsArr[best]))
                {
                    best = i;
                }
            }

            if (best >= 0)
            {
                int endIdx = best + 1 < count && okArr[best + 1] &&
                    dayArr[best + 1] == dayArr[best] && minsArr[best + 1] - minsArr[best] == 60
                    ? best + 1 : best;
                int maxEnd = dayArr[best] == 0 ? sunset : tomorrowSunset;
                int startMin = minsArr[best];
                int endMin = Math.Min(minsArr[endIdx] + 60, maxEnd);
                string dayLabel = dayArr[best] == 0 ? "今天" : "明天";
                HourPoint chosen = snap.hourly[best];
                result.Verdict = "适合骑行";
                result.Headline = dayLabel + " " + FormatClock(startMin) + "–" + FormatClock(endMin) + " 骑摩托";
                result.Detail = ReasonFor(chosen, chosen.temp, "优先时段");
                return result;
            }

            if (hasTodaySun && nowMin >= todaySunset)
            {
                result.Verdict = "今晚已过";
                result.Headline = "今天日落已过，明天再骑车出发";
                result.Detail = "明天日出 " + NormalizeClock(tomorrow != null ? tomorrow.sunrise : null) + "，白天光线充足时再骑车";
                return result;
            }

            result.Verdict = "暂不建议";
            result.Headline = "今天暂不建议骑摩托";
            bool wetOrFog = IsWetOrSevere(snap.code) || (today != null && today.precipProb >= 40) ||
                (snap.hourly != null && snap.hourly.Any(h => IsWetOrSevere(h.code) || h.precipProb >= 40));
            if (wetOrFog)
                result.Detail = "有降水或大雾，骑摩托请改乘其他交通";
            else if (snap.windSpeed > 35)
                result.Detail = "风力较大，骑摩托请改乘其他交通";
            else if (today != null && today.high >= 35)
                result.Detail = "午后气温过高，建议避开高温时段";
            else if (today != null && today.low <= 0)
                result.Detail = "气温过低，骑摩托请改乘其他交通";
            else
                result.Detail = "剩余时段条件一般，建议改乘其他交通";
            return result;
        }
    }

    public partial class WidgetForm
    {
        private const float ExtensionPanelHeight = 220f;
        private bool extensionExpanded = false;
        private MachineStatus extensionMachine = null;
        private DateTime extensionMachineSampledAt = DateTime.MinValue;
        private bool extensionMachineBusy = false;
        private System.Windows.Forms.Timer extensionMachineTimer = null;

        private float LogicalWidgetHeight
        {
            get { return LH + (extensionExpanded ? ExtensionPanelHeight : 0f); }
        }

        private void ToggleExtensionPanel()
        {
            extensionExpanded = !extensionExpanded;
            config.extensionExpanded = extensionExpanded;
            SaveConfig();
            if (extensionExpanded)
            {
                StartExtensionMachineTimer();
                RefreshExtensionMachineAsync();
                RuntimeLog.Info("扩展", "展开桌面扩展面板");
            }
            else
            {
                StopExtensionMachineTimer();
                RuntimeLog.Info("扩展", "收起桌面扩展面板");
            }
            ClampAndUpdateSize(false);
            UpdateLayered();
        }

        private void StartExtensionMachineTimer()
        {
            if (extensionMachineTimer == null)
            {
                extensionMachineTimer = new System.Windows.Forms.Timer();
                extensionMachineTimer.Interval = 5000;
                extensionMachineTimer.Tick += delegate
                {
                    if (extensionExpanded) RefreshExtensionMachineAsync();
                };
            }
            extensionMachineTimer.Start();
        }

        private void StopExtensionMachineTimer()
        {
            if (extensionMachineTimer != null)
            {
                extensionMachineTimer.Stop();
                extensionMachineTimer.Dispose();
                extensionMachineTimer = null;
            }
        }

        private void RefreshExtensionMachineAsync()
        {
            if (extensionMachineBusy || !extensionExpanded) return;
            extensionMachineBusy = true;
            ThreadPool.QueueUserWorkItem(delegate
            {
                MachineStatus sampled = null;
                try { sampled = MachineProbe.Sample(); }
                catch { }
                SafeInvoke(delegate
                {
                    extensionMachineBusy = false;
                    if (sampled != null)
                    {
                        extensionMachine = sampled;
                        extensionMachineSampledAt = sampled.SampledAt;
                    }
                    if (extensionExpanded) UpdateLayered();
                });
            });
        }

        private void DrawExtensionPanel(Graphics g, Skin skin, float x0, float right)
        {
            float panelY = 298f;
            float panelH = ExtensionPanelHeight - 14f;
            RectangleF panel = new RectangleF(x0, panelY, right - x0, panelH);
            FillRound(g, panel, 14, skin.panelBg);

            float tx = x0 + 12f;
            float tw = right - x0 - 24f;
            DrawText(g, "扩展面板 · 散步、骑行、步数与机器", 9.5f, FontStyle.Bold, skin.accent,
                new RectangleF(tx, panelY + 6f, tw, 16f), StringAlignment.Near, StringAlignment.Center);

            WalkingAdvice advice = DesktopExtensionLogic.BuildWalkingAdvice(snapshot, DateTime.Now);
            Color verdictColor = advice.Verdict == "适合散步" ? skin.primary : skin.accent;
            float verdictW = Loc.IsEnglish ? 92f : 78f;
            DrawText(g, advice.Verdict, 11.5f, FontStyle.Bold, verdictColor,
                new RectangleF(tx, panelY + 22f, verdictW, 17f), StringAlignment.Near, StringAlignment.Center);
            DrawText(g, advice.Headline, 11.5f, FontStyle.Regular, skin.primary,
                new RectangleF(tx + verdictW, panelY + 22f, tw - verdictW, 17f), StringAlignment.Near, StringAlignment.Center);
            DrawText(g, advice.Detail, 9.5f, FontStyle.Regular, skin.secondary,
                new RectangleF(tx, panelY + 39f, tw, 14f), StringAlignment.Near, StringAlignment.Center);

            RidingAdvice riding = DesktopExtensionLogic.BuildRidingAdvice(snapshot, DateTime.Now);
            Color ridingColor = riding.Verdict == "适合骑行" ? skin.primary : skin.accent;
            DrawText(g, riding.Verdict, 11.5f, FontStyle.Bold, ridingColor,
                new RectangleF(tx, panelY + 58f, verdictW, 17f), StringAlignment.Near, StringAlignment.Center);
            DrawText(g, riding.Headline, 11.5f, FontStyle.Regular, skin.primary,
                new RectangleF(tx + verdictW, panelY + 58f, tw - verdictW, 17f), StringAlignment.Near, StringAlignment.Center);
            DrawText(g, riding.Detail, 9.5f, FontStyle.Regular, skin.secondary,
                new RectangleF(tx, panelY + 75f, tw, 14f), StringAlignment.Near, StringAlignment.Center);

            DrawText(g, advice.SunLine(), 10.5f, FontStyle.Regular, skin.secondary,
                new RectangleF(tx, panelY + 93f, tw, 15f), StringAlignment.Near, StringAlignment.Center);
            DrawText(g, StepDetailLine(), 10.5f, FontStyle.Regular, skin.primary,
                new RectangleF(tx, panelY + 109f, tw, 15f), StringAlignment.Near, StringAlignment.Center);

            using (Pen p = new Pen(Color.FromArgb(40, skin.primary.R, skin.primary.G, skin.primary.B), 1f))
                g.DrawLine(p, tx, panelY + 130f, right - 12f, panelY + 130f);

            if (extensionMachine == null)
            {
                DrawText(g, "机器状态采样中…", 10.5f, FontStyle.Regular, skin.primary,
                    new RectangleF(tx, panelY + 136f, tw, 17f), StringAlignment.Near, StringAlignment.Center);
                DrawText(g, "仅在展开时读取 CPU、内存与磁盘，收起后停止采集", 9.5f, FontStyle.Regular, skin.secondary,
                    new RectangleF(tx, panelY + 154f, tw, 15f), StringAlignment.Near, StringAlignment.Center);
                return;
            }
            int memPercent = extensionMachine.MemTotalMb > 0
                ? (int)Math.Round(extensionMachine.MemUsedMb * 100.0 / extensionMachine.MemTotalMb)
                : 0;
            DrawText(g, string.Format(CultureInfo.InvariantCulture,
                "CPU {0:0}% · 内存 {1:0.0}/{2:0.0} GB ({3}%)",
                extensionMachine.CpuPercent, extensionMachine.MemUsedMb / 1024.0,
                extensionMachine.MemTotalMb / 1024.0, memPercent),
                10.5f, FontStyle.Regular, skin.primary,
                new RectangleF(tx, panelY + 136f, tw, 17f), StringAlignment.Near, StringAlignment.Center);
            DrawText(g, "磁盘可用 " + MachineProbe.FormatGb(extensionMachine.DiskFreeMb) +
                " / " + MachineProbe.FormatGb(extensionMachine.DiskTotalMb) +
                " · 已运行 " + MachineProbe.FormatUptime(extensionMachine.Uptime),
                9.5f, FontStyle.Regular, skin.secondary,
                new RectangleF(tx, panelY + 154f, tw, 15f), StringAlignment.Near, StringAlignment.Center);
            DrawText(g, "仅在展开时每 5 秒更新，收起后停止采集", 8.5f, FontStyle.Regular,
                Color.FromArgb(150, skin.secondary.R, skin.secondary.G, skin.secondary.B),
                new RectangleF(tx, panelY + 171f, tw, 13f), StringAlignment.Near, StringAlignment.Center);
        }
    }
}