// 晴屿天气 · Ubuntu / GNOME Shell 桌面扩展包（随扩展安装，主体界面默认仍为紧凑模式）
// 纯函数模块：不依赖 GI，可在 Node 中直接导入做单元测试。

export function parseClock(raw) {
    if (!raw || typeof raw !== 'string')
        return -1;
    let text = raw.trim();
    const t = text.indexOf('T');
    if (t >= 0 && text.length >= t + 6)
        text = text.slice(t + 1, t + 6);
    const m = /^(\d{1,2}):(\d{2})/.exec(text);
    if (!m)
        return -1;
    const h = Number(m[1]), min = Number(m[2]);
    if (h < 0 || h > 23 || min < 0 || min > 59)
        return -1;
    return h * 60 + min;
}

function fmtClock(mins) {
    const n = ((mins % 1440) + 1440) % 1440;
    return `${String(Math.floor(n / 60)).padStart(2, '0')}:${String(n % 60).padStart(2, '0')}`;
}

function normalizeClock(raw) {
    const m = parseClock(raw);
    return m < 0 ? '--:--' : fmtClock(m);
}

function isWetOrSevere(code) {
    return code === 45 || code === 48 ||
        (code >= 51 && code <= 67) ||
        (code >= 71 && code <= 77) ||
        (code >= 80 && code <= 99);
}

function hourOf(hp, currentTime) {
    if (Number.isInteger(hp.hour) && hp.hour >= 0 && hp.hour <= 23)
        return hp.hour;
    if (hp.label === '现在' && currentTime && currentTime.length >= 13) {
        const h = Number(currentTime.slice(11, 13));
        if (Number.isInteger(h) && h >= 0 && h <= 23)
            return h;
    }
    const m = /(\d{1,2})/.exec(String(hp.label || ''));
    if (!m)
        return -1;
    const h = Number(m[1]);
    return h >= 0 && h <= 23 ? h : -1;
}

function windText(wind) {
    if (wind <= 0)
        return '';
    if (wind <= 12)
        return '微风';
    if (wind <= 25)
        return '风很轻';
    if (wind <= 38)
        return '有风';
    return '风偏大';
}

function reasonFor(hp, fallbackWind) {
    const parts = [`气温 ${hp.temp}°`];
    if (hp.precipProb >= 30)
        parts.push(`降水 ${hp.precipProb}%`);
    const wt = windText(hp.windSpeed > 0 ? hp.windSpeed : fallbackWind);
    if (wt)
        parts.push(wt);
    return '优先时段 · ' + parts.join(' · ');
}

export function formatSunLine(advice) {
    if (!advice || !advice.hasSunTimes)
        return '日出日落 · 当前数据源暂未提供';
    return `日出 ${advice.sunrise} · 日落 ${advice.sunset}` +
        (advice.daylight ? ` · ${advice.daylight}` : '');
}

export function buildWalkingAdvice(snap, now = new Date()) {
    const result = {
        verdict: '暂不建议',
        headline: '暂无散步建议',
        detail: '',
        sunrise: '--:--',
        sunset: '--:--',
        daylight: '',
        hasSunTimes: false,
    };
    if (!snap) {
        result.detail = '刷新天气后显示散步建议';
        return result;
    }
    const today = snap.daily && snap.daily.length > 0 ? snap.daily[0] : null;
    const tomorrow = snap.daily && snap.daily.length > 1 ? snap.daily[1] : null;
    const sr = parseClock(today?.sunrise);
    const ss = parseClock(today?.sunset);
    const hasTodaySun = sr >= 0 && ss >= 0 && ss > sr;
    result.sunrise = normalizeClock(today?.sunrise);
    result.sunset = normalizeClock(today?.sunset);
    result.hasSunTimes = hasTodaySun;
    if (hasTodaySun) {
        const mins = ss - sr;
        result.daylight = `日照 ${Math.floor(mins / 60)}小时${mins % 60}分`;
    }
    const sunrise = hasTodaySun ? sr : 6 * 60;
    const sunset = hasTodaySun ? ss : 19 * 60;
    let tomorrowSunrise = parseClock(tomorrow?.sunrise);
    if (tomorrowSunrise < 0)
        tomorrowSunrise = sunrise;
    const nowMin = now.getHours() * 60 + now.getMinutes();

    if (!Array.isArray(snap.hourly) || snap.hourly.length === 0) {
        const bad = isWetOrSevere(snap.code) || snap.windSpeed > 40;
        result.verdict = bad ? '暂不建议' : '可以散步';
        result.headline = bad ? '当前暂不建议户外散步' : '当前可以出门走走';
        result.detail = bad ? '有降水或风力偏大，建议室内活动' : `当前 ${round(snap.currentTemp)}°，外出注意体感温度`;
        return result;
    }

    const count = Math.min(24, snap.hourly.length);
    const ok = new Array(count).fill(false);
    const minsArr = new Array(count).fill(0);
    const dayArr = new Array(count).fill(0);
    const scoreArr = new Array(count).fill(0);
    let prevMinutes = -1;
    let dayOffset = 0;
    for (let i = 0; i < count; i++) {
        const hp = snap.hourly[i];
        const h = hourOf(hp, snap.currentTime);
        if (h < 0)
            continue;
        const mins = h * 60;
        if (i === 0) {
            dayOffset = 0;
        } else if (mins < prevMinutes) {
            dayOffset++;
        }
        prevMinutes = mins;
        minsArr[i] = mins;
        dayArr[i] = dayOffset;
        if (dayOffset > 1)
            continue;
        if (dayOffset === 0 && mins < nowMin)
            continue;
        const rise = dayOffset === 0 ? sunrise : tomorrowSunrise;
        const set = dayOffset === 0 ? sunset : sunset;
        if (mins < rise || mins + 30 > set)
            continue;
        if (isWetOrSevere(hp.code) || hp.precipProb >= 60)
            continue;
        const temp = Number(hp.temp) || 0;
        if (temp >= 36 || temp <= -5)
            continue;
        const wind = hp.windSpeed > 0 ? hp.windSpeed : (snap.windSpeed || 0);
        if (wind > 50)
            continue;
        let score = 60;
        if (temp >= 15 && temp <= 26) score += 26;
        else if (temp >= 10 && temp <= 29) score += 12;
        else if (temp >= 5 && temp <= 32) score += 0;
        else score -= 18;
        if (wind <= 20) score += 8;
        else if (wind <= 35) score += 2;
        else score -= 14;
        if (hp.precipProb >= 35) score -= 12;
        const hour = mins / 60;
        const midday = hour >= 11 && hour <= 15;
        const sunny = hp.code === 0 || hp.code === 1;
        if (midday && sunny) score -= 10;
        if (temp >= 30 && hour >= 11 && hour <= 16) score -= 16;
        if (mins <= rise + 120 || mins >= set - 150) score += 6;
        if (score < 60)
            continue;
        ok[i] = true;
        scoreArr[i] = score;
    }

    let best = -1;
    for (let i = 0; i < count; i++) {
        if (!ok[i])
            continue;
        if (best < 0 || scoreArr[i] > scoreArr[best] ||
            (scoreArr[i] === scoreArr[best] &&
                dayArr[i] * 1440 + minsArr[i] < dayArr[best] * 1440 + minsArr[best]))
            best = i;
    }
    if (best >= 0) {
        const endIdx = best + 1 < count && ok[best + 1] &&
            dayArr[best + 1] === dayArr[best] && minsArr[best + 1] - minsArr[best] === 60
            ? best + 1 : best;
        const dayLabel = dayArr[best] === 0 ? '今天' : '明天';
        const hp = snap.hourly[best];
        result.verdict = '适合散步';
        result.headline = `${dayLabel} ${fmtClock(minsArr[best])}–${fmtClock(Math.min(minsArr[endIdx] + 60, sunset))} 散步`;
        result.detail = reasonFor(hp, snap.windSpeed || 0);
        return result;
    }
    if (hasTodaySun && nowMin >= ss) {
        result.verdict = '今晚已过';
        result.headline = '今天日落已过，明天再出门走走';
        result.detail = `明天日出 ${normalizeClock(tomorrow?.sunrise)}，白天合适时段气温更舒适`;
        return result;
    }
    result.verdict = '暂不建议';
    result.headline = '今天暂不建议户外散步';
    if (isWetOrSevere(snap.code) || (today && today.precipProb >= 50))
        result.detail = '有降水，建议改为室内活动';
    else if (snap.windSpeed > 39)
        result.detail = '风力较大，建议改为室内活动';
    else if (today && today.high >= 35)
        result.detail = '午后气温过高，建议避开高温时段';
    else if (today && today.low <= -5)
        result.detail = '气温过低，建议改为室内活动';
    else
        result.detail = '剩余时段条件一般，建议选择更稳定时段或室内活动';
    return result;
}

function ridingReasonFor(hp, fallbackWind) {
    const parts = [`气温 ${hp.temp}°`];
    if (hp.precipProb >= 20)
        parts.push(`降水 ${hp.precipProb}%`);
    const wt = windText(hp.windSpeed > 0 ? hp.windSpeed : fallbackWind);
    if (wt)
        parts.push(wt);
    return '优先时段 · ' + parts.join(' · ');
}

export function buildRidingAdvice(snap, now = new Date()) {
    const result = { verdict: '暂不建议', headline: '暂无骑行建议', detail: '刷新天气后显示骑行建议' };
    if (!snap)
        return result;

    const today = snap.daily && snap.daily.length > 0 ? snap.daily[0] : null;
    const tomorrow = snap.daily && snap.daily.length > 1 ? snap.daily[1] : null;
    const sr = parseClock(today?.sunrise);
    const ss = parseClock(today?.sunset);
    const hasTodaySun = sr >= 0 && ss >= 0 && ss > sr;
    const sunrise = hasTodaySun ? sr : 6 * 60;
    const sunset = hasTodaySun ? ss : 19 * 60;
    let tomorrowSunrise = parseClock(tomorrow?.sunrise);
    if (tomorrowSunrise < 0)
        tomorrowSunrise = sunrise;
    let tomorrowSunset = parseClock(tomorrow?.sunset);
    if (tomorrowSunset < 0 || tomorrowSunset <= tomorrowSunrise)
        tomorrowSunset = sunset;
    const nowMin = now.getHours() * 60 + now.getMinutes();

    if (!Array.isArray(snap.hourly) || snap.hourly.length === 0) {
        const bad = isWetOrSevere(snap.code) || snap.windSpeed > 35;
        result.verdict = bad ? '暂不建议' : '适合骑行';
        result.headline = bad ? '当前暂不建议骑摩托' : '当前可以骑车出发';
        result.detail = bad ? '有降水或风力偏大，请改乘其他交通'
            : `当前 ${round(snap.currentTemp)}°，骑行注意保暖与防风`;
        return result;
    }

    const count = Math.min(24, snap.hourly.length);
    const ok = new Array(count).fill(false);
    const minsArr = new Array(count).fill(0);
    const dayArr = new Array(count).fill(0);
    const scoreArr = new Array(count).fill(0);
    let prevMinutes = -1;
    let dayOffset = 0;
    for (let i = 0; i < count; i++) {
        const hp = snap.hourly[i];
        const h = hourOf(hp, snap.currentTime);
        if (h < 0)
            continue;
        const mins = h * 60;
        if (i === 0) {
            dayOffset = 0;
        } else if (mins < prevMinutes) {
            dayOffset++;
        }
        prevMinutes = mins;
        minsArr[i] = mins;
        dayArr[i] = dayOffset;
        if (dayOffset > 1)
            continue;
        if (dayOffset === 0 && mins < nowMin)
            continue;
        const rise = dayOffset === 0 ? sunrise : tomorrowSunrise;
        const set = dayOffset === 0 ? sunset : tomorrowSunset;
        if (mins < rise + 60 || mins + 60 > set - 60)
            continue;
        if (isWetOrSevere(hp.code) || hp.precipProb >= 40)
            continue;
        const temp = Number(hp.temp) || 0;
        if (temp >= 36 || temp <= 0)
            continue;
        const wind = hp.windSpeed > 0 ? hp.windSpeed : (snap.windSpeed || 0);
        if (wind > 35)
            continue;
        if (snap.aqi !== null && snap.aqi !== undefined && snap.aqi > 150)
            continue;
        let score = 72;
        if (temp >= 15 && temp <= 26) score += 18;
        else if (temp >= 10 && temp <= 29) score += 10;
        else if (temp >= 5 && temp <= 32) score += 0;
        else score -= 16;
        if (wind <= 15) score += 10;
        else if (wind <= 25) score += 4;
        else score -= 10;
        if (snap.aqi !== null && snap.aqi !== undefined) {
            if (snap.aqi <= 50) score += 8;
            else if (snap.aqi <= 100) score += 2;
            else score -= 12;
        }
        if (hp.precipProb <= 10) score += 6;
        else if (hp.precipProb >= 25) score -= 10;
        const hour = mins / 60;
        if (temp >= 30 && hour >= 11 && hour <= 16) score -= 12;
        if (score < 68)
            continue;
        ok[i] = true;
        scoreArr[i] = score;
    }

    let best = -1;
    for (let i = 0; i < count; i++) {
        if (!ok[i])
            continue;
        if (best < 0 || scoreArr[i] > scoreArr[best] ||
            (scoreArr[i] === scoreArr[best] &&
                dayArr[i] * 1440 + minsArr[i] < dayArr[best] * 1440 + minsArr[best]))
            best = i;
    }
    if (best >= 0) {
        const endIdx = best + 1 < count && ok[best + 1] &&
            dayArr[best + 1] === dayArr[best] && minsArr[best + 1] - minsArr[best] === 60
            ? best + 1 : best;
        const maxEnd = dayArr[best] === 0 ? sunset : tomorrowSunset;
        const dayLabel = dayArr[best] === 0 ? '今天' : '明天';
        const hp = snap.hourly[best];
        result.verdict = '适合骑行';
        result.headline = `${dayLabel} ${fmtClock(minsArr[best])}–${fmtClock(Math.min(minsArr[endIdx] + 60, maxEnd))} 骑摩托`;
        result.detail = ridingReasonFor(hp, snap.windSpeed || 0);
        return result;
    }
    if (hasTodaySun && nowMin >= ss) {
        result.verdict = '今晚已过';
        result.headline = '今天日落已过，明天再骑车出发';
        result.detail = `明天日出 ${normalizeClock(tomorrow?.sunrise)}，白天光线充足时再骑车`;
        return result;
    }
    result.verdict = '暂不建议';
    result.headline = '今天暂不建议骑摩托';
    const wetOrFog = isWetOrSevere(snap.code) || (today && today.precipProb >= 40) ||
        snap.hourly.some(hp => isWetOrSevere(hp.code) || hp.precipProb >= 40);
    if (wetOrFog)
        result.detail = '有降水或大雾，骑摩托请改乘其他交通';
    else if (snap.windSpeed > 35)
        result.detail = '风力较大，骑摩托请改乘其他交通';
    else if (today && today.high >= 35)
        result.detail = '午后气温过高，建议避开高温时段';
    else if (today && today.low <= 0)
        result.detail = '气温过低，骑摩托请改乘其他交通';
    else
        result.detail = '剩余时段条件一般，建议改乘其他交通';
    return result;
}

export function parseMachineStatus(raw) {
    const loadParts = String(raw?.loadavg || '').trim().split(/\s+/);
    const load1 = Number(loadParts[0]);
    const cores = Math.max(1, Number(raw?.cores) || 1);
    const loadPercent = Number.isFinite(load1) ? clampNum(Math.round(load1 / cores * 100), 0, 100) : 0;

    let memTotalKb = 0, memAvailKb = 0;
    for (const line of String(raw?.meminfo || '').split('\n')) {
        const m = /^(MemTotal|MemAvailable):\s*(\d+)\s*kB/i.exec(line);
        if (!m)
            continue;
        if (m[1].toLowerCase() === 'memtotal')
            memTotalKb = Number(m[2]);
        else
            memAvailKb = Number(m[2]);
    }
    const memUsedKb = Math.max(0, memTotalKb - memAvailKb);
    const memPercent = memTotalKb > 0 ? Math.round(memUsedKb * 100 / memTotalKb) : 0;
    const uptimeSec = Number(String(raw?.uptime || '').trim().split(/\s+/)[0]) || 0;
    return {
        load1: Number.isFinite(load1) ? load1 : 0,
        loadPercent,
        cores,
        memUsedGb: memUsedKb / 1024 / 1024,
        memTotalGb: memTotalKb / 1024 / 1024,
        memPercent,
        diskFreeGb: Number(raw?.diskFreeBytes) / 1024 ** 3 || 0,
        diskTotalGb: Number(raw?.diskTotalBytes) / 1024 ** 3 || 0,
        uptimeSec,
    };
}

function clampNum(v, min, max) {
    return Math.max(min, Math.min(max, v));
}

function round(v) {
    return Math.round(Number(v) || 0);
}

export function formatGb(gb, withUnit = true) {
    if (!Number.isFinite(gb) || gb <= 0)
        return withUnit ? '0 GB' : '0';
    const num = gb >= 100 ? gb.toFixed(0) : gb.toFixed(1);
    return withUnit ? `${num} GB` : num;
}

export function formatUptime(sec) {
    const totalMinutes = Math.floor(Math.max(0, sec) / 60);
    const days = Math.floor(totalMinutes / 1440);
    const hours = Math.floor((totalMinutes % 1440) / 60);
    const mins = totalMinutes % 60;
    if (days >= 1)
        return `${days}天${hours}小时`;
    if (hours >= 1)
        return `${hours}小时${mins}分`;
    return `${Math.max(1, mins)}分钟`;
}

export function formatMachineLines(st) {
    if (!st) {
        return [
            '机器状态采样中…',
            '仅在展开时每 5 秒读取，收起后停止采集',
        ];
    }
    return [
        `CPU 负载 ${st.loadPercent}% (${st.load1.toFixed(2)}) · 内存 ${st.memPercent}% (${st.memUsedGb.toFixed(1)}/${st.memTotalGb.toFixed(1)} GB)`,
        `磁盘可用 ${formatGb(st.diskFreeGb)} / ${formatGb(st.diskTotalGb)} · 已运行 ${formatUptime(st.uptimeSec)}`,
        '仅在展开时每 5 秒更新，收起后停止采集',
    ];
}