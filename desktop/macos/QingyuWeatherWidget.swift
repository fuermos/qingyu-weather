// 晴屿天气 · macOS 桌面组件
// 单文件 AppKit 应用；数据源 Open-Meteo（CC BY 4.0）；代码 MIT；内置字体 SIL OFL
// 构建：bash build.sh（需要 Xcode Command Line Tools 的 swiftc）

import Cocoa
import Foundation
import CoreGraphics

let BASE_W: CGFloat = 440
let BASE_H: CGFloat = 312
let CARD_W: CGFloat = 432
let CARD_H: CGFloat = 300

// 离线农历 + 二十四节气数据表（由 lunar-java MIT 生成，覆盖 1999–2060）。
let calendarStartYear = 1999
let calendarEndYear = 2060
let lunarData = "0216000749;0205000693;012404152B;021200052B;0201000A5B;012202155A;020900056A;0129071B55;0218000BA4;0207000B49;0126051A93;0214000A95;020300052D;0123040AAD;0210000AB5;01310915AA;02190005D2;0208000DA5;0128061D4A;0216000D4A;0205000C95;012504152E;0212000556;0201000AB5;01220215B2;02100006D2;0129060EA5;0217000725;020600064B;0126050C97;0213000CAB;020300055A;0123030AD6;0211000B69;0131111752;0219000B52;0208000B25;0128061A4B;0215000A4B;02040004AB;012405055B;02120005AD;0201000B6A;0122021B52;0210000D92;0130071D25;0217000D25;0206000A55;01260514AD;02140004B6;02020005B5;0123030DAA;0211000EC9;0201081E92;0219000E92;0208000D26;0128060A56;0215000A57;02040004D6;01240406D5;0212000755;0202000749"
let termData = "010601200204021903060321040504200506052106060622070707230808082309080923100910241108112312071222;010601210204021903050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100910241108112312071222;010601210204021903050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100910241108112312071222;010601210204021903050320040404200505052106050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100810241108112312071222;010601210204021903050320040404200505052006050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100810241108112212071222;010601200204021903050320040404190505052006050621070707220807082309070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903050321040504200505052106060621070707230807082309080923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810241108112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021903050320040504200505052106060621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810241108112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052006050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100710231107112212061221;010501200203021803050320040404190505052006050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050620070607220807082209070922100710231107112112061221;010501190203021803050320040404190505052006050621070607220807082209070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903050320040504200505052106060621070707230807082309070923100810231107112212071222;010501200204021903050320040404190505052006050620070607220807082209070922100710231107112112061221;010501190203021803050320040404190505052006050621070607220807082209070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903050320040404190505052006050620070607220807082209070922100710231107112112061221;010501190203021803050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021903050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903050320040404190505052006050620070607220807082209070922100710221106112112061221"
let lunarRecords = lunarData.split(separator: ";").map(String.init)
let termRecords = termData.split(separator: ";").map(String.init)
let termNames = [
    "小寒", "大寒", "立春", "雨水", "惊蛰", "春分", "清明", "谷雨",
    "立夏", "小满", "芒种", "夏至", "小暑", "大暑", "立秋", "处暑",
    "白露", "秋分", "寒露", "霜降", "立冬", "小雪", "大雪", "冬至",
]
let lunarMonthNames = ["正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"]
let lunarDayNames = [
    "", "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
    "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
    "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
]

func utcCalendar() -> Calendar {
    var cal = Calendar(identifier: .gregorian)
    cal.timeZone = TimeZone(secondsFromGMT: 0)!
    return cal
}

func utcDate(year: Int, month: Int, day: Int) -> Date? {
    var comps = DateComponents()
    comps.year = year
    comps.month = month
    comps.day = day
    return utcCalendar().date(from: comps)
}

struct City {
    var name: String
    var lat: Double
    var lon: Double
}

struct HourPoint {
    let label: String
    let temp: Int
    let code: Int
    let precipProb: Int
    let night: Bool
    let hour: Int
    let windSpeed: Double

    init(label: String, temp: Int, code: Int, precipProb: Int, night: Bool, hour: Int = -1, windSpeed: Double = 0) {
        self.label = label
        self.temp = temp
        self.code = code
        self.precipProb = precipProb
        self.night = night
        self.hour = hour
        self.windSpeed = windSpeed
    }
}

struct DayPoint {
    let weekday: String
    let code: Int
    let high: Int
    let low: Int
    let precipProb: Int
    let sunrise: String
    let sunset: String

    init(weekday: String, code: Int, high: Int, low: Int, precipProb: Int, sunrise: String = "", sunset: String = "") {
        self.weekday = weekday
        self.code = code
        self.high = high
        self.low = low
        self.precipProb = precipProb
        self.sunrise = sunrise
        self.sunset = sunset
    }
}

struct WeatherSnapshot {
    let cityName: String
    let currentTemp: Double
    let feelsLike: Double
    let humidity: Int
    let code: Int
    let isDay: Bool
    let windSpeed: Double
    let windDeg: Double
    let currentTime: String
    let updatedText: String
    let dateText: String
    let aqi: Int?
    let hourly: [HourPoint]
    let daily: [DayPoint]
}

struct AppConfig {
    var cities: [City] = [
        City(name: "长沙", lat: 28.23, lon: 112.94),
        City(name: "北京", lat: 39.90, lon: 116.40),
        City(name: "上海", lat: 31.23, lon: 121.47),
        City(name: "广州", lat: 23.13, lon: 113.26),
        City(name: "深圳", lat: 22.54, lon: 114.06),
        City(name: "成都", lat: 30.57, lon: 104.07),
        City(name: "杭州", lat: 30.27, lon: 120.15),
        City(name: "武汉", lat: 30.59, lon: 114.31),
    ]
    var cityIndex: Int = 0
    var skin: Int = 0
    var font: Int = 0
    var size: Int = 1
    var x: Double? = nil
    var y: Double? = nil
    // 旧版本遗留字段，仅用于兼容旧配置；组件现固定为桌面层，不再置顶。
    var alwaysOnTop: Bool = false
    var opacity: Int = 100
    var refreshMinutes: Int = 30
    var weatherAlarmEnabled: Bool = false
    var weatherAlarmTime: String = "07:00"
    var weatherAlarmRepeat: String = "daily"
    var weatherAlarmLastFired: String = ""
    var extensionExpanded: Bool = false
    var language: String = "zh"
}

func normalizeAlarmTime(_ raw: String?) -> String? {
    let trimmed = (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
    let parts = trimmed.split(separator: ":", omittingEmptySubsequences: false)
    guard parts.count == 2, let h = Int(parts[0]), let m = Int(parts[1]),
          h >= 0, h <= 23, m >= 0, m <= 59 else { return nil }
    return String(format: "%02d:%02d", h, m)
}

func normalizeAlarmRepeat(_ raw: String?) -> String {
    let value = raw ?? "daily"
    return ["daily", "weekdays", "weekend"].contains(value) ? value : "daily"
}

func alarmRepeatLabel(_ rule: String) -> String {
    switch normalizeAlarmRepeat(rule) {
    case "weekdays": return "工作日"
    case "weekend": return "周末"
    default: return "每天"
    }
}

/// Calendar weekday: 1 = 周日, 2 = 周一 ... 7 = 周六。
func alarmRepeatMatches(_ rule: String, weekday: Int) -> Bool {
    switch normalizeAlarmRepeat(rule) {
    case "weekdays": return weekday >= 2 && weekday <= 6
    case "weekend": return weekday == 1 || weekday == 7
    default: return true
    }
}

func alarmKey(_ date: Date) -> String {
    let f = DateFormatter()
    f.locale = Locale(identifier: "en_US_POSIX")
    f.dateFormat = "yyyy-MM-dd HH:mm"
    return f.string(from: date)
}

func computeNextWeatherAlarm(now: Date, time: String, repeatRule: String, lastFired: String) -> Date? {
    let norm = normalizeAlarmTime(time) ?? "07:00"
    let parts = norm.split(separator: ":").compactMap { Int($0) }
    guard parts.count == 2 else { return nil }
    let cal = Calendar.current
    let start = cal.startOfDay(for: now)
    for i in 0...8 {
        guard let day = cal.date(byAdding: .day, value: i, to: start) else { continue }
        var comps = cal.dateComponents([.year, .month, .day], from: day)
        comps.hour = parts[0]
        comps.minute = parts[1]
        comps.second = 0
        guard let candidate = cal.date(from: comps), candidate > now else { continue }
        if !alarmRepeatMatches(repeatRule, weekday: cal.component(.weekday, from: candidate)) { continue }
        if alarmKey(candidate) == lastFired { continue }
        return candidate
    }
    return nil
}

func alarmGreeting(_ hour: Int) -> String {
    if Loc.isEnglish {
        if hour >= 5 && hour <= 11 { return "Good morning" }
        if hour >= 12 && hour <= 13 { return "Good noon" }
        if hour >= 14 && hour <= 17 { return "Good afternoon" }
        if hour >= 18 && hour <= 22 { return "Good evening" }
        return "Good night"
    }
    switch hour {
    case 5...8: return "早上好"
    case 9...11: return "上午好"
    case 12...13: return "中午好"
    case 14...17: return "下午好"
    case 18...22: return "晚上好"
    default: return "夜深了"
    }
}

func buildWeatherAlarmText(_ snap: WeatherSnapshot?, cityName: String, now: Date) -> String {
    if Loc.isEnglish {
        let h = Calendar.current.component(.hour, from: now)
        let greeting = alarmGreeting(h)
        guard let snap = snap else {
            return "\(greeting). No fresh weather data yet — please open Qingyu Weather."
        }
        var text = "\(greeting). \(cityName) today: \(Loc.T(wmoText(snap.code)))"
        let current = Int(snap.currentTemp.rounded())
        if let today = snap.daily.first {
            text += ", low \(today.low) to high \(today.high) degrees, currently \(current) degrees"
            var maxProb = today.precipProb
            for hp in snap.hourly { maxProb = max(maxProb, hp.precipProb) }
            if maxProb >= 50 { text += ". There is about a \(maxProb)% chance of precipitation — take an umbrella" }
        } else {
            text += ". Currently \(current) degrees"
            if snap.humidity > 0 { text += ", humidity \(snap.humidity)%" }
        }
        return text + ". Have a good day."
    }
    let hour = Calendar.current.component(.hour, from: now)
    var text = alarmGreeting(hour) + "，"
    guard let snap = snap else {
        return text + "暂时没有最新的天气数据，请打开晴屿天气查看。"
    }
    text += cityName + "今天" + wmoText(snap.code)
    let current = Int(snap.currentTemp.rounded())
    if let today = snap.daily.first {
        text += "，气温\(today.low)到\(today.high)度，当前\(current)度"
        var maxProb = today.precipProb
        for hp in snap.hourly { maxProb = max(maxProb, hp.precipProb) }
        if maxProb >= 50 { text += "，降水概率约\(maxProb)%，出门记得带伞" }
    } else {
        text += "，当前气温\(current)度"
        if snap.humidity > 0 { text += "，湿度\(snap.humidity)%" }
    }
    return text + "。祝你今天顺利。"
}

func rgba(_ r: Int, _ g: Int, _ b: Int, _ a: CGFloat = 1) -> NSColor {
    return NSColor(srgbRed: CGFloat(r) / 255.0, green: CGFloat(g) / 255.0, blue: CGFloat(b) / 255.0, alpha: a)
}

struct Skin {
    let name: String
    let top: NSColor
    let bottom: NSColor
    let border: NSColor
    let primary: NSColor
    let secondary: NSColor
    let accent: NSColor
    let panel: NSColor
    let hover: NSColor
    let pattern: String
    let patternColor: NSColor
}

enum Skins {
    static let all: [Skin] = [
        Skin(name: "深色玻璃", top: rgba(24, 32, 48, 0.93), bottom: rgba(18, 26, 40, 0.93), border: rgba(255, 255, 255, 0.10), primary: rgba(255, 255, 255), secondary: rgba(196, 208, 226, 0.86), accent: rgba(112, 178, 255), panel: rgba(255, 255, 255, 0.075), hover: rgba(255, 255, 255, 0.13), pattern: "none", patternColor: rgba(255, 255, 255, 0.0)),
        Skin(name: "浅色卡片", top: rgba(252, 254, 255, 0.96), bottom: rgba(246, 251, 252, 0.96), border: rgba(24, 44, 74, 0.16), primary: rgba(24, 38, 60), secondary: rgba(96, 114, 138), accent: rgba(62, 124, 255), panel: rgba(20, 50, 100, 0.065), hover: rgba(20, 50, 100, 0.08), pattern: "none", patternColor: rgba(255, 255, 255, 0.0)),
        Skin(name: "暖阳橘", top: rgba(255, 246, 230, 0.96), bottom: rgba(252, 234, 208, 0.96), border: rgba(196, 124, 40, 0.24), primary: rgba(82, 46, 18), secondary: rgba(140, 100, 64), accent: rgba(240, 138, 45), panel: rgba(240, 138, 45, 0.12), hover: rgba(240, 138, 45, 0.14), pattern: "none", patternColor: rgba(255, 255, 255, 0.0)),
        Skin(name: "深海蓝", top: rgba(16, 46, 90, 0.94), bottom: rgba(10, 32, 68, 0.94), border: rgba(118, 178, 255, 0.28), primary: rgba(255, 255, 255), secondary: rgba(196, 216, 244, 0.86), accent: rgba(88, 168, 255), panel: rgba(255, 255, 255, 0.085), hover: rgba(255, 255, 255, 0.13), pattern: "none", patternColor: rgba(255, 255, 255, 0.0)),
        Skin(name: "极简灰", top: rgba(242, 244, 248, 0.96), bottom: rgba(232, 235, 241, 0.96), border: rgba(70, 80, 96, 0.16), primary: rgba(34, 40, 48), secondary: rgba(104, 112, 124), accent: rgba(76, 92, 114), panel: rgba(70, 80, 96, 0.075), hover: rgba(70, 80, 96, 0.10), pattern: "none", patternColor: rgba(255, 255, 255, 0.0)),
        Skin(name: "赛博霓虹", top: rgba(16, 10, 40, 0.97), bottom: rgba(58, 10, 80, 0.97), border: rgba(255, 90, 225, 0.55), primary: rgba(255, 255, 255), secondary: rgba(205, 215, 255, 0.90), accent: rgba(72, 240, 255), panel: rgba(90, 235, 255, 0.10), hover: rgba(120, 235, 255, 0.14), pattern: "grid", patternColor: rgba(72, 235, 255, 0.22)),
        Skin(name: "林境冒险", top: rgba(12, 42, 34, 0.97), bottom: rgba(22, 66, 44, 0.97), border: rgba(206, 176, 104, 0.48), primary: rgba(246, 250, 240), secondary: rgba(190, 218, 192, 0.90), accent: rgba(244, 202, 96), panel: rgba(255, 255, 255, 0.08), hover: rgba(255, 255, 255, 0.12), pattern: "orbs", patternColor: rgba(246, 210, 120, 0.20)),
        Skin(name: "精灵乐园", top: rgba(198, 232, 255, 0.97), bottom: rgba(255, 246, 214, 0.97), border: rgba(255, 255, 255, 0.75), primary: rgba(26, 54, 96), secondary: rgba(76, 102, 140), accent: rgba(255, 92, 108), panel: rgba(255, 255, 255, 0.48), hover: rgba(255, 255, 255, 0.60), pattern: "dots", patternColor: rgba(255, 255, 255, 0.52)),
        Skin(name: "史诗符文", top: rgba(32, 24, 20, 0.98), bottom: rgba(62, 36, 18, 0.98), border: rgba(214, 166, 84, 0.52), primary: rgba(252, 240, 214), secondary: rgba(206, 174, 128, 0.90), accent: rgba(255, 176, 72), panel: rgba(255, 200, 120, 0.09), hover: rgba(255, 220, 160, 0.12), pattern: "runes", patternColor: rgba(255, 190, 90, 0.24)),
        Skin(name: "粉彩少女", top: rgba(255, 228, 242, 0.97), bottom: rgba(238, 228, 255, 0.97), border: rgba(255, 255, 255, 0.75), primary: rgba(92, 52, 94), secondary: rgba(138, 102, 148), accent: rgba(255, 100, 170), panel: rgba(255, 255, 255, 0.50), hover: rgba(255, 255, 255, 0.62), pattern: "bubbles", patternColor: rgba(255, 170, 220, 0.42)),
        Skin(name: "国风青瓷", top: rgba(247, 242, 228, 0.98), bottom: rgba(226, 236, 224, 0.98), border: rgba(120, 152, 132, 0.42), primary: rgba(42, 46, 40), secondary: rgba(108, 116, 100), accent: rgba(60, 128, 108), panel: rgba(64, 110, 92, 0.10), hover: rgba(64, 110, 92, 0.10), pattern: "ink", patternColor: rgba(70, 104, 90, 0.22)),
    ]
}

func wmoText(_ code: Int) -> String {
    let map: [Int: String] = [
        0: "晴", 1: "晴间多云", 2: "多云", 3: "阴", 45: "雾", 48: "雾凇",
        51: "小毛毛雨", 53: "毛毛雨", 55: "浓毛毛雨", 56: "冻毛毛雨", 57: "强冻毛毛雨",
        61: "小雨", 63: "中雨", 65: "大雨", 66: "冻雨", 67: "强冻雨",
        71: "小雪", 73: "中雪", 75: "大雪", 77: "雪粒", 80: "阵雨", 81: "强阵雨",
        82: "暴雨", 85: "阵雪", 86: "强阵雪", 95: "雷阵雨", 96: "雷暴伴冰雹", 99: "强雷暴伴冰雹",
    ]
    return map[code] ?? "多云"
}

func wmoCategory(_ code: Int) -> String {
    if code == 0 { return "clear" }
    if code == 1 || code == 2 { return "partly" }
    if code == 3 { return "cloudy" }
    if code == 45 || code == 48 { return "fog" }
    if [51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82].contains(code) { return "rain" }
    if [71, 73, 75, 77, 85, 86].contains(code) { return "snow" }
    if [95, 96, 99].contains(code) { return "thunder" }
    return "cloudy"
}

func weatherEmoji(_ code: Int, _ isNight: Bool) -> String {
    switch wmoCategory(code) {
    case "clear": return isNight ? "🌙" : "☀️"
    case "partly": return isNight ? "☁️" : "🌤️"
    case "cloudy": return "☁️"
    case "fog": return "🌫️"
    case "rain": return "🌧️"
    case "snow": return "🌨️"
    case "thunder": return "⛈️"
    default: return "☁️"
    }
}

func aqiCategory(_ aqi: Int) -> String {
    if aqi <= 50 { return "优" }
    if aqi <= 100 { return "良" }
    if aqi <= 150 { return "轻度污染" }
    if aqi <= 200 { return "中度污染" }
    if aqi <= 300 { return "重度污染" }
    return "严重污染"
}

func windDir(_ deg: Double) -> String {
    let d = ((deg.truncatingRemainder(dividingBy: 360)) + 360).truncatingRemainder(dividingBy: 360)
    if d >= 337.5 || d < 22.5 { return "北风" }
    if d < 67.5 { return "东北风" }
    if d < 112.5 { return "东风" }
    if d < 157.5 { return "东南风" }
    if d < 202.5 { return "南风" }
    if d < 247.5 { return "西南风" }
    if d < 292.5 { return "西风" }
    return "西北风"
}

func windLevel(_ kmh: Double) -> Int {
    let steps: [Double] = [1, 6, 12, 20, 29, 39, 50, 62, 75, 89, 103, 118]
    for (i, s) in steps.enumerated() {
        if kmh < s { return i }
    }
    return 12
}

func weekdayCn(_ date: Date) -> String {
    let arr = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"]
    let idx = Calendar.current.component(.weekday, from: date) - 1
    return arr[max(0, min(6, idx))]
}

struct LunarInfo {
    let month: Int
    let day: Int
    let leap: Bool
    let lastDay: Bool
    let text: String
}

func lunarInfo(year: Int, month: Int, day: Int) -> LunarInfo? {
    guard year >= calendarStartYear, year <= calendarEndYear,
          let target = utcDate(year: year, month: month, day: day) else { return nil }
    var lunarYear = year
    var rec = lunarRecords[lunarYear - calendarStartYear]
    var cnyMonth = Int(rec.prefix(2)) ?? 0
    var cnyDay = Int(rec.dropFirst(2).prefix(2)) ?? 0
    guard let cnyThisYear = utcDate(year: lunarYear, month: cnyMonth, day: cnyDay) else { return nil }
    if target < cnyThisYear {
        lunarYear = year - 1
        guard lunarYear >= calendarStartYear else { return nil }
        rec = lunarRecords[lunarYear - calendarStartYear]
        cnyMonth = Int(rec.prefix(2)) ?? 0
        cnyDay = Int(rec.dropFirst(2).prefix(2)) ?? 0
    }
    guard let cny = utcDate(year: lunarYear, month: cnyMonth, day: cnyDay) else { return nil }
    let cal = utcCalendar()
    guard var offset = cal.dateComponents([.day], from: cny, to: target).day else { return nil }
    let chars = Array(rec)
    guard chars.count >= 10 else { return nil }
    let leap = Int(String(chars[4..<6])) ?? 0
    let mask = Int(String(chars[6..<10]), radix: 16) ?? 0
    var idx = 0
    for m in 1...12 {
        var len = ((mask >> idx) & 1) != 0 ? 30 : 29
        if offset < len {
            guard offset >= 0, offset + 1 < lunarDayNames.count else { return nil }
            return LunarInfo(
                month: m, day: offset + 1, leap: false,
                lastDay: m == 12 && offset + 1 == len,
                text: "农历\(lunarMonthNames[m - 1])月\(lunarDayNames[offset + 1])"
            )
        }
        offset -= len
        idx += 1
        if leap == m {
            len = ((mask >> idx) & 1) != 0 ? 30 : 29
            if offset < len {
                guard offset >= 0, offset + 1 < lunarDayNames.count else { return nil }
                return LunarInfo(
                    month: m, day: offset + 1, leap: true,
                    lastDay: m == 12 && offset + 1 == len,
                    text: "农历闰\(lunarMonthNames[m - 1])月\(lunarDayNames[offset + 1])"
                )
            }
            offset -= len
            idx += 1
        }
    }
    return nil
}

func lunarText(year: Int, month: Int, day: Int) -> String {
    return lunarInfo(year: year, month: month, day: day)?.text ?? ""
}

// 当天节日：公历节日 + 农历传统节日；同日多个节日用「、」连接。
func festivalText(year: Int, month: Int, day: Int) -> String {
    var names: [String] = []
    switch month * 100 + day {
    case 101: names.append("元旦")
    case 214: names.append("情人节")
    case 308: names.append("妇女节")
    case 312: names.append("植树节")
    case 501: names.append("劳动节")
    case 504: names.append("青年节")
    case 601: names.append("儿童节")
    case 910: names.append("教师节")
    case 1001: names.append("国庆节")
    case 1224: names.append("平安夜")
    case 1225: names.append("圣诞节")
    default: break
    }
    if let info = lunarInfo(year: year, month: month, day: day) {
        if !info.leap {
            switch info.month * 100 + info.day {
            case 101: names.append("春节")
            case 115: names.append("元宵节")
            case 505: names.append("端午节")
            case 707: names.append("七夕节")
            case 815: names.append("中秋节")
            case 909: names.append("重阳节")
            case 1208: names.append("腊八节")
            default: break
            }
        }
        if info.lastDay { names.append("除夕") }
    }
    return names.joined(separator: "、")
}

// 仅在当天交节气时返回节气名，非节气日返回空。
func solarTerm(year: Int, month: Int, day: Int) -> String {
    guard year >= calendarStartYear, year <= calendarEndYear else { return "" }
    let rec = termRecords[year - calendarStartYear]
    let chars = Array(rec)
    guard chars.count >= 96 else { return "" }
    let key = month * 100 + day
    for i in 0..<24 {
        let start = i * 4
        let v = Int(String(chars[start..<(start + 4)])) ?? 0
        if v == key { return termNames[i] }
        if v > key { break }
    }
    return ""
}

func dateLineText(year: Int, month: Int, day: Int) -> String {
    var comps = DateComponents()
    comps.year = year; comps.month = month; comps.day = day
    let date = Calendar.current.date(from: comps)
    let fest = festivalText(year: year, month: month, day: day)
    if Loc.isEnglish {
        var parts: [String] = []
        if !fest.isEmpty {
            parts.append("\(Loc.T(fest)) (\(Loc.monthShort(month)) \(day))")
        } else {
            let names = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"]
            let idx = date.map { Calendar.current.component(.weekday, from: $0) - 1 } ?? 0
            let name = (idx >= 0 && idx < names.count) ? names[idx] : ""
            parts.append("\(Loc.monthShort(month)) \(day) \(name)".trimmingCharacters(in: .whitespaces))
        }
        if let info = lunarInfo(year: year, month: month, day: day) {
            parts.append("Lunar \(info.leap ? "leap " : "")\(info.month)/\(info.day)")
        }
        let term = solarTerm(year: year, month: month, day: day)
        if !term.isEmpty { parts.append(Loc.Term(term)) }
        return parts.joined(separator: " · ")
    }
    let wd = date.map { weekdayCn($0) } ?? ""
    var parts: [String] = []
    if !fest.isEmpty {
        parts.append("\(month)月\(day)日 \(fest)")
    } else {
        var base = "\(month)月\(day)日"
        if !wd.isEmpty { base += " \(wd)" }
        parts.append(base)
    }
    let lunar = lunarText(year: year, month: month, day: day)
    if !lunar.isEmpty { parts.append(lunar) }
    let term = solarTerm(year: year, month: month, day: day)
    if !term.isEmpty { parts.append(term) }
    return parts.joined(separator: " · ")
}

func numValue(_ v: Any?) -> Double? {
    if let n = v as? NSNumber { return n.doubleValue }
    if let d = v as? Double { return d }
    if let i = v as? Int { return Double(i) }
    return nil
}

func intValue(_ v: Any?, _ def: Int = 0) -> Int {
    return Int((numValue(v) ?? Double(def)).rounded())
}

func strValue(_ v: Any?, _ def: String = "") -> String {
    return (v as? String) ?? def
}

func arrayValue(_ arr: [Any]?, _ idx: Int) -> Any? {
    guard let arr = arr, idx >= 0, idx < arr.count else { return nil }
    return arr[idx]
}

func parseWeather(city: City, weather: [String: Any], air: [String: Any]?) throws -> WeatherSnapshot {
    guard let cur = weather["current"] as? [String: Any] else {
        throw NSError(domain: "QingyuWeather", code: 1, userInfo: [NSLocalizedDescriptionKey: "天气数据缺少 current"])
    }
    let curTemp = numValue(cur["temperature_2m"]) ?? 0
    let feels = numValue(cur["apparent_temperature"]) ?? curTemp
    let humidity = intValue(cur["relative_humidity_2m"])
    let code = intValue(cur["weather_code"])
    let isDay = intValue(cur["is_day"], 1) != 0
    let windSpeed = numValue(cur["wind_speed_10m"]) ?? 0
    let windDeg = numValue(cur["wind_direction_10m"]) ?? 0
    let currentTime = strValue(cur["time"])

    var aqi: Int? = nil
    if let airCur = air?["current"] as? [String: Any], let a = numValue(airCur["us_aqi"]) {
        aqi = Int(a.rounded())
    }

    var hourly: [HourPoint] = []
    if let hourlyDict = weather["hourly"] as? [String: Any],
       let times = hourlyDict["time"] as? [Any] {
        let temps = hourlyDict["temperature_2m"] as? [Any]
        let codes = hourlyDict["weather_code"] as? [Any]
        let probs = hourlyDict["precipitation_probability"] as? [Any]
        let winds = hourlyDict["wind_speed_10m"] as? [Any]
        let prefix = currentTime.count >= 13 ? String(currentTime.prefix(13)) : ""
        var start = -1
        for (i, t) in times.enumerated() {
            let ts = strValue(t)
            if !prefix.isEmpty && String(ts.prefix(13)) == prefix {
                start = i
                break
            }
        }
        if start < 0 { start = 0 }
        for k in 0..<24 {
            let idx = start + k
            if idx >= times.count { break }
            let t = strValue(times[idx])
            let hour: Int
            if t.count >= 13 {
                hour = Int(String(t.dropFirst(11).prefix(2))) ?? 0
            } else {
                hour = 0
            }
            hourly.append(HourPoint(
                label: k == 0 ? "现在" : "\(hour)时",
                temp: intValue(arrayValue(temps, idx)),
                code: intValue(arrayValue(codes, idx)),
                precipProb: intValue(arrayValue(probs, idx)),
                night: hour < 6 || hour >= 18,
                hour: hour,
                windSpeed: numValue(arrayValue(winds, idx)) ?? 0
            ))
        }
    }

    var daily: [DayPoint] = []
    if let dailyDict = weather["daily"] as? [String: Any],
       let times = dailyDict["time"] as? [Any] {
        let codes = dailyDict["weather_code"] as? [Any]
        let highs = dailyDict["temperature_2m_max"] as? [Any]
        let lows = dailyDict["temperature_2m_min"] as? [Any]
        let probs = dailyDict["precipitation_probability_max"] as? [Any]
        let sunrises = dailyDict["sunrise"] as? [Any]
        let sunsets = dailyDict["sunset"] as? [Any]
        for i in 0..<3 {
            if i >= times.count { break }
            let label = i == 0 ? "今天" : (i == 1 ? "明天" : "后天")
            daily.append(DayPoint(
                weekday: label,
                code: intValue(arrayValue(codes, i)),
                high: intValue(arrayValue(highs, i)),
                low: intValue(arrayValue(lows, i)),
                precipProb: intValue(arrayValue(probs, i)),
                sunrise: strValue(arrayValue(sunrises, i)),
                sunset: strValue(arrayValue(sunsets, i))
            ))
        }
    }

    var updatedText = ""
    var dateText = ""
    if currentTime.count >= 16 {
        updatedText = String(currentTime.dropFirst(11).prefix(5))
    }
    let datePart = String(currentTime.prefix(10))
    let pieces = datePart.split(separator: "-")
    if pieces.count == 3, let y = Int(String(pieces[0])), let m = Int(String(pieces[1])), let d = Int(String(pieces[2])) {
        dateText = dateLineText(year: y, month: m, day: d)
    }
    if updatedText.isEmpty {
        let f = DateFormatter(); f.dateFormat = "HH:mm"
        updatedText = f.string(from: Date())
    }
    if dateText.isEmpty {
        let comps = Calendar.current.dateComponents([.year, .month, .day], from: Date())
        dateText = dateLineText(year: comps.year ?? 2026, month: comps.month ?? 1, day: comps.day ?? 1)
    }

    return WeatherSnapshot(
        cityName: city.name, currentTemp: curTemp, feelsLike: feels, humidity: humidity,
        code: code, isDay: isDay, windSpeed: windSpeed, windDeg: windDeg,
        currentTime: currentTime, updatedText: updatedText, dateText: dateText,
        aqi: aqi, hourly: hourly, daily: daily
    )
}

final class WidgetWindow: NSWindow {
    override var canBecomeKey: Bool { return true }
    override var canBecomeMain: Bool { return false }
}

struct HitRegion {
    let id: String
    let rect: CGRect
}

final class WidgetView: NSView {
    weak var controller: WidgetController?

    private var buttons: [HitRegion] = []
    private var hoverId: String = ""
    private var pressedId: String = ""
    private var dragging = false
    private var dragMoved = false
    private var dragStartMouse = NSPoint.zero
    private var dragStartOrigin = NSPoint.zero
    private var tracking: NSTrackingArea?

    override var isFlipped: Bool { return true }
    override var acceptsFirstResponder: Bool { return true }
    override func acceptsFirstMouse(for event: NSEvent?) -> Bool { return true }

    override func updateTrackingAreas() {
        super.updateTrackingAreas()
        if let t = tracking { removeTrackingArea(t) }
        let area = NSTrackingArea(rect: bounds, options: [.mouseMoved, .mouseEnteredAndExited, .activeAlways, .inVisibleRect], owner: self, userInfo: nil)
        addTrackingArea(area)
        tracking = area
    }

    private func logicalPoint(_ event: NSEvent) -> CGPoint {
        let p = convert(event.locationInWindow, from: nil)
        let z = controller?.zoom ?? 1
        return CGPoint(x: p.x / z, y: p.y / z)
    }

    private func hitTest(_ p: CGPoint) -> HitRegion? {
        for b in buttons {
            if b.rect.contains(p) { return b }
        }
        return nil
    }

    override func mouseMoved(with event: NSEvent) {
        let id = hitTest(logicalPoint(event))?.id ?? ""
        if id != hoverId {
            hoverId = id
            NSCursor.pointingHand.set()
            needsDisplay = true
        }
    }

    override func mouseExited(with event: NSEvent) {
        if hoverId != "" {
            hoverId = ""
            NSCursor.arrow.set()
            needsDisplay = true
        }
    }

    override func mouseDown(with event: NSEvent) {
        let p = logicalPoint(event)
        if let hit = hitTest(p) {
            pressedId = hit.id
            needsDisplay = true
            return
        }
        dragging = true
        dragMoved = false
        dragStartMouse = NSEvent.mouseLocation
        dragStartOrigin = window?.frame.origin ?? .zero
    }

    override func mouseDragged(with event: NSEvent) {
        guard dragging, let win = window else { return }
        let cur = NSEvent.mouseLocation
        let dx = cur.x - dragStartMouse.x
        let dy = cur.y - dragStartMouse.y
        if abs(dx) + abs(dy) > 2 { dragMoved = true }
        if dragMoved {
            let origin = controller?.clampOrigin(CGPoint(x: dragStartOrigin.x + dx, y: dragStartOrigin.y + dy), size: win.frame.size) ?? CGPoint(x: dragStartOrigin.x + dx, y: dragStartOrigin.y + dy)
            win.setFrameOrigin(origin)
        }
    }

    override func mouseUp(with event: NSEvent) {
        if !pressedId.isEmpty {
            let p = logicalPoint(event)
            let id = pressedId
            pressedId = ""
            needsDisplay = true
            if hitTest(p)?.id == id {
                controller?.handleButton(id)
            }
            return
        }
        if dragging {
            dragging = false
            if dragMoved {
                controller?.savePositionFromWindow()
                needsDisplay = true
            }
        }
    }

    override func rightMouseDown(with event: NSEvent) {
        controller?.showContextMenu(event: event, for: self)
    }

    private func roundRect(_ rect: CGRect, radius: CGFloat) -> CGPath {
        return CGPath(roundedRect: rect, cornerWidth: radius, cornerHeight: radius, transform: nil)
    }

    private func fillRound(_ ctx: CGContext, _ rect: CGRect, radius: CGFloat, color: NSColor) {
        ctx.saveGState()
        ctx.setFillColor(color.cgColor)
        ctx.addPath(roundRect(rect, radius: radius))
        ctx.fillPath()
        ctx.restoreGState()
    }

    private func strokeRound(_ ctx: CGContext, _ rect: CGRect, radius: CGFloat, color: NSColor, width: CGFloat) {
        ctx.saveGState()
        ctx.setStrokeColor(color.cgColor)
        ctx.setLineWidth(width)
        ctx.addPath(roundRect(rect, radius: radius))
        ctx.strokePath()
        ctx.restoreGState()
    }

    private func makeFont(_ size: CGFloat, bold: Bool, fontIndex: Int?) -> NSFont {
        let idx = fontIndex ?? -1
        if idx >= 0 {
            var families: [String] = []
            if idx == 1 { families = ["Noto Sans SC Medium", "Noto Sans SC", "Noto Sans CJK SC"] }
            else if idx == 2 { families = ["LXGW WenKai Lite", "LXGW WenKai", "霞鹜文楷 轻便版"] }
            for fam in families {
                let traits: NSFontTraitMask = bold ? [.boldFontMask] : []
                if let f = NSFontManager.shared.font(withFamily: fam, traits: traits, weight: bold ? 9 : 5, size: size) {
                    return f
                }
                if let f = NSFontManager.shared.font(withFamily: fam, traits: [], weight: 5, size: size) {
                    return f
                }
            }
        }
        return NSFont.systemFont(ofSize: size, weight: bold ? .semibold : .regular)
    }

    private func drawText(_ text: String, x: CGFloat, y: CGFloat, w: CGFloat, h: CGFloat,
                          size: CGFloat, bold: Bool = false, color: NSColor,
                          align: NSTextAlignment = .left, fontIndex: Int? = nil) {
        let shown = Loc.T(text)
        if shown.isEmpty { return }
        let para = NSMutableParagraphStyle()
        para.alignment = align
        para.lineBreakMode = .byTruncatingTail
        let attrs: [NSAttributedString.Key: Any] = [
            .font: makeFont(size, bold: bold, fontIndex: fontIndex),
            .foregroundColor: color,
            .paragraphStyle: para,
        ]
        let ns = shown as NSString
        let measured = ns.size(withAttributes: attrs)
        let drawY = y + (h - measured.height) / 2.0
        ns.draw(in: NSRect(x: x, y: drawY, width: w, height: measured.height + 2), withAttributes: attrs)
    }

    private func drawPattern(_ ctx: CGContext, skin: Skin) {
        if skin.pattern == "none" { return }
        let pc = skin.patternColor
        ctx.saveGState()
        switch skin.pattern {
        case "grid":
            ctx.setStrokeColor(pc.cgColor)
            ctx.setLineWidth(1)
            var x: CGFloat = 14
            while x < CARD_W { ctx.move(to: CGPoint(x: x, y: 0)); ctx.addLine(to: CGPoint(x: x, y: CARD_H)); x += 28 }
            var y: CGFloat = 12
            while y < CARD_H { ctx.move(to: CGPoint(x: 0, y: y)); ctx.addLine(to: CGPoint(x: CARD_W, y: y)); y += 24 }
            ctx.strokePath()
            ctx.setStrokeColor(rgba(255, 72, 240, 0.42).cgColor)
            ctx.setLineWidth(1.4)
            ctx.move(to: CGPoint(x: CARD_W - 150, y: 0))
            ctx.addLine(to: CGPoint(x: CARD_W - 70, y: 78))
            ctx.addLine(to: CGPoint(x: CARD_W - 118, y: 78))
            ctx.strokePath()
        case "orbs":
            ctx.setFillColor(pc.cgColor)
            ctx.fillEllipse(in: CGRect(x: CARD_W - 190, y: -80, width: 260, height: 260))
            ctx.setFillColor(rgba(246, 210, 120, 0.10).cgColor)
            ctx.fillEllipse(in: CGRect(x: CARD_W - 290, y: CARD_H - 150, width: 190, height: 190))
            ctx.fillEllipse(in: CGRect(x: -70, y: CARD_H - 130, width: 150, height: 150))
            ctx.setStrokeColor(rgba(246, 210, 120, 0.32).cgColor)
            ctx.setLineWidth(1.4)
            ctx.strokeEllipse(in: CGRect(x: CARD_W - 172, y: -62, width: 224, height: 224))
        case "dots":
            ctx.setFillColor(rgba(255, 255, 255, 0.20).cgColor)
            ctx.fillEllipse(in: CGRect(x: CARD_W - 170, y: -70, width: 230, height: 230))
            ctx.fillEllipse(in: CGRect(x: -80, y: CARD_H - 170, width: 210, height: 210))
            ctx.setFillColor(pc.cgColor)
            var row = 0
            var y: CGFloat = 18
            while y < CARD_H - 12 {
                let offset: CGFloat = row % 2 == 0 ? 0 : 17
                var x: CGFloat = 16 + offset
                while x < CARD_W - 8 {
                    ctx.fillEllipse(in: CGRect(x: x, y: y, width: 4.4, height: 4.4))
                    x += 34
                }
                row += 1
                y += 30
            }
        case "runes":
            ctx.setStrokeColor(pc.cgColor)
            ctx.setLineWidth(1.6)
            let cx = CARD_W - 70
            let cy: CGFloat = 72
            let diamond: [CGPoint] = [CGPoint(x: cx, y: cy - 42), CGPoint(x: cx + 36, y: cy), CGPoint(x: cx, y: cy + 42), CGPoint(x: cx - 36, y: cy)]
            ctx.addLines(between: diamond); ctx.closePath(); ctx.strokePath()
            let inner: [CGPoint] = [CGPoint(x: cx, y: cy - 24), CGPoint(x: cx + 20, y: cy), CGPoint(x: cx, y: cy + 24), CGPoint(x: cx - 20, y: cy)]
            ctx.addLines(between: inner); ctx.closePath(); ctx.strokePath()
            ctx.move(to: CGPoint(x: cx, y: cy - 42)); ctx.addLine(to: CGPoint(x: cx, y: cy + 42))
            ctx.move(to: CGPoint(x: cx - 36, y: cy)); ctx.addLine(to: CGPoint(x: cx + 36, y: cy))
            for i in 0..<3 {
                let x = 28 + CGFloat(i) * 26
                let y = CARD_H - 64 - CGFloat(i) * 18
                ctx.move(to: CGPoint(x: x, y: y)); ctx.addLine(to: CGPoint(x: x + 12, y: y - 12)); ctx.addLine(to: CGPoint(x: x + 24, y: y))
            }
            ctx.strokePath()
        case "bubbles":
            ctx.setFillColor(rgba(255, 170, 220, 0.22).cgColor)
            ctx.fillEllipse(in: CGRect(x: CARD_W - 150, y: -55, width: 210, height: 210))
            ctx.fillEllipse(in: CGRect(x: -70, y: CARD_H - 150, width: 170, height: 170))
            ctx.setStrokeColor(rgba(255, 150, 210, 0.55).cgColor)
            ctx.setLineWidth(1.5)
            ctx.strokeEllipse(in: CGRect(x: CARD_W - 138, y: 30, width: 44, height: 44))
            ctx.strokeEllipse(in: CGRect(x: CARD_W - 188, y: 96, width: 26, height: 26))
            ctx.strokeEllipse(in: CGRect(x: 34, y: CARD_H - 132, width: 38, height: 38))
            ctx.strokeEllipse(in: CGRect(x: 96, y: CARD_H - 96, width: 18, height: 18))
        case "ink":
            ctx.setFillColor(rgba(60, 128, 108, 0.14).cgColor)
            ctx.fillEllipse(in: CGRect(x: CARD_W - 128, y: 30, width: 76, height: 76))
            ctx.setFillColor(pc.cgColor)
            ctx.move(to: CGPoint(x: 0, y: CARD_H - 86))
            ctx.addCurve(to: CGPoint(x: 226, y: CARD_H - 108), control1: CGPoint(x: 82, y: CARD_H - 142), control2: CGPoint(x: 138, y: CARD_H - 62))
            ctx.addCurve(to: CGPoint(x: CARD_W, y: CARD_H - 132), control1: CGPoint(x: 292, y: CARD_H - 144), control2: CGPoint(x: 340, y: CARD_H - 198))
            ctx.addLine(to: CGPoint(x: CARD_W, y: CARD_H)); ctx.addLine(to: CGPoint(x: 0, y: CARD_H)); ctx.closePath(); ctx.fillPath()
            ctx.setStrokeColor(rgba(70, 104, 90, 0.22).cgColor)
            ctx.setLineWidth(1.2)
            ctx.move(to: CGPoint(x: 38, y: CARD_H - 44)); ctx.addLine(to: CGPoint(x: 124, y: CARD_H - 44))
            ctx.move(to: CGPoint(x: 56, y: CARD_H - 34)); ctx.addLine(to: CGPoint(x: 110, y: CARD_H - 34))
            ctx.strokePath()
        default:
            break
        }
        ctx.restoreGState()
    }

    override func draw(_ dirtyRect: NSRect) {
        guard let ctx = NSGraphicsContext.current?.cgContext, let c = controller else { return }
        let zoom = c.zoom
        ctx.saveGState()
        ctx.scaleBy(x: zoom, y: zoom)
        ctx.setShouldAntialias(true)
        drawWidget(ctx, c)
        ctx.restoreGState()
    }

    private func drawWidget(_ ctx: CGContext, _ c: WidgetController) {
        buttons.removeAll()
        let skin = c.skins[c.config.skin]
        let cardH = c.cardHeight

        // 阴影 + 卡片
        fillRound(ctx, CGRect(x: 2, y: 4, width: CARD_W, height: cardH), radius: 21, color: rgba(0, 0, 0, 0.22))
        fillRound(ctx, CGRect(x: 1, y: 2, width: CARD_W, height: cardH), radius: 20, color: rgba(0, 0, 0, 0.12))
        let cardRect = CGRect(x: 0, y: 0, width: CARD_W, height: cardH)
        let cardPath = roundRect(cardRect, radius: 20)
        ctx.saveGState()
        ctx.addPath(cardPath)
        ctx.clip()
        let colors = [skin.top.cgColor, skin.bottom.cgColor] as CFArray
        if let grad = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors, locations: [0.0, 1.0]) {
            ctx.drawLinearGradient(grad, start: CGPoint(x: 0, y: 0), end: CGPoint(x: 0, y: cardH), options: [])
        }
        drawPattern(ctx, skin: skin)
        ctx.restoreGState()
        strokeRound(ctx, cardRect.insetBy(dx: 0.5, dy: 0.5), radius: 20, color: skin.border, width: 1)

        let x0: CGFloat = 18
        let right = CARD_W - 18
        let city = c.currentCity()
        let fontIndex = c.config.font

        // 顶部按钮
        let btnSize: CGFloat = 28
        let gap: CGFloat = 6
        var bx: [CGFloat] = [0, 0, 0, 0, 0]
        for i in 0..<5 { bx[i] = right - CGFloat(5 - i) * btnSize - CGFloat(4 - i) * gap }
        let cityRect = CGRect(x: x0, y: 11, width: bx[0] - x0 - 8, height: 30)
        buttons.append(HitRegion(id: "city", rect: cityRect))
        if hoverId == "city" || pressedId == "city" { fillRound(ctx, cityRect, radius: 9, color: skin.hover) }
        drawText("\(city.name)  ▾", x: cityRect.minX + 8, y: cityRect.minY, w: cityRect.width - 8, h: cityRect.height, size: 18, bold: true, color: skin.primary, align: .left, fontIndex: fontIndex)

        let ids = ["expand", "font", "size", "skin", "refresh"]
        let glyphs = [c.config.extensionExpanded ? "▴" : "▾", "文", "Aa", "◐", "↻"]
        for i in 0..<5 {
            let br = CGRect(x: bx[i], y: 12, width: btnSize, height: btnSize)
            buttons.append(HitRegion(id: ids[i], rect: br))
            if hoverId == ids[i] || pressedId == ids[i] { fillRound(ctx, br, radius: 9, color: skin.hover) }
            let color: NSColor = (ids[i] == "refresh" && c.loading) ? skin.accent : skin.primary
            let glyphSize: CGFloat = ids[i] == "size" ? 13 : (ids[i] == "font" ? 14 : 16)
            drawText(glyphs[i], x: br.minX, y: br.minY, w: br.width, h: br.height, size: glyphSize, bold: ids[i] == "expand" || ids[i] == "font", color: color, align: .center, fontIndex: nil)
        }

        // 日期 / 状态
        var meta = "等待刷新"
        var metaColor = skin.secondary
        if Date() < c.skinToastUntil && !c.skinToastName.isEmpty {
            meta = "主题已切换：\(c.skinToastName)"; metaColor = skin.accent
        } else if c.loading {
            meta = "正在更新…"
        } else if !c.errorMsg.isEmpty {
            meta = c.errorMsg; metaColor = skin.accent
        } else if let snap = c.snap {
            meta = "\(snap.dateText) · \(snap.updatedText) 更新"
        }
        drawText(meta, x: x0, y: 43, w: right - x0 - 118, h: 20, size: 11.5, color: metaColor, align: .left, fontIndex: fontIndex)

        if let snap = c.snap, let aqi = snap.aqi {
            let pillRect = CGRect(x: right - 112, y: 43, width: 112, height: 20)
            fillRound(ctx, pillRect, radius: 10, color: skin.accent.withAlphaComponent(0.17))
            drawText("AQI \(aqi) \(aqiCategory(aqi))", x: pillRect.minX, y: pillRect.minY, w: pillRect.width, h: pillRect.height, size: 10.5, bold: true, color: skin.accent, align: .center, fontIndex: fontIndex)
        }

        guard let snap = c.snap else {
            let msg = c.loading ? "正在获取最新天气…" : (c.errorMsg.isEmpty ? "暂无天气数据" : c.errorMsg)
            drawText(msg, x: x0, y: 100, w: CARD_W - x0 * 2, h: 80, size: 16, color: skin.primary, align: .center, fontIndex: fontIndex)
            drawText("点击右上角 ↻ 刷新按钮重试，或右键打开菜单", x: x0, y: 178, w: CARD_W - x0 * 2, h: 30, size: 12, color: skin.secondary, align: .center, fontIndex: fontIndex)
            if c.config.extensionExpanded {
                drawExtensionPanel(ctx, c, skin: skin, x0: x0, right: right, fontIndex: fontIndex)
            }
            drawFooter(ctx, skin: skin, x0: x0, right: right, fontIndex: fontIndex, cardH: cardH)
            return
        }

        // 当前天气
        drawText("\(Int(snap.currentTemp.rounded()))°", x: x0 - 1, y: 63, w: 112, h: 68, size: 56, bold: true, color: skin.primary, align: .left, fontIndex: fontIndex)
        drawText(weatherEmoji(snap.code, !snap.isDay), x: x0 + 112, y: 64, w: 66, h: 66, size: 44, color: skin.primary, align: .center, fontIndex: nil)
        let infoX = x0 + 196
        let infoW = right - infoX
        drawText(wmoText(snap.code), x: infoX, y: 64, w: infoW, h: 24, size: 17, bold: true, color: skin.primary, align: .left, fontIndex: fontIndex)
        drawText("体感 \(Int(snap.feelsLike.rounded()))° · 湿度 \(snap.humidity)%", x: infoX, y: 88, w: infoW, h: 18, size: 11.5, color: skin.secondary, align: .left, fontIndex: fontIndex)
        if let d0 = snap.daily.first {
            drawText("最高 \(d0.high)° / 最低 \(d0.low)°", x: infoX, y: 105, w: infoW, h: 18, size: 11.5, color: skin.secondary, align: .left, fontIndex: fontIndex)
        }
        drawText("\(windDir(snap.windDeg)) \(windLevel(snap.windSpeed))级 · \(Int(snap.windSpeed.rounded())) km/h", x: infoX, y: 122, w: infoW, h: 18, size: 11.5, color: skin.secondary, align: .left, fontIndex: fontIndex)

        // 逐小时
        let hourlyRect = CGRect(x: x0, y: 143, width: right - x0, height: 68)
        fillRound(ctx, hourlyRect, radius: 14, color: skin.panel)
        let hCount = min(6, snap.hourly.count)
        if hCount > 0 {
            let cellW = (hourlyRect.width - 12) / 6
            for i in 0..<hCount {
                let hp = snap.hourly[i]
                let cx = hourlyRect.minX + 6 + cellW * (CGFloat(i) + 0.5)
                drawText(hp.label, x: cx - cellW / 2, y: 146, w: cellW, h: 15, size: 10.5, color: skin.secondary, align: .center, fontIndex: fontIndex)
                drawText(weatherEmoji(hp.code, hp.night), x: cx - 14, y: 158, w: 28, h: 26, size: 20, color: skin.primary, align: .center, fontIndex: nil)
                drawText("\(hp.temp)°", x: cx - cellW / 2, y: 183, w: cellW, h: 16, size: 12.5, bold: true, color: skin.primary, align: .center, fontIndex: fontIndex)
                if hp.precipProb >= 20 {
                    drawText("\(hp.precipProb)%", x: cx - cellW / 2, y: 197, w: cellW, h: 12, size: 9.5, bold: true, color: skin.accent, align: .center, fontIndex: fontIndex)
                }
            }
        }

        // 未来三天
        let dailyRect = CGRect(x: x0, y: 219, width: right - x0, height: 50)
        fillRound(ctx, dailyRect, radius: 14, color: skin.panel)
        let dCount = min(3, snap.daily.count)
        if dCount > 0 {
            let cellW = dailyRect.width / 3
            for i in 0..<dCount {
                let dp = snap.daily[i]
                let left = dailyRect.minX + cellW * CGFloat(i)
                if i > 0 {
                    ctx.saveGState()
                    ctx.setStrokeColor(skin.primary.withAlphaComponent(0.16).cgColor)
                    ctx.setLineWidth(1)
                    ctx.move(to: CGPoint(x: left, y: dailyRect.minY + 12))
                    ctx.addLine(to: CGPoint(x: left, y: dailyRect.maxY - 12))
                    ctx.strokePath()
                    ctx.restoreGState()
                }
                drawText(Loc.CompactDay(dp.weekday), x: left + 10, y: dailyRect.minY + 1, w: 42, h: dailyRect.height, size: 12, bold: true, color: skin.primary, align: .left, fontIndex: fontIndex)
                drawText(weatherEmoji(dp.code, false), x: left + cellW / 2 - 13, y: dailyRect.minY + 8, w: 26, h: 26, size: 18, color: skin.primary, align: .center, fontIndex: nil)
                drawText("\(dp.low)° / \(dp.high)°", x: left + 60, y: dailyRect.minY + 1, w: cellW - 68, h: dailyRect.height, size: 12, color: skin.secondary, align: .right, fontIndex: fontIndex)
            }
        }

        if c.config.extensionExpanded {
            drawExtensionPanel(ctx, c, skin: skin, x0: x0, right: right, fontIndex: fontIndex)
        }
        drawFooter(ctx, skin: skin, x0: x0, right: right, fontIndex: fontIndex, cardH: cardH)
    }

    private func drawExtensionPanel(_ ctx: CGContext, _ c: WidgetController, skin: Skin, x0: CGFloat, right: CGFloat, fontIndex: Int) {
        let content = desktopExtensionPanelContent(snap: c.snap, machine: c.extensionMachine, now: Date())
        let y: CGFloat = 273
        let rect = CGRect(x: x0, y: y, width: right - x0, height: 172)
        let verdictW: CGFloat = Loc.isEnglish ? 96 : 74
        fillRound(ctx, rect, radius: 14, color: skin.panel)
        drawText(content.title, x: x0 + 12, y: y + 4, w: rect.width - 24, h: 16, size: 10, bold: true, color: skin.secondary, align: .left, fontIndex: fontIndex)
        drawText(content.verdict, x: x0 + 12, y: y + 21, w: verdictW, h: 20, size: 12.5, bold: true, color: skin.accent, align: .left, fontIndex: fontIndex)
        drawText(content.headline, x: x0 + 12 + verdictW + 4, y: y + 21, w: rect.width - 24 - verdictW - 4, h: 20, size: 12.5, bold: true, color: skin.primary, align: .left, fontIndex: fontIndex)
        drawText(content.detail, x: x0 + 12, y: y + 40, w: rect.width - 24, h: 16, size: 10, color: skin.secondary, align: .left, fontIndex: fontIndex)
        drawText(content.ridingVerdict, x: x0 + 12, y: y + 58, w: verdictW, h: 20, size: 12.5, bold: true, color: skin.accent, align: .left, fontIndex: fontIndex)
        drawText(content.ridingHeadline, x: x0 + 12 + verdictW + 4, y: y + 58, w: rect.width - 24 - verdictW - 4, h: 20, size: 12.5, bold: true, color: skin.primary, align: .left, fontIndex: fontIndex)
        drawText(content.ridingDetail, x: x0 + 12, y: y + 77, w: rect.width - 24, h: 16, size: 10, color: skin.secondary, align: .left, fontIndex: fontIndex)
        drawText(content.sunLine, x: x0 + 12, y: y + 95, w: rect.width - 24, h: 16, size: 11, color: skin.primary, align: .left, fontIndex: fontIndex)
        ctx.saveGState()
        ctx.setStrokeColor(skin.primary.withAlphaComponent(0.14).cgColor)
        ctx.setLineWidth(1)
        ctx.move(to: CGPoint(x: x0 + 12, y: y + 114))
        ctx.addLine(to: CGPoint(x: right - 12, y: y + 114))
        ctx.strokePath()
        ctx.restoreGState()
        drawText(content.machinePrimary, x: x0 + 12, y: y + 120, w: rect.width - 24, h: 16, size: 10.5, color: skin.primary, align: .left, fontIndex: fontIndex)
        drawText(content.machineSecondary, x: x0 + 12, y: y + 137, w: rect.width - 24, h: 14, size: 9.5, color: skin.secondary, align: .left, fontIndex: fontIndex)
        drawText(content.machineHint, x: x0 + 12, y: y + 153, w: rect.width - 24, h: 12, size: 8.5, color: skin.secondary.withAlphaComponent(0.66), align: .left, fontIndex: fontIndex)
    }

    private func drawFooter(_ ctx: CGContext, skin: Skin, x0: CGFloat, right: CGFloat, fontIndex: Int, cardH: CGFloat) {
        let foot = skin.secondary.withAlphaComponent(0.72)
        let footerY = cardH - 22
        drawText("天气数据：Open-Meteo · CC BY 4.0", x: x0, y: footerY, w: 260, h: 14, size: 9.5, color: foot, align: .left, fontIndex: fontIndex)
        drawText("主题：\(controller?.skins[controller?.config.skin ?? 0].name ?? "") · 右键菜单", x: right - 190, y: footerY, w: 190, h: 14, size: 9.5, color: foot, align: .right, fontIndex: fontIndex)
    }
}

final class WidgetController: NSObject, NSMenuDelegate {
    let skins = Skins.all
    let sizeScales: [CGFloat] = [0.9, 1.0, 1.1, 1.2]
    let sizeNames = ["小", "标准", "大", "特大"]
    let fontNames = ["系统默认", "思源黑体", "霞鹜文楷"]

    var config = AppConfig()
    var snap: WeatherSnapshot?
    var loading = false
    var errorMsg = ""
    var serial = 0
    var skinToastName = ""
    var skinToastUntil = Date.distantPast

    let appDir: URL
    let configURL: URL
    let cacheDir: URL
    var window: WidgetWindow!
    var view: WidgetView!
    var statusItem: NSStatusItem!
    var menu: NSMenu!
    var refreshTimer: Timer?
    var toastTimer: Timer?
    var alarmTimer: Timer?
    var nextWeatherAlarmAt: Date?
    var alarmPreparedFor: Date?
    var speechSynth: NSSpeechSynthesizer?
    var extensionMachine: ExtensionMachineSnapshot?
    var extensionTimer: Timer?
    let extensionProbe = DesktopExtensionMachineProbe()

    var zoom: CGFloat {
        let idx = max(0, min(sizeScales.count - 1, config.size))
        return sizeScales[idx]
    }

    var cardHeight: CGFloat {
        return CARD_H + (config.extensionExpanded ? desktopExtensionPanelHeight : 0)
    }

    var contentSize: CGSize {
        return CGSize(width: BASE_W * zoom, height: (cardHeight + 12) * zoom)
    }

    override init() {
        let fm = FileManager.default
        let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("QingyuWeatherDesktop", isDirectory: true)
        appDir = base
        configURL = base.appendingPathComponent("config.json")
        cacheDir = base.appendingPathComponent("cache", isDirectory: true)
        super.init()
        try? fm.createDirectory(at: cacheDir, withIntermediateDirectories: true)
        loadConfig()
        if !fm.fileExists(atPath: configURL.path) { saveConfig() }
        if config.extensionExpanded { startExtensionTimer() }
        setupWindow()
        setupStatusItem()
        snap = loadCacheForCity(currentCity())
        startTimer()
        syncAlarmSchedule()
        startAlarmTimer()
        refresh()
    }

    // ---------------- config ----------------

    func currentCity() -> City {
        let idx = max(0, min(config.cities.count - 1, config.cityIndex))
        return config.cities[idx]
    }

    func loadConfig() {
        guard let data = try? Data(contentsOf: configURL),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            Loc.setLanguage("zh")
            return
        }
        var cfg = AppConfig()
        if let rawCities = obj["cities"] as? [[String: Any]] {
            let parsed = rawCities.compactMap { d -> City? in
                guard let name = d["name"] as? String, let lat = numValue(d["lat"]), let lon = numValue(d["lon"]) else { return nil }
                return City(name: name, lat: lat, lon: lon)
            }
            if !parsed.isEmpty { cfg.cities = parsed }
        }
        cfg.cityIndex = max(0, min(cfg.cities.count - 1, intValue(obj["cityIndex"])))
        cfg.skin = max(0, min(skins.count - 1, intValue(obj["skin"])))
        cfg.font = max(0, min(fontNames.count - 1, intValue(obj["font"])))
        cfg.size = max(0, min(sizeScales.count - 1, intValue(obj["size"], 1)))
        cfg.alwaysOnTop = false
        let rawOpacity = intValue(obj["opacity"], 100)
        cfg.opacity = [100, 90, 80, 70, 60, 50, 40, 30].contains(rawOpacity) ? rawOpacity : 100
        let minutes = intValue(obj["refreshMinutes"], 30)
        cfg.refreshMinutes = [30, 60, 120].contains(minutes) ? minutes : 30
        cfg.weatherAlarmEnabled = (obj["weatherAlarmEnabled"] as? Bool) ?? false
        cfg.weatherAlarmTime = normalizeAlarmTime(obj["weatherAlarmTime"] as? String) ?? "07:00"
        cfg.weatherAlarmRepeat = normalizeAlarmRepeat(obj["weatherAlarmRepeat"] as? String)
        cfg.weatherAlarmLastFired = (obj["weatherAlarmLastFired"] as? String) ?? ""
        cfg.extensionExpanded = (obj["extensionExpanded"] as? Bool) ?? false
        cfg.language = Loc.normalize(obj["language"] as? String)
        if let nx = numValue(obj["x"]), let ny = numValue(obj["y"]) {
            cfg.x = nx; cfg.y = ny
        }
        config = cfg
        Loc.setLanguage(cfg.language)
    }

    func saveConfig() {
        var dict: [String: Any] = [
            "cityIndex": config.cityIndex,
            "skin": config.skin,
            "font": config.font,
            "size": config.size,
            "alwaysOnTop": false,
            "opacity": config.opacity,
            "refreshMinutes": config.refreshMinutes,
            "weatherAlarmEnabled": config.weatherAlarmEnabled,
            "weatherAlarmTime": config.weatherAlarmTime,
            "weatherAlarmRepeat": config.weatherAlarmRepeat,
            "weatherAlarmLastFired": config.weatherAlarmLastFired,
            "extensionExpanded": config.extensionExpanded,
            "language": config.language,
            "cities": config.cities.map { ["name": $0.name, "lat": $0.lat, "lon": $0.lon] },
        ]
        if let x = config.x { dict["x"] = x }
        if let y = config.y { dict["y"] = y }
        if let data = try? JSONSerialization.data(withJSONObject: dict, options: [.prettyPrinted, .sortedKeys]) {
            try? FileManager.default.createDirectory(at: appDir, withIntermediateDirectories: true)
            try? data.write(to: configURL, options: .atomic)
        }
    }

    // ---------------- cache / network ----------------

    func cacheURL(for city: City) -> URL {
        let key = String(format: "%.4f_%.4f", city.lat, city.lon).replacingOccurrences(of: "-", with: "m").replacingOccurrences(of: ".", with: "_")
        return cacheDir.appendingPathComponent("cache_\(key).json")
    }

    func loadCacheForCity(_ city: City) -> WeatherSnapshot? {
        guard let data = try? Data(contentsOf: cacheURL(for: city)),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let wx = obj["weather"] as? [String: Any] else { return nil }
        let air = obj["air"] as? [String: Any]
        return try? parseWeather(city: city, weather: wx, air: air)
    }

    func saveCache(city: City, weather: [String: Any], air: [String: Any]?) {
        var obj: [String: Any] = ["savedAt": Date().timeIntervalSince1970, "weather": weather]
        if let air = air { obj["air"] = air }
        if let data = try? JSONSerialization.data(withJSONObject: obj) {
            try? data.write(to: cacheURL(for: city), options: .atomic)
        }
    }

    func refresh() {
        if loading { return }
        loading = true
        errorMsg = ""
        let serialNow = serial + 1
        serial = serialNow
        let city = currentCity()
        view?.needsDisplay = true
        let lat = String(format: "%.4f", city.lat)
        let lon = String(format: "%.4f", city.lon)
        let weatherStr = "https://api.open-meteo.com/v1/forecast?latitude=\(lat)&longitude=\(lon)&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m,is_day&hourly=temperature_2m,weather_code,precipitation_probability,wind_speed_10m&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset&timezone=auto&forecast_days=4&wind_speed_unit=kmh"
        let airStr = "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=\(lat)&longitude=\(lon)&current=us_aqi&timezone=auto"
        guard let weatherURL = URL(string: weatherStr), let airURL = URL(string: airStr) else {
            loading = false; errorMsg = "请求地址无效"; view?.needsDisplay = true; return
        }
        fetchJSON(weatherURL) { weather, err in
            if serialNow != self.serial { return }
            guard err == nil, let weather = weather else {
                DispatchQueue.main.async {
                    if serialNow != self.serial { return }
                    self.loading = false
                    self.errorMsg = self.snap != nil ? "更新失败，已保留上次数据" : "获取天气失败，请检查网络后重试"
                    self.view?.needsDisplay = true
                }
                return
            }
            self.fetchJSON(airURL) { air, _ in
                DispatchQueue.main.async {
                    if serialNow != self.serial { return }
                    do {
                        let fresh = try parseWeather(city: city, weather: weather, air: air)
                        self.snap = fresh
                        self.errorMsg = ""
                        self.saveCache(city: city, weather: weather, air: air)
                    } catch {
                        self.errorMsg = self.snap != nil ? "更新失败，已保留上次数据" : "天气数据解析失败"
                    }
                    self.loading = false
                    self.view?.needsDisplay = true
                }
            }
        }
    }

    func fetchJSON(_ url: URL, completion: @escaping ([String: Any]?, Error?) -> Void) {
        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 15
        cfg.timeoutIntervalForResource = 20
        let session = URLSession(configuration: cfg)
        var req = URLRequest(url: url)
        req.setValue("QingyuWeatherMac/1.0 (https://github.com/fuermos/qingyu-weather)", forHTTPHeaderField: "User-Agent")
        session.dataTask(with: req) { data, resp, err in
            defer { session.finishTasksAndInvalidate() }
            if let err = err { completion(nil, err); return }
            if let http = resp as? HTTPURLResponse, http.statusCode != 200 {
                completion(nil, NSError(domain: "QingyuWeather", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"]))
                return
            }
            guard let data = data, let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
                completion(nil, NSError(domain: "QingyuWeather", code: 2, userInfo: [NSLocalizedDescriptionKey: "数据解析失败"]))
                return
            }
            completion(obj, nil)
        }.resume()
    }

    // ---------------- window ----------------

    func desktopLevel() -> NSWindow.Level {
        return NSWindow.Level(rawValue: Int(CGWindowLevelForKey(.desktopWindow)) + 1)
    }

    func setupWindow() {
        let size = contentSize
        window = WidgetWindow(contentRect: NSRect(origin: .zero, size: size), styleMask: [.borderless], backing: .buffered, defer: false)
        window.isOpaque = false
        window.backgroundColor = .clear
        window.hasShadow = false
        window.isMovable = false
        window.isMovableByWindowBackground = false
        window.hidesOnDeactivate = false
        window.isReleasedWhenClosed = false
        window.collectionBehavior = [.canJoinAllSpaces, .stationary, .ignoresCycle]
        window.level = desktopLevel()
        window.alphaValue = CGFloat(config.opacity) / 100.0
        view = WidgetView(frame: NSRect(origin: .zero, size: size))
        view.controller = self
        window.contentView = view
        if let sx = config.x, let sy = config.y {
            let p = clampOrigin(CGPoint(x: sx, y: sy), size: size)
            window.setFrameOrigin(p)
        } else {
            placeDefault()
        }
        window.orderFrontRegardless()
        view.needsDisplay = true
    }

    func placeDefault() {
        guard let scr = NSScreen.main else { return }
        let vf = scr.visibleFrame
        let size = window.frame.size
        let p = clampOrigin(CGPoint(x: vf.maxX - size.width - 36, y: vf.maxY - size.height - 56), size: size)
        window.setFrameOrigin(p)
    }

    func clampOrigin(_ origin: CGPoint, size: CGSize) -> CGPoint {
        let screen = window?.screen ?? NSScreen.main ?? NSScreen.screens.first
        guard let scr = screen else { return origin }
        let vf = scr.visibleFrame
        let x = max(vf.minX, min(vf.maxX - size.width, origin.x))
        let y = max(vf.minY, min(vf.maxY - size.height, origin.y))
        return CGPoint(x: x, y: y)
    }

    func savePositionFromWindow() {
        guard let frame = window?.frame else { return }
        config.x = Double(frame.origin.x)
        config.y = Double(frame.origin.y)
        saveConfig()
    }

    func applySize() {
        guard window != nil else { return }
        let size = contentSize
        let oldFrame = window.frame
        var newFrame = NSRect(x: oldFrame.minX, y: oldFrame.maxY - size.height, width: size.width, height: size.height)
        let origin = clampOrigin(newFrame.origin, size: size)
        newFrame.origin = origin
        window.setFrame(newFrame, display: true)
        view?.needsDisplay = true
    }

    func applyZOrder() {
        guard window != nil else { return }
        // 固定在桌面层，不遮挡普通窗口；忽略旧配置里的 alwaysOnTop。
        window.level = desktopLevel()
        window.orderFrontRegardless()
    }

    func applyOpacity() {
        guard window != nil else { return }
        window.alphaValue = CGFloat(config.opacity) / 100.0
    }

    // ---------------- status / menu ----------------

    func setupStatusItem() {
        statusItem = NSStatusBar.system.statusItem(withLength: NSStatusItem.variableLength)
        statusItem.button?.title = Loc.isEnglish ? "Qingyu" : "晴屿"
        menu = NSMenu()
        menu.delegate = self
        statusItem.menu = menu
        rebuildMenu()
    }

    func menuNeedsUpdate(_ menu: NSMenu) {
        rebuildMenu()
    }

    func addMenuItem(_ menu: NSMenu, _ title: String, _ action: Selector, _ tag: Int = 0, state: Bool = false) {
        let item = NSMenuItem(title: L(title), action: action, keyEquivalent: "")
        item.target = self
        item.tag = tag
        item.state = state ? .on : .off
        menu.addItem(item)
    }

    func rebuildMenu() {
        guard let menu = menu else { return }
        menu.removeAllItems()
        addMenuItem(menu, "刷新天气", #selector(refreshClicked(_:)))
        addMenuItem(menu, config.extensionExpanded ? "收起扩展面板" : "展开扩展面板", #selector(toggleExtensionFromMenu(_:)))
        addMenuItem(menu, window.isVisible ? "隐藏组件" : "显示组件", #selector(toggleVisibility(_:)))
        menu.addItem(.separator())

        let cityMenu = NSMenu()
        for (i, c) in config.cities.enumerated() {
            let item = NSMenuItem(title: c.name, action: #selector(selectCityFromMenu(_:)), keyEquivalent: "")
            item.target = self; item.tag = i; item.state = i == config.cityIndex ? .on : .off
            cityMenu.addItem(item)
        }
        let cityItem = NSMenuItem(title: L("切换城市"), action: nil, keyEquivalent: "")
        cityItem.submenu = cityMenu
        menu.addItem(cityItem)

        let skinMenu = NSMenu()
        for (i, s) in skins.enumerated() {
            let item = NSMenuItem(title: s.name, action: #selector(selectSkinFromMenu(_:)), keyEquivalent: "")
            item.target = self; item.tag = i; item.state = i == config.skin ? .on : .off
            skinMenu.addItem(item)
        }
        let skinItem = NSMenuItem(title: L("主题皮肤"), action: nil, keyEquivalent: "")
        skinItem.submenu = skinMenu
        menu.addItem(skinItem)

        let fontMenu = NSMenu()
        for (i, name) in fontNames.enumerated() {
            let item = NSMenuItem(title: L(name), action: #selector(selectFontFromMenu(_:)), keyEquivalent: "")
            item.target = self; item.tag = i; item.state = i == config.font ? .on : .off
            fontMenu.addItem(item)
        }
        let fontItem = NSMenuItem(title: L("字体"), action: nil, keyEquivalent: "")
        fontItem.submenu = fontMenu
        menu.addItem(fontItem)

        let sizeMenu = NSMenu()
        for (i, name) in sizeNames.enumerated() {
            let item = NSMenuItem(title: L(name), action: #selector(selectSizeFromMenu(_:)), keyEquivalent: "")
            item.target = self; item.tag = i; item.state = i == config.size ? .on : .off
            sizeMenu.addItem(item)
        }
        let sizeItem = NSMenuItem(title: L("字体大小"), action: nil, keyEquivalent: "")
        sizeItem.submenu = sizeMenu
        menu.addItem(sizeItem)

        let intervalMenu = NSMenu()
        let minuteOptions = [30, 60, 120]
        let labels = ["每 30 分钟", "每 1 小时", "每 2 小时"]
        for (i, m) in minuteOptions.enumerated() {
            let item = NSMenuItem(title: L(labels[i]), action: #selector(selectIntervalFromMenu(_:)), keyEquivalent: "")
            item.target = self; item.tag = m; item.state = m == config.refreshMinutes ? .on : .off
            intervalMenu.addItem(item)
        }
        let intervalItem = NSMenuItem(title: L("刷新间隔"), action: nil, keyEquivalent: "")
        intervalItem.submenu = intervalMenu
        menu.addItem(intervalItem)

        let alarmMenu = NSMenu()
        let alarmToggle = NSMenuItem(
            title: L(config.weatherAlarmEnabled ? "关闭天气闹钟" : "开启天气闹钟"),
            action: #selector(toggleWeatherAlarm(_:)),
            keyEquivalent: ""
        )
        alarmToggle.target = self
        alarmToggle.state = config.weatherAlarmEnabled ? .on : .off
        alarmMenu.addItem(alarmToggle)
        let alarmTimeItem = NSMenuItem(
            title: L("设置时间…（当前 \(config.weatherAlarmTime)）"),
            action: #selector(setWeatherAlarmTimeFromMenu(_:)),
            keyEquivalent: ""
        )
        alarmTimeItem.target = self
        alarmMenu.addItem(alarmTimeItem)
        for rule in ["daily", "weekdays", "weekend"] {
            let item = NSMenuItem(
                title: L("重复：\(alarmRepeatLabel(rule))"),
                action: #selector(selectAlarmRepeatFromMenu(_:)),
                keyEquivalent: ""
            )
            item.target = self
            item.representedObject = rule
            item.state = normalizeAlarmRepeat(config.weatherAlarmRepeat) == rule ? .on : .off
            alarmMenu.addItem(item)
        }
        alarmMenu.addItem(.separator())
        let previewItem = NSMenuItem(title: L("试听天气播报"), action: #selector(previewWeatherAlarm(_:)), keyEquivalent: "")
        previewItem.target = self
        alarmMenu.addItem(previewItem)
        let alarmItemTitle = config.weatherAlarmEnabled
            ? "天气闹钟（\(alarmRepeatLabel(config.weatherAlarmRepeat)) \(config.weatherAlarmTime)）"
            : "天气闹钟（未开启）"
        let alarmItem = NSMenuItem(title: L(alarmItemTitle), action: nil, keyEquivalent: "")
        alarmItem.submenu = alarmMenu
        menu.addItem(alarmItem)

        let langMenu = NSMenu()
        for (id, label) in [("zh", "简体中文"), ("en", "English")] {
            let item = NSMenuItem(title: label, action: #selector(selectLanguageFromMenu(_:)), keyEquivalent: "")
            item.target = self
            item.representedObject = id
            item.state = Loc.normalize(config.language) == id ? .on : .off
            langMenu.addItem(item)
        }
        let langItem = NSMenuItem(title: L("语言"), action: nil, keyEquivalent: "")
        langItem.submenu = langMenu
        menu.addItem(langItem)

        menu.addItem(.separator())
        let pinItem = NSMenuItem(title: L("固定在桌面（不遮挡其他窗口）"), action: nil, keyEquivalent: "")
        pinItem.state = .on
        pinItem.isEnabled = false
        menu.addItem(pinItem)

        let opacityMenu = NSMenu()
        for v in [100, 90, 80, 70, 60, 50, 40, 30] {
            let item = NSMenuItem(title: "\(v)%", action: #selector(selectOpacityFromMenu(_:)), keyEquivalent: "")
            item.target = self; item.tag = v; item.state = v == config.opacity ? .on : .off
            opacityMenu.addItem(item)
        }
        let opacityItem = NSMenuItem(title: L("窗口透明度"), action: nil, keyEquivalent: "")
        opacityItem.submenu = opacityMenu
        menu.addItem(opacityItem)

        addMenuItem(menu, "开机自动启动", #selector(toggleStartup(_:)), state: isStartupEnabled())
        menu.addItem(.separator())
        addMenuItem(menu, "开源许可与数据来源", #selector(showAbout(_:)))
        addMenuItem(menu, "退出", #selector(quitApp(_:)))
    }

    func showContextMenu(event: NSEvent, for view: NSView) {
        rebuildMenu()
        NSMenu.popUpContextMenu(menu, with: event, for: view)
    }

    // ---------------- actions ----------------

    func handleButton(_ id: String) {
        switch id {
        case "refresh": refresh()
        case "city": cycleCity()
        case "skin": cycleSkin()
        case "font": cycleFont()
        case "size": cycleSize()
        case "expand": toggleExtension()
        default: break
        }
    }

    func toggleExtension() {
        config.extensionExpanded.toggle()
        saveConfig()
        if config.extensionExpanded {
            startExtensionTimer()
        } else {
            stopExtensionTimer()
        }
        applySize()
        clampWindow()
        view?.needsDisplay = true
    }

    func startExtensionTimer() {
        extensionTimer?.invalidate()
        extensionMachine = extensionProbe.sample()
        view?.needsDisplay = true
        extensionTimer = Timer.scheduledTimer(withTimeInterval: 5.0, repeats: true) { [weak self] _ in
            guard let self = self, self.config.extensionExpanded else { return }
            self.extensionMachine = self.extensionProbe.sample()
            self.view?.needsDisplay = true
        }
    }

    func stopExtensionTimer() {
        extensionTimer?.invalidate()
        extensionTimer = nil
        extensionMachine = nil
    }

    @objc func toggleExtensionFromMenu(_ sender: Any?) {
        toggleExtension()
    }

    func cycleCity() {
        if config.cities.count <= 1 { return }
        serial += 1
        loading = false
        errorMsg = ""
        config.cityIndex = (config.cityIndex + 1) % config.cities.count
        saveConfig()
        snap = loadCacheForCity(currentCity())
        view?.needsDisplay = true
        refresh()
    }

    func cycleSkin() {
        selectSkin((config.skin + 1) % skins.count)
    }

    func cycleFont() {
        config.font = (config.font + 1) % fontNames.count
        saveConfig()
        view?.needsDisplay = true
    }

    func cycleSize() {
        config.size = (config.size + 1) % sizeScales.count
        saveConfig()
        applySize()
        clampWindow()
    }

    func selectSkin(_ idx: Int) {
        guard idx >= 0, idx < skins.count else { return }
        config.skin = idx
        skinToastName = skins[idx].name
        skinToastUntil = Date().addingTimeInterval(2.3)
        toastTimer?.invalidate()
        toastTimer = Timer.scheduledTimer(withTimeInterval: 2.3, repeats: false) { [weak self] _ in
            self?.view?.needsDisplay = true
        }
        saveConfig()
        view?.needsDisplay = true
    }

    func clampWindow() {
        guard let window = window else { return }
        let p = clampOrigin(window.frame.origin, size: window.frame.size)
        window.setFrameOrigin(p)
    }

    @objc func refreshClicked(_ sender: Any?) { refresh() }

    @objc func selectLanguageFromMenu(_ sender: NSMenuItem) {
        guard let id = sender.representedObject as? String else { return }
        applyLanguage(id)
    }

    func applyLanguage(_ raw: String) {
        config.language = Loc.normalize(raw)
        Loc.setLanguage(config.language)
        saveConfig()
        statusItem?.button?.title = Loc.isEnglish ? "Qingyu" : "晴屿"
        rebuildMenu()
        view?.needsDisplay = true
        refresh()
    }

    @objc func toggleVisibility(_ sender: Any?) {
        guard let window = window else { return }
        if window.isVisible { window.orderOut(nil) } else { window.orderFrontRegardless() }
    }

    @objc func selectCityFromMenu(_ sender: NSMenuItem) {
        guard sender.tag >= 0, sender.tag < config.cities.count else { return }
        serial += 1
        loading = false
        errorMsg = ""
        config.cityIndex = sender.tag
        saveConfig()
        snap = loadCacheForCity(currentCity())
        view?.needsDisplay = true
        refresh()
    }

    @objc func selectSkinFromMenu(_ sender: NSMenuItem) { selectSkin(sender.tag) }

    @objc func selectFontFromMenu(_ sender: NSMenuItem) {
        config.font = sender.tag
        saveConfig()
        view?.needsDisplay = true
    }

    @objc func selectSizeFromMenu(_ sender: NSMenuItem) {
        config.size = sender.tag
        saveConfig()
        applySize()
        clampWindow()
    }

    @objc func selectIntervalFromMenu(_ sender: NSMenuItem) {
        config.refreshMinutes = sender.tag
        saveConfig()
        startTimer()
    }

    @objc func selectOpacityFromMenu(_ sender: NSMenuItem) {
        config.opacity = [100, 90, 80, 70, 60, 50, 40, 30].contains(sender.tag) ? sender.tag : 100
        saveConfig()
        applyOpacity()
    }

    // ---------------- weather alarm ----------------

    @objc func toggleWeatherAlarm(_ sender: Any?) {
        config.weatherAlarmEnabled = !config.weatherAlarmEnabled
        config.weatherAlarmLastFired = ""
        saveConfig()
        syncAlarmSchedule()
    }

    @objc func setWeatherAlarmTimeFromMenu(_ sender: Any?) {
        NSApp.activate(ignoringOtherApps: true)
        let alert = NSAlert()
        alert.messageText = L("天气闹钟时间")
        alert.informativeText = L("请输入 24 小时制时间（例如 06:20）。提前 1 分钟刷新当前城市数据，到点立即播报，不等待网络。")
        let field = NSTextField(frame: NSRect(x: 0, y: 0, width: 180, height: 24))
        field.stringValue = config.weatherAlarmTime
        alert.accessoryView = field
        alert.addButton(withTitle: L("保存"))
        alert.addButton(withTitle: L("取消"))
        if alert.runModal() == .alertFirstButtonReturn {
            guard let next = normalizeAlarmTime(field.stringValue) else {
                let err = NSAlert()
                err.messageText = L("时间格式不正确")
                err.informativeText = L("请输入 24 小时制 HH:MM，例如 06:20。")
                err.addButton(withTitle: L("好"))
                err.runModal()
                return
            }
            config.weatherAlarmTime = next
            config.weatherAlarmLastFired = ""
            saveConfig()
            syncAlarmSchedule()
        }
    }

    @objc func selectAlarmRepeatFromMenu(_ sender: NSMenuItem) {
        guard let rule = sender.representedObject as? String else { return }
        config.weatherAlarmRepeat = normalizeAlarmRepeat(rule)
        config.weatherAlarmLastFired = ""
        saveConfig()
        syncAlarmSchedule()
    }

    @objc func previewWeatherAlarm(_ sender: Any?) {
        let cityName = snap?.cityName ?? currentCity().name
        let text = L("你好，这是晴屿天气的语音播报试听。") + buildWeatherAlarmText(snap, cityName: cityName, now: Date())
        notifyAndSpeakWeatherAlarm(text)
    }

    func syncAlarmSchedule() {
        alarmPreparedFor = nil
        guard config.weatherAlarmEnabled else {
            nextWeatherAlarmAt = nil
            return
        }
        nextWeatherAlarmAt = computeNextWeatherAlarm(
            now: Date(),
            time: config.weatherAlarmTime,
            repeatRule: normalizeAlarmRepeat(config.weatherAlarmRepeat),
            lastFired: config.weatherAlarmLastFired
        )
    }

    func startAlarmTimer() {
        alarmTimer?.invalidate()
        alarmTimer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            self?.checkWeatherAlarm()
        }
    }

    func checkWeatherAlarm() {
        guard config.weatherAlarmEnabled else { return }
        let now = Date()
        guard let target = nextWeatherAlarmAt else {
            syncAlarmSchedule()
            return
        }
        if target.timeIntervalSince(now) > 9 * 86400 || target.timeIntervalSince(now) < -2 * 86400 {
            syncAlarmSchedule()
            return
        }
        // 提前 1 分钟刷新当前城市数据，到点直接用已更新的数据播报，不等待网络。
        let preAt = target.addingTimeInterval(-60)
        if now >= preAt && now < target {
            if alarmPreparedFor != target {
                alarmPreparedFor = target
                if !loading { refresh() }
            }
            return
        }
        if now < target { return }
        if now.timeIntervalSince(target) > 15 * 60 {
            syncAlarmSchedule()
            return
        }
        config.weatherAlarmLastFired = alarmKey(target)
        saveConfig()
        syncAlarmSchedule()
        let cityName = snap?.cityName ?? currentCity().name
        let text = buildWeatherAlarmText(snap, cityName: cityName, now: now)
        notifyAndSpeakWeatherAlarm(text)
    }

    func notifyAndSpeakWeatherAlarm(_ text: String) {
        let escaped = text
            .replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: "\"", with: "\\\"")
            .replacingOccurrences(of: "\n", with: " ")
        let title = Loc.isEnglish ? "Qingyu Weather · Weather alarm" : "晴屿天气 · 天气闹钟"
        let script = "display notification \"\(escaped)\" with title \"\(title)\""
        let p = Process()
        p.executableURL = URL(fileURLWithPath: "/usr/bin/osascript")
        p.arguments = ["-e", script]
        try? p.run()

        let synth = NSSpeechSynthesizer()
        for v in NSSpeechSynthesizer.availableVoices {
            let id = v.rawValue.lowercased()
            let matches = Loc.isEnglish
                ? (id.contains("samantha") || id.contains("alex") || id.contains("en_us") || id.contains("en-us"))
                : (id.contains("tingting") || id.contains("meijia") || id.contains("sinji") || id.contains("zh_cn") || id.contains("zh-cn"))
            if matches {
                _ = synth.setVoice(v)
                break
            }
        }
        speechSynth = synth
        if !synth.startSpeaking(text) {
            if let sound = NSSound(named: NSSound.Name("Glass")) {
                sound.play()
            } else {
                NSSound.beep()
            }
        }
    }

    @objc func showAbout(_ sender: Any?) {
        let alert = NSAlert()
        alert.messageText = L("晴屿天气桌面组件")
        alert.informativeText = Loc.licenseText()
        alert.addButton(withTitle: L("好"))
        alert.runModal()
    }

    @objc func quitApp(_ sender: Any?) {
        saveConfig()
        NSApp.terminate(nil)
    }

    // ---------------- startup / timer ----------------

    var launchAgentURL: URL {
        return FileManager.default.homeDirectoryForCurrentUser.appendingPathComponent("Library/LaunchAgents/com.qingyu.weather.desktop.plist")
    }

    func isStartupEnabled() -> Bool {
        return FileManager.default.fileExists(atPath: launchAgentURL.path)
    }

    func runLaunchctl(_ args: [String]) {
        let p = Process()
        p.executableURL = URL(fileURLWithPath: "/bin/launchctl")
        p.arguments = args
        try? p.run()
    }

    @objc func toggleStartup(_ sender: Any?) {
        let enable = !isStartupEnabled()
        if enable {
            let exe = Bundle.main.executablePath ?? CommandLine.arguments.first ?? "/Applications/QingyuWeather.app/Contents/MacOS/QingyuWeatherDesktop"
            let plist: [String: Any] = [
                "Label": "com.qingyu.weather.desktop",
                "ProgramArguments": [exe, "--autostart"],
                "RunAtLoad": true,
                "ProcessType": "Interactive",
            ]
            if let data = try? PropertyListSerialization.data(fromPropertyList: plist, format: .xml, options: 0) {
                try? FileManager.default.createDirectory(at: launchAgentURL.deletingLastPathComponent(), withIntermediateDirectories: true)
                try? data.write(to: launchAgentURL)
                runLaunchctl(["load", "-w", launchAgentURL.path])
            }
        } else {
            if FileManager.default.fileExists(atPath: launchAgentURL.path) {
                runLaunchctl(["unload", "-w", launchAgentURL.path])
                try? FileManager.default.removeItem(at: launchAgentURL)
            }
        }
    }

    func startTimer() {
        refreshTimer?.invalidate()
        let minutes = [30, 60, 120].contains(config.refreshMinutes) ? config.refreshMinutes : 30
        refreshTimer = Timer.scheduledTimer(withTimeInterval: Double(minutes) * 60, repeats: true) { [weak self] _ in
            self?.refresh()
        }
    }

    func shutdown() {
        saveConfig()
        refreshTimer?.invalidate()
        toastTimer?.invalidate()
        alarmTimer?.invalidate()
        extensionTimer?.invalidate()
        speechSynth?.stopSpeaking()
    }
}

final class AppDelegate: NSObject, NSApplicationDelegate {
    var controller: WidgetController?

    func applicationDidFinishLaunching(_ notification: Notification) {
        NSApp.setActivationPolicy(.accessory)
        controller = WidgetController()
    }

    func applicationWillTerminate(_ notification: Notification) {
        controller?.shutdown()
    }
}

let app = NSApplication.shared
let appDelegate = AppDelegate()
app.delegate = appDelegate
app.setActivationPolicy(.accessory)
app.run()