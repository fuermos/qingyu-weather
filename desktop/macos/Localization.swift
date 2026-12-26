// 晴屿天气桌面端轻量多语言（macOS / Swift）。
// 英文词条来自 App 包内 i18n-en.json（与 Android / Windows / Ubuntu 共享），
// 动态文案由正则规则兜底；默认 zh，可选 en。

import Foundation

func L(_ text: String) -> String { Loc.T(text) }

enum Loc {
    static var language = "zh"
    private static var exact: [String: String] = [:]
    private static var loaded = false
    private static var rules: [(NSRegularExpression, ([String]) -> String)] = []

    static var isEnglish: Bool { language == "en" }

    static func normalize(_ raw: String?) -> String {
        return (raw ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == "en" ? "en" : "zh"
    }

    static func setLanguage(_ raw: String?) {
        language = normalize(raw)
        ensureLoaded()
    }

    static func monthShort(_ month: Int) -> String {
        let names = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]
        return (month >= 1 && month <= 12) ? names[month - 1] : String(month)
    }

    static func CompactDay(_ zh: String) -> String {
        if !isEnglish { return zh }
        switch zh {
        case "今天": return "Today"
        case "明天": return "Tmrw"
        case "后天": return "Day 2"
        default: return T(zh)
        }
    }

    static func Term(_ term: String) -> String {
        if !isEnglish { return term }
        if term == "小雪" { return "Minor Snow" }
        if term == "大雪" { return "Major Snow" }
        return T(term)
    }

    static func licenseText() -> String {
        if isEnglish {
            return "Open source · MIT License\n\nWeather and air quality data: Open-Meteo (CC BY 4.0)\nBundled fonts: Noto Sans SC, LXGW WenKai (SIL OFL 1.1)\n\nData and forecasts are for reference only; follow your local meteorological service.\nFull license texts are included in the app bundle."
        }
        return "开源 MIT License\n\n天气与空气质量数据：Open-Meteo（CC BY 4.0）\n内置字体：Noto Sans SC、LXGW WenKai（SIL OFL 1.1）\n\n数据与预报仅供参考，请以当地气象台发布为准。\n许可全文随应用包附带。"
    }

    private static func ensureLoaded() {
        if loaded { return }
        loaded = true
        if let url = Bundle.main.url(forResource: "i18n-en", withExtension: "json"),
           let data = try? Data(contentsOf: url),
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            var dict: [String: String] = [:]
            for (k, v) in obj {
                if let s = v as? String { dict[k] = s }
            }
            exact = dict
        }
        buildRules()
    }

    private static func add(_ pattern: String, _ render: @escaping ([String]) -> String) {
        if let re = try? NSRegularExpression(pattern: pattern, options: []) {
            rules.append((re, render))
        }
    }

    private static func buildRules() {
        add("^(\\d+)月(\\d+)日 (.+)$") { m in "\(Loc.monthShort(Int(m[0]) ?? 1)) \(m[1]) \(Loc.T(m[2]))" }
        add("^(\\d+)/(\\d+) (.+)$") { m in "\(Loc.monthShort(Int(m[0]) ?? 1))/\(m[1]) \(Loc.T(m[2]))" }
        add("^(\\d+)时$") { m in "\(m[0]):00" }
        add("^(\\d+)天(\\d+)小时$") { m in "\(m[0])d \(m[1])h" }
        add("^(\\d+)小时(\\d+)分$") { m in "\(m[0])h \(m[1])m" }
        add("^(\\d+)分钟$") { m in "\(m[0]) min" }
        add("^日照 (\\d+)小时(\\d+)分$") { m in "Daylight \(m[0])h \(m[1])m" }

        add("^日出 (.+) · 日落 (.+) · 日照 (\\d+)小时(\\d+)分$") { m in "Sunrise \(m[0]) · Sunset \(m[1]) · Daylight \(m[2])h \(m[3])m" }
        add("^日出 (.+) · 日落 (.+)$") { m in "Sunrise \(m[0]) · Sunset \(m[1])" }
        add("^日出 (.+)$") { m in "Sunrise \(m[0])" }
        add("^日落 (.+)$") { m in "Sunset \(m[0])" }

        add("^体感 (-?\\d+)° · 湿度 (\\d+)%$") { m in "Feels \(m[0])° · Humidity \(m[1])%" }
        add("^最高 (-?\\d+)° / 最低 (-?\\d+)°$") { m in "High \(m[0])° / Low \(m[1])°" }
        add("^(.+) (\\d+)级 · (\\d+) km/h$") { m in "\(Loc.T(m[0])) · Force \(m[1]) · \(m[2]) km/h" }
        add("^AQI (\\d+) (.+)$") { m in "AQI \(m[0]) \(Loc.T(m[1]))" }
        add("^(.+) · (.+) 更新$") { m in "\(Loc.T(m[0])) · updated \(m[1])" }
        add("^主题已切换：(.+)$") { m in "Theme switched: \(Loc.T(m[0]))" }
        add("^主题：(.+) · 右键菜单$") { m in "Theme: \(Loc.T(m[0])) · Right-click menu" }

        add("^今天 (\\d+:\\d+)–(\\d+:\\d+) 散步$") { m in "Walk today \(m[0])–\(m[1])" }
        add("^明天 (\\d+:\\d+)–(\\d+:\\d+) 散步$") { m in "Walk tomorrow \(m[0])–\(m[1])" }
        add("^今天 (\\d+:\\d+)–(\\d+:\\d+) 骑摩托$") { m in "Ride today \(m[0])–\(m[1])" }
        add("^明天 (\\d+:\\d+)–(\\d+:\\d+) 骑摩托$") { m in "Ride tomorrow \(m[0])–\(m[1])" }
        add("^明天日出 (\\d+:\\d+)，白天光线充足时再骑车$") { m in "Tomorrow's sunrise \(m[0]), ride again in daylight" }
        add("^当前 (-?\\d+)°，骑行注意保暖与防风$") { m in "Now \(m[0])° — dress warm and block the wind" }
        add("^气温 (-?\\d+)°$") { m in "Temp \(m[0])°" }
        add("^降水 (\\d+)%$") { m in "Rain \(m[0])%" }
        add("^当前 (-?\\d+)°，外出注意体感温度$") { m in "Now \(m[0])° — dress for how it feels" }
        add("^明天日出 (\\d+:\\d+)，白天合适时段气温更舒适$") { m in "Tomorrow's sunrise \(m[0]), daytime feels more comfortable" }
        add("^明天日出 (\\d+:\\d+)$") { m in "Tomorrow's sunrise \(m[0])" }
        add("^CPU 负载 (\\d+)% \\(([\\d.]+)\\) · 内存 (.+)$") { m in "CPU load \(m[0])% (\(m[1])) · RAM \(m[2])" }
        add("^CPU 负载 (\\d+)%$") { m in "CPU load \(m[0])%" }
        add("^内存 (.+)$") { m in "RAM \(m[0])" }
        add("^磁盘可用 (.+) / (.+) · 已运行 (.+)$") { m in "Disk free \(m[0]) / \(m[1]) · Uptime \(Loc.T(m[2]))" }
        add("^磁盘可用 (.+)$") { m in "Disk free \(m[0])" }
        add("^已运行 (.+)$") { m in "Uptime \(Loc.T(m[0]))" }

        add("^天气闹钟（(.+?) (\\d{1,2}:\\d{2})）$") { m in "Weather alarm (\(Loc.T(m[0])) \(m[1]))" }
        add("^天气闹钟（未开启）$") { _ in "Weather alarm (off)" }
        add("^重复：(.+)$") { m in "Repeat: \(Loc.T(m[0]))" }
        add("^设置时间…（当前 (\\d{1,2}:\\d{2})）$") { m in "Set time… (now \(m[0]))" }
        add("^(.+)，这是晴屿天气的语音播报试听。$") { m in "\(Loc.T(m[0])), this is a Qingyu Weather preview." }
        add("^(.+?) (\\d{1,2}:\\d{2})$") { m in "\(Loc.T(m[0])) \(m[1])" }
    }

    static func T(_ text: String) -> String {
        if !isEnglish || text.isEmpty { return text }
        ensureLoaded()
        if let v = exact[text] { return v }
        let ns = text as NSString
        let full = NSRange(location: 0, length: ns.length)
        for (re, render) in rules {
            guard let m = re.firstMatch(in: text, options: [], range: full) else { continue }
            var groups: [String] = []
            for i in 1..<m.numberOfRanges {
                let r = m.range(at: i)
                groups.append(r.location == NSNotFound ? "" : ns.substring(with: r))
            }
            return render(groups)
        }
        return fallback(text)
    }

    private static func fallback(_ text: String) -> String {
        if text.count > 260 { return text }
        for sep in [" · ", " / ", "、", "，", ", "] {
            if !text.contains(sep) { continue }
            let parts = text.components(separatedBy: sep)
            if parts.count < 2 || parts.count > 8 { continue }
            var changed = false
            var out: [String] = []
            for p in parts {
                let t = T(p)
                if t != p { changed = true }
                out.append(t)
            }
            if changed { return out.joined(separator: sep == "，" ? ", " : sep) }
        }
        return text
    }
}