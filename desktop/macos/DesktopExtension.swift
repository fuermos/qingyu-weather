// 晴屿天气 · macOS 桌面扩展包（随 App 编译打包，主体紧凑组件保持不变）
// 仅在展开时由 WidgetController 每 5 秒采样一次本机状态；收起后停止采样。

import Cocoa
import Foundation
import Darwin

let desktopExtensionPanelHeight: CGFloat = 194

struct DesktopExtensionPanelContent {
    let title: String
    let verdict: String
    let headline: String
    let detail: String
    let ridingVerdict: String
    let ridingHeadline: String
    let ridingDetail: String
    let sunLine: String
    let machinePrimary: String
    let machineSecondary: String
    let machineHint: String
}

func extensionParseClock(_ raw: String) -> Int {
    var text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
    if let t = text.firstIndex(of: "T") {
        text = String(text[text.index(after: t)...])
    }
    guard text.count >= 5 else { return -1 }
    let parts = String(text.prefix(5)).split(separator: ":", omittingEmptySubsequences: false)
    guard parts.count == 2, let h = Int(parts[0]), let m = Int(parts[1]),
          h >= 0, h <= 23, m >= 0, m <= 59 else { return -1 }
    return h * 60 + m
}

private func extensionFormatClock(_ minutes: Int) -> String {
    let n = ((minutes % 1440) + 1440) % 1440
    return String(format: "%02d:%02d", n / 60, n % 60)
}

private func extensionNormalizeClock(_ raw: String) -> String {
    let m = extensionParseClock(raw)
    return m < 0 ? "--:--" : extensionFormatClock(m)
}

private func extensionIsWetOrSevere(_ code: Int) -> Bool {
    return code == 45 || code == 48 ||
        (code >= 51 && code <= 67) ||
        (code >= 71 && code <= 77) ||
        (code >= 80 && code <= 99)
}

private func extensionHourOf(_ hp: HourPoint, currentTime: String) -> Int {
    if hp.hour >= 0 && hp.hour <= 23 { return hp.hour }
    if hp.label == "现在" && currentTime.count >= 13 {
        let start = currentTime.index(currentTime.startIndex, offsetBy: 11)
        let end = currentTime.index(start, offsetBy: 2)
        if let h = Int(currentTime[start..<end]), h >= 0 && h <= 23 { return h }
    }
    var digits = ""
    for ch in hp.label {
        if ch.isNumber { digits.append(ch) } else if !digits.isEmpty { break }
    }
    if let h = Int(digits), h >= 0 && h <= 23 { return h }
    return -1
}

private func extensionWindText(_ wind: Double) -> String {
    if wind <= 0 { return "" }
    if wind <= 12 { return "微风" }
    if wind <= 25 { return "风很轻" }
    if wind <= 38 { return "有风" }
    return "风偏大"
}

private func extensionReason(_ hp: HourPoint, fallbackWind: Double) -> String {
    var parts = ["气温 \(hp.temp)°"]
    if hp.precipProb >= 30 { parts.append("降水 \(hp.precipProb)%") }
    let wt = extensionWindText(hp.windSpeed > 0 ? hp.windSpeed : fallbackWind)
    if !wt.isEmpty { parts.append(wt) }
    return "优先时段 · " + parts.joined(separator: " · ")
}

func desktopExtensionWalkingAdvice(_ snap: WeatherSnapshot?, now: Date = Date()) -> DesktopExtensionPanelContent {
    var verdict = "暂不建议"
    var headline = "暂无散步建议"
    var detail = "刷新天气后显示散步建议"
    var sunriseText = "--:--"
    var sunsetText = "--:--"
    var daylight = ""
    var hasSunTimes = false

    if let snap = snap {
        let today = snap.daily.first
        let tomorrow = snap.daily.count > 1 ? snap.daily[1] : nil
        let parsedSr = extensionParseClock(today?.sunrise ?? "")
        let parsedSs = extensionParseClock(today?.sunset ?? "")
        let hasTodaySun = parsedSr >= 0 && parsedSs >= 0 && parsedSs > parsedSr
        sunriseText = extensionNormalizeClock(today?.sunrise ?? "")
        sunsetText = extensionNormalizeClock(today?.sunset ?? "")
        hasSunTimes = hasTodaySun
        if hasTodaySun {
            let mins = parsedSs - parsedSr
            daylight = "日照 \(mins / 60)小时\(mins % 60)分"
        }
        let sunrise = hasTodaySun ? parsedSr : 6 * 60
        let sunset = hasTodaySun ? parsedSs : 19 * 60
        let parsedTomorrowSr = extensionParseClock(tomorrow?.sunrise ?? "")
        let tomorrowSunrise = parsedTomorrowSr >= 0 ? parsedTomorrowSr : sunrise
        let comps = Calendar.current.dateComponents([.hour, .minute], from: now)
        let nowMin = (comps.hour ?? 0) * 60 + (comps.minute ?? 0)

        if snap.hourly.isEmpty {
            let bad = extensionIsWetOrSevere(snap.code) || snap.windSpeed > 40
            verdict = bad ? "暂不建议" : "可以散步"
            headline = bad ? "当前暂不建议户外散步" : "当前可以出门走走"
            detail = bad ? "有降水或风力偏大，建议室内活动" : "当前 \(Int(snap.currentTemp.rounded()))°，外出注意体感温度"
        } else {
            let count = min(24, snap.hourly.count)
            var ok = [Bool](repeating: false, count: count)
            var minsArr = [Int](repeating: 0, count: count)
            var dayArr = [Int](repeating: 0, count: count)
            var scoreArr = [Int](repeating: 0, count: count)
            var prevMinutes = -1
            var dayOffset = 0

            for i in 0..<count {
                let hp = snap.hourly[i]
                let h = extensionHourOf(hp, currentTime: snap.currentTime)
                if h < 0 { continue }
                let mins = h * 60
                if i == 0 {
                    dayOffset = 0
                } else if mins < prevMinutes {
                    dayOffset += 1
                }
                prevMinutes = mins
                minsArr[i] = mins
                dayArr[i] = dayOffset
                if dayOffset > 1 { continue }
                if dayOffset == 0 && mins < nowMin { continue }
                let rise = dayOffset == 0 ? sunrise : tomorrowSunrise
                if mins < rise || mins + 30 > sunset { continue }
                if extensionIsWetOrSevere(hp.code) || hp.precipProb >= 60 { continue }
                let temp = Double(hp.temp)
                if temp >= 36 || temp <= -5 { continue }
                let wind = hp.windSpeed > 0 ? hp.windSpeed : snap.windSpeed
                if wind > 50 { continue }
                var score = 60
                if temp >= 15 && temp <= 26 { score += 26 }
                else if temp >= 10 && temp <= 29 { score += 12 }
                else if temp >= 5 && temp <= 32 { score += 0 }
                else { score -= 18 }
                if wind <= 20 { score += 8 }
                else if wind <= 35 { score += 2 }
                else { score -= 14 }
                if hp.precipProb >= 35 { score -= 12 }
                let hour = mins / 60
                let midday = hour >= 11 && hour <= 15
                let sunny = hp.code == 0 || hp.code == 1
                if midday && sunny { score -= 10 }
                if temp >= 30 && hour >= 11 && hour <= 16 { score -= 16 }
                if mins <= rise + 120 || mins >= sunset - 150 { score += 6 }
                if score < 60 { continue }
                ok[i] = true
                scoreArr[i] = score
            }

            var best = -1
            for i in 0..<count where ok[i] {
                if best < 0 || scoreArr[i] > scoreArr[best] ||
                    (scoreArr[i] == scoreArr[best] &&
                        dayArr[i] * 1440 + minsArr[i] < dayArr[best] * 1440 + minsArr[best]) {
                    best = i
                }
            }

            if best >= 0 {
                let nextOk = best + 1 < count && ok[best + 1] &&
                    dayArr[best + 1] == dayArr[best] && minsArr[best + 1] - minsArr[best] == 60
                let endIdx = nextOk ? best + 1 : best
                let dayLabel = dayArr[best] == 0 ? "今天" : "明天"
                let hp = snap.hourly[best]
                verdict = "适合散步"
                headline = "\(dayLabel) \(extensionFormatClock(minsArr[best]))–\(extensionFormatClock(min(minsArr[endIdx] + 60, sunset))) 散步"
                detail = extensionReason(hp, fallbackWind: snap.windSpeed)
            } else if hasTodaySun && nowMin >= sunset {
                verdict = "今晚已过"
                headline = "今天日落已过，明天再出门走走"
                detail = "明天日出 \(extensionNormalizeClock(tomorrow?.sunrise ?? ""))，白天合适时段气温更舒适"
            } else {
                verdict = "暂不建议"
                headline = "今天暂不建议户外散步"
                if extensionIsWetOrSevere(snap.code) || (today?.precipProb ?? 0) >= 50 {
                    detail = "有降水，建议改为室内活动"
                } else if snap.windSpeed > 39 {
                    detail = "风力较大，建议改为室内活动"
                } else if (today?.high ?? 0) >= 35 {
                    detail = "午后气温过高，建议避开高温时段"
                } else if (today?.low ?? 0) <= -5 {
                    detail = "气温过低，建议改为室内活动"
                } else {
                    detail = "剩余时段条件一般，建议选择更稳定时段或室内活动"
                }
            }
        }
    }

    let sunLine = hasSunTimes
        ? "日出 \(sunriseText) · 日落 \(sunsetText)" + (daylight.isEmpty ? "" : " · \(daylight)")
        : "日出日落 · 当前数据源暂未提供"
    return DesktopExtensionPanelContent(
        title: "扩展面板 · 散步、骑行与机器",
        verdict: verdict,
        headline: headline,
        detail: detail,
        ridingVerdict: "暂不建议",
        ridingHeadline: "暂无骑行建议",
        ridingDetail: "刷新天气后显示骑行建议",
        sunLine: sunLine,
        machinePrimary: "",
        machineSecondary: "",
        machineHint: ""
    )
}

struct ExtensionMachineSnapshot {
    let load1: Double
    let loadPercent: Int
    let cores: Int
    let memUsedGb: Double
    let memTotalGb: Double
    let memPercent: Int
    let diskFreeGb: Double
    let diskTotalGb: Double
    let uptimeSec: Double
    let sampledAt: Date
}

final class DesktopExtensionMachineProbe {
    private let pageSize: UInt64 = UInt64(vm_kernel_page_size)

    func sample() -> ExtensionMachineSnapshot {
        let cores = max(1, ProcessInfo.processInfo.processorCount)
        var loads = [Double](repeating: 0, count: 3)
        let gotLoad = loads.withUnsafeMutableBufferPointer { buf -> Int32 in
            guard let base = buf.baseAddress else { return 0 }
            return getloadavg(base, 3)
        }
        let load1 = gotLoad > 0 ? max(0, loads[0]) : 0
        let loadPercent = max(0, min(100, Int((load1 / Double(cores) * 100).rounded())))

        let totalBytes = ProcessInfo.processInfo.physicalMemory
        var memUsedBytes: UInt64 = 0
        var stats = vm_statistics64_data_t()
        var count = mach_msg_type_number_t(MemoryLayout<vm_statistics64_data_t>.size / MemoryLayout<integer_t>.size)
        let kr: kern_return_t = withUnsafeMutablePointer(to: &stats) { ptr in
            ptr.withMemoryRebound(to: integer_t.self, capacity: Int(count)) { intPtr in
                host_statistics64(mach_host_self(), HOST_VM_INFO64, intPtr, &count)
            }
        }
        if kr == KERN_SUCCESS {
            let usedPages = UInt64(stats.active_count) + UInt64(stats.wire_count) + UInt64(stats.compressor_page_count)
            memUsedBytes = usedPages * pageSize
        }
        if memUsedBytes > totalBytes { memUsedBytes = totalBytes }
        let totalGb = Double(totalBytes) / 1024.0 / 1024.0 / 1024.0
        let usedGb = Double(memUsedBytes) / 1024.0 / 1024.0 / 1024.0
        let memPercent = totalBytes > 0 ? Int((Double(memUsedBytes) * 100.0 / Double(totalBytes)).rounded()) : 0

        var diskFreeBytes: Int64 = 0
        var diskTotalBytes: Int64 = 0
        if let attrs = try? FileManager.default.attributesOfFileSystem(forPath: "/") {
            diskFreeBytes = (attrs[.systemFreeSize] as? NSNumber)?.int64Value ?? 0
            diskTotalBytes = (attrs[.systemSize] as? NSNumber)?.int64Value ?? 0
        }
        let gb = 1024.0 * 1024.0 * 1024.0
        return ExtensionMachineSnapshot(
            load1: load1,
            loadPercent: loadPercent,
            cores: cores,
            memUsedGb: usedGb,
            memTotalGb: totalGb,
            memPercent: memPercent,
            diskFreeGb: Double(diskFreeBytes) / gb,
            diskTotalGb: Double(diskTotalBytes) / gb,
            uptimeSec: ProcessInfo.processInfo.systemUptime,
            sampledAt: Date()
        )
    }
}

func extensionFormatGb(_ gb: Double) -> String {
    guard gb.isFinite, gb > 0 else { return "0 GB" }
    return gb >= 100 ? String(format: "%.0f GB", gb) : String(format: "%.1f GB", gb)
}

func extensionFormatUptime(_ sec: Double) -> String {
    let totalMinutes = Int(max(0, sec) / 60)
    let days = totalMinutes / 1440
    let hours = (totalMinutes % 1440) / 60
    let mins = totalMinutes % 60
    if days >= 1 { return "\(days)天\(hours)小时" }
    if hours >= 1 { return "\(hours)小时\(mins)分" }
    return "\(max(1, mins))分钟"
}

func desktopExtensionRidingAdvice(_ snap: WeatherSnapshot?, now: Date = Date()) -> (verdict: String, headline: String, detail: String) {
    var verdict = "暂不建议"
    var headline = "暂无骑行建议"
    var detail = "刷新天气后显示骑行建议"
    guard let snap = snap else {
        return (verdict: verdict, headline: headline, detail: detail)
    }
    let today = snap.daily.first
    let tomorrow = snap.daily.count > 1 ? snap.daily[1] : nil
    let parsedSr = extensionParseClock(today?.sunrise ?? "")
    let parsedSs = extensionParseClock(today?.sunset ?? "")
    let hasTodaySun = parsedSr >= 0 && parsedSs >= 0 && parsedSs > parsedSr
    let sunrise = hasTodaySun ? parsedSr : 6 * 60
    let sunset = hasTodaySun ? parsedSs : 19 * 60
    let parsedTomorrowSr = extensionParseClock(tomorrow?.sunrise ?? "")
    let tomorrowSunrise = parsedTomorrowSr >= 0 ? parsedTomorrowSr : sunrise
    let parsedTomorrowSs = extensionParseClock(tomorrow?.sunset ?? "")
    let tomorrowSunset = parsedTomorrowSs > tomorrowSunrise ? parsedTomorrowSs : sunset
    let comps = Calendar.current.dateComponents([.hour, .minute], from: now)
    let nowMin = (comps.hour ?? 0) * 60 + (comps.minute ?? 0)

    if snap.hourly.isEmpty {
        let bad = extensionIsWetOrSevere(snap.code) || snap.windSpeed > 35
        verdict = bad ? "暂不建议" : "适合骑行"
        headline = bad ? "当前暂不建议骑摩托" : "当前可以骑车出发"
        detail = bad ? "有降水或风力偏大，请改乘其他交通" : "当前 \(Int(snap.currentTemp.rounded()))°，骑行注意保暖与防风"
        return (verdict: verdict, headline: headline, detail: detail)
    }

    let count = min(24, snap.hourly.count)
    var ok = [Bool](repeating: false, count: count)
    var minsArr = [Int](repeating: 0, count: count)
    var dayArr = [Int](repeating: 0, count: count)
    var scoreArr = [Int](repeating: 0, count: count)
    var prevMinutes = -1
    var dayOffset = 0
    for i in 0..<count {
        let hp = snap.hourly[i]
        let h = extensionHourOf(hp, currentTime: snap.currentTime)
        if h < 0 { continue }
        let mins = h * 60
        if i == 0 {
            dayOffset = 0
        } else if mins < prevMinutes {
            dayOffset += 1
        }
        prevMinutes = mins
        minsArr[i] = mins
        dayArr[i] = dayOffset
        if dayOffset > 1 { continue }
        if dayOffset == 0 && mins < nowMin { continue }
        let rise = dayOffset == 0 ? sunrise : tomorrowSunrise
        let set = dayOffset == 0 ? sunset : tomorrowSunset
        // 骑行只在白天光线充足时推荐：日出后 1 小时到日落前 1 小时。
        if mins < rise + 60 || mins + 60 > set - 60 { continue }
        if extensionIsWetOrSevere(hp.code) || hp.precipProb >= 40 { continue }
        let temp = Double(hp.temp)
        if temp >= 36 || temp <= 0 { continue }
        let wind = hp.windSpeed > 0 ? hp.windSpeed : snap.windSpeed
        if wind > 35 { continue }
        if let aqi = snap.aqi, aqi > 150 { continue }
        var score = 72
        if temp >= 15 && temp <= 26 { score += 18 }
        else if temp >= 10 && temp <= 29 { score += 10 }
        else if temp >= 5 && temp <= 32 { score += 0 }
        else { score -= 16 }
        if wind <= 15 { score += 10 }
        else if wind <= 25 { score += 4 }
        else { score -= 10 }
        if let aqi = snap.aqi {
            if aqi <= 50 { score += 8 }
            else if aqi <= 100 { score += 2 }
            else { score -= 12 }
        }
        if hp.precipProb <= 10 { score += 6 }
        else if hp.precipProb >= 25 { score -= 10 }
        let hour = mins / 60
        if temp >= 30 && hour >= 11 && hour <= 16 { score -= 12 }
        if score < 68 { continue }
        ok[i] = true
        scoreArr[i] = score
    }

    var best = -1
    for i in 0..<count where ok[i] {
        if best < 0 || scoreArr[i] > scoreArr[best] ||
            (scoreArr[i] == scoreArr[best] &&
                dayArr[i] * 1440 + minsArr[i] < dayArr[best] * 1440 + minsArr[best]) {
            best = i
        }
    }
    if best >= 0 {
        let nextOk = best + 1 < count && ok[best + 1] &&
            dayArr[best + 1] == dayArr[best] && minsArr[best + 1] - minsArr[best] == 60
        let endIdx = nextOk ? best + 1 : best
        let maxEnd = dayArr[best] == 0 ? sunset : tomorrowSunset
        let dayLabel = dayArr[best] == 0 ? "今天" : "明天"
        let hp = snap.hourly[best]
        verdict = "适合骑行"
        headline = "\(dayLabel) \(extensionFormatClock(minsArr[best]))–\(extensionFormatClock(min(minsArr[endIdx] + 60, maxEnd))) 骑摩托"
        detail = extensionReason(hp, fallbackWind: snap.windSpeed)
        return (verdict: verdict, headline: headline, detail: detail)
    }
    if hasTodaySun && nowMin >= sunset {
        verdict = "今晚已过"
        headline = "今天日落已过，明天再骑车出发"
        detail = "明天日出 \(extensionNormalizeClock(tomorrow?.sunrise ?? ""))，白天光线充足时再骑车"
        return (verdict: verdict, headline: headline, detail: detail)
    }
    verdict = "暂不建议"
    headline = "今天暂不建议骑摩托"
    let wetOrFog = extensionIsWetOrSevere(snap.code) || (today?.precipProb ?? 0) >= 40 ||
        snap.hourly.contains { extensionIsWetOrSevere($0.code) || $0.precipProb >= 40 }
    if wetOrFog {
        detail = "有降水或大雾，骑摩托请改乘其他交通"
    } else if snap.windSpeed > 35 {
        detail = "风力较大，骑摩托请改乘其他交通"
    } else if (today?.high ?? 0) >= 35 {
        detail = "午后气温过高，建议避开高温时段"
    } else if (today?.low ?? 0) <= 0 {
        detail = "气温过低，骑摩托请改乘其他交通"
    } else {
        detail = "剩余时段条件一般，建议改乘其他交通"
    }
    return (verdict: verdict, headline: headline, detail: detail)
}

func desktopExtensionPanelContent(snap: WeatherSnapshot?, machine: ExtensionMachineSnapshot?, now: Date = Date()) -> DesktopExtensionPanelContent {
    var content = desktopExtensionWalkingAdvice(snap, now: now)
    let riding = desktopExtensionRidingAdvice(snap, now: now)
    let primary: String
    let secondary: String
    if let st = machine {
        primary = "CPU 负载 \(st.loadPercent)% (\(String(format: "%.2f", st.load1))) · 内存 \(st.memPercent)% (\(String(format: "%.1f", st.memUsedGb))/\(String(format: "%.1f", st.memTotalGb)) GB)"
        secondary = "磁盘可用 \(extensionFormatGb(st.diskFreeGb)) / \(extensionFormatGb(st.diskTotalGb)) · 已运行 \(extensionFormatUptime(st.uptimeSec))"
    } else {
        primary = "机器状态采样中…"
        secondary = "仅在展开时每 5 秒更新，收起后停止采集"
    }
    content = DesktopExtensionPanelContent(
        title: content.title,
        verdict: content.verdict,
        headline: content.headline,
        detail: content.detail,
        ridingVerdict: riding.verdict,
        ridingHeadline: riding.headline,
        ridingDetail: riding.detail,
        sunLine: content.sunLine,
        machinePrimary: primary,
        machineSecondary: secondary,
        machineHint: "仅在展开时每 5 秒更新，收起后停止采集"
    )
    return content
}