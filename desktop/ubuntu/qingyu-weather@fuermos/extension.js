// 晴屿天气 · Ubuntu / GNOME Shell 桌面组件
// 适用 GNOME Shell 45+（Ubuntu 24.04 及更新版本）
// 数据源：Open-Meteo（CC BY 4.0）；开源许可：MIT

import GLib from 'gi://GLib';
import Gio from 'gi://Gio';
import Clutter from 'gi://Clutter';
import St from 'gi://St';
import Soup from 'gi://Soup?version=3.0';
import * as Main from 'resource:///org/gnome/shell/ui/main.js';
import * as ModalDialog from 'resource:///org/gnome/shell/ui/modalDialog.js';
import {Extension} from 'resource:///org/gnome/shell/extensions/extension.js';
import {
    buildWalkingAdvice,
    buildRidingAdvice,
    formatSunLine,
    parseMachineStatus,
    formatMachineLines,
} from './desktop-extension.js';
import * as Loc from './localization.js';

const CONFIG_DIR = GLib.build_filenamev([GLib.get_user_config_dir(), 'qingyu-weather-desktop']);
const CONFIG_PATH = GLib.build_filenamev([CONFIG_DIR, 'config.json']);
const CACHE_DIR = GLib.build_filenamev([GLib.get_user_cache_dir(), 'qingyu-weather-desktop']);


const EXTENSION_DIR = (() => {
    try {
        return GLib.path_get_dirname(GLib.filename_from_uri(import.meta.url)[0]);
    } catch (e) {
        return '';
    }
})();
try {
    Loc.init(JSON.parse(readTextFile(GLib.build_filenamev([EXTENSION_DIR, 'i18n-en.json'])) || '{}'));
} catch (e) {
    Loc.init({});
}
const T = text => Loc.T(text);

const DEFAULT_CITIES = [
    {name: '长沙', lat: 28.23, lon: 112.94},
    {name: '北京', lat: 39.90, lon: 116.40},
    {name: '上海', lat: 31.23, lon: 121.47},
    {name: '广州', lat: 23.13, lon: 113.26},
    {name: '深圳', lat: 22.54, lon: 114.06},
    {name: '成都', lat: 30.57, lon: 104.07},
    {name: '杭州', lat: 30.27, lon: 120.15},
    {name: '武汉', lat: 30.59, lon: 114.31},
];

const SKINS = ['dark', 'light', 'orange', 'blue', 'gray', 'cyber', 'forest', 'sprite', 'epic', 'pastel', 'classic'];
const SKIN_LABELS = ['深色玻璃', '浅色卡片', '暖阳橘', '深海蓝', '极简灰', '赛博霓虹', '林境冒险', '精灵乐园', '史诗符文', '粉彩少女', '国风青瓷'];
const SIZES = ['small', 'standard', 'large', 'xlarge'];
const FONTS = ['system', 'noto', 'wenkai'];
const OPACITIES = [100, 90, 80, 70, 60, 50, 40, 30];

// 离线农历 + 二十四节气数据表（由 lunar-java MIT 生成，覆盖 1999–2060）。
const CALENDAR_START_YEAR = 1999;
const CALENDAR_END_YEAR = 2060;
const LUNAR_DATA = '0216000749;0205000693;012404152B;021200052B;0201000A5B;012202155A;020900056A;0129071B55;0218000BA4;0207000B49;0126051A93;0214000A95;020300052D;0123040AAD;0210000AB5;01310915AA;02190005D2;0208000DA5;0128061D4A;0216000D4A;0205000C95;012504152E;0212000556;0201000AB5;01220215B2;02100006D2;0129060EA5;0217000725;020600064B;0126050C97;0213000CAB;020300055A;0123030AD6;0211000B69;0131111752;0219000B52;0208000B25;0128061A4B;0215000A4B;02040004AB;012405055B;02120005AD;0201000B6A;0122021B52;0210000D92;0130071D25;0217000D25;0206000A55;01260514AD;02140004B6;02020005B5;0123030DAA;0211000EC9;0201081E92;0219000E92;0208000D26;0128060A56;0215000A57;02040004D6;01240406D5;0212000755;0202000749';
const TERM_DATA = '010601200204021903060321040504200506052106060622070707230808082309080923100910241108112312071222;010601210204021903050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100910241108112312071222;010601210204021903050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100910241108112312071222;010601210204021903050320040404200505052106050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100810241108112312071222;010601210204021903050320040404200505052006050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903060321040504200506052106060622070707230808082309080923100810241108112212071222;010601200204021903050320040404190505052006050621070707220807082309070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903050321040504200505052106060621070707230807082309080923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810241108112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021903050320040504200505052106060621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810241108112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200506052106060621070707230808082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021803050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052006050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707230807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050621070607220807082209070922100710231107112212061221;010501200203021803050320040404190505052006050621070707220807082309070922100810231107112212071221;010501200204021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903060321040504200505052106060621070707230807082309080923100810231107112212071222;010601200204021903050320040404190505052006050620070607220807082209070922100710231107112112061221;010501190203021803050320040404190505052006050621070607220807082209070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903050320040504200505052106060621070707230807082309070923100810231107112212071222;010501200204021903050320040404190505052006050620070607220807082209070922100710231107112112061221;010501190203021803050320040404190505052006050621070607220807082209070922100810231107112212071221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071222;010501200204021903050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903050320040404190505052006050620070607220807082209070922100710231107112112061221;010501190203021803050320040404190505052006050621070607220807082209070922100810231107112212061221;010501200203021803050320040404200505052106050621070707220807082309070923100810231107112212071221;010501200204021903050320040504200505052106050621070707230807082309070923100810231107112212071222;010501200204021903050320040404190505052006050620070607220807082209070922100710221106112112061221';
const LUNAR_RECORDS = LUNAR_DATA.split(';');
const TERM_RECORDS = TERM_DATA.split(';');
const TERM_NAMES = [
    '小寒', '大寒', '立春', '雨水', '惊蛰', '春分', '清明', '谷雨',
    '立夏', '小满', '芒种', '夏至', '小暑', '大暑', '立秋', '处暑',
    '白露', '秋分', '寒露', '霜降', '立冬', '小雪', '大雪', '冬至',
];
const LUNAR_MONTH_NAMES = ['正', '二', '三', '四', '五', '六', '七', '八', '九', '十', '冬', '腊'];
const LUNAR_DAY_NAMES = [
    '', '初一', '初二', '初三', '初四', '初五', '初六', '初七', '初八', '初九', '初十',
    '十一', '十二', '十三', '十四', '十五', '十六', '十七', '十八', '十九', '二十',
    '廿一', '廿二', '廿三', '廿四', '廿五', '廿六', '廿七', '廿八', '廿九', '三十',
];

const ALARM_REPEATS = ['daily', 'weekdays', 'weekend'];
const ALARM_REPEAT_LABELS = {daily: '每天', weekdays: '工作日', weekend: '周末'};
const ALARM_PRE_LEAD_MS = 60_000;

function defaultConfig() {
    return {
        cityIndex: 0,
        skin: 0,
        size: 1,
        font: 0,
        x: null,
        y: null,
        opacity: 100,
        refreshMinutes: 30,
        weatherAlarmEnabled: false,
        weatherAlarmTime: '07:00',
        weatherAlarmRepeat: 'daily',
        weatherAlarmLastFired: '',
        extensionExpanded: false,
    language: 'zh',
        cities: DEFAULT_CITIES.map(c => ({name: c.name, lat: c.lat, lon: c.lon})),
    };
}

function normalizeAlarmTime(value) {
    const m = /^([01]?\d|2[0-3]):([0-5]\d)$/.exec(String(value || '').trim());
    if (!m)
        return null;
    return `${String(Number(m[1])).padStart(2, '0')}:${m[2]}`;
}

function normalizeAlarmRepeat(value) {
    return ALARM_REPEATS.includes(value) ? value : 'daily';
}

function alarmKey(date) {
    const p = n => String(n).padStart(2, '0');
    return `${date.getFullYear()}-${p(date.getMonth() + 1)}-${p(date.getDate())} ${p(date.getHours())}:${p(date.getMinutes())}`;
}

function alarmRepeatMatches(repeat, weekday) {
    if (repeat === 'weekdays')
        return weekday >= 1 && weekday <= 5;
    if (repeat === 'weekend')
        return weekday === 0 || weekday === 6;
    return true;
}

function computeNextAlarm(now, time, repeat, lastFired) {
    const normalized = normalizeAlarmTime(time) || '07:00';
    const [hour, minute] = normalized.split(':').map(Number);
    const rule = normalizeAlarmRepeat(repeat);
    for (let i = 0; i <= 8; i++) {
        const candidate = new Date(now.getFullYear(), now.getMonth(), now.getDate() + i, hour, minute, 0, 0);
        if (candidate.getTime() <= now.getTime())
            continue;
        if (!alarmRepeatMatches(rule, candidate.getDay()))
            continue;
        if (alarmKey(candidate) === (lastFired || ''))
            continue;
        return candidate;
    }
    return new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1, hour, minute, 0, 0);
}

function alarmGreeting(hour) {
    if (hour >= 5 && hour <= 8)
        return '早上好';
    if (hour >= 9 && hour <= 11)
        return '上午好';
    if (hour >= 12 && hour <= 13)
        return '中午好';
    if (hour >= 14 && hour <= 17)
        return '下午好';
    if (hour >= 18 && hour <= 22)
        return '晚上好';
    return '夜深了';
}

function buildWeatherAlarmTextEnglish(snap, cityName, now) {
    const hour = now.getHours();
    let greeting = 'Good night';
    if (hour >= 5 && hour <= 11) greeting = 'Good morning';
    else if (hour >= 12 && hour <= 13) greeting = 'Good noon';
    else if (hour >= 14 && hour <= 17) greeting = 'Good afternoon';
    else if (hour >= 18 && hour <= 22) greeting = 'Good evening';
    if (!snap)
        return `${greeting}. No fresh weather data yet — please open Qingyu Weather.`;
    const parts = [`${greeting}.`, `${cityName} today: ${Loc.T(wmoText(snap.code))}`];
    const today = snap.daily && snap.daily[0];
    const current = round(snap.currentTemp);
    if (today) {
        parts.push(`, low ${today.low} to high ${today.high} degrees, currently ${current} degrees`);
        let maxProb = today.precipProb || 0;
        for (const hp of (snap.hourly || []))
            maxProb = Math.max(maxProb, hp.precipProb || 0);
        if (maxProb >= 50)
            parts.push(`. There is about a ${maxProb}% chance of precipitation — take an umbrella`);
    } else {
        parts.push(`. Currently ${current} degrees`);
        if (snap.humidity > 0)
            parts.push(`, humidity ${snap.humidity}%`);
    }
    parts.push('. Have a good day.');
    return parts.join('');
}

function buildWeatherAlarmText(snap, cityName, now) {
    if (Loc.isEnglish())
        return buildWeatherAlarmTextEnglish(snap, cityName, now);
    return buildWeatherAlarmTextChinese(snap, cityName, now);
}

function buildWeatherAlarmTextChinese(snap, cityName, now) {
    const parts = [alarmGreeting(now.getHours()), '，'];
    if (!snap) {
        parts.push('暂时没有最新的天气数据，请打开晴屿天气查看。');
        return parts.join('');
    }
    parts.push(cityName, '今天', wmoText(snap.code));
    const today = snap.daily && snap.daily[0];
    const current = round(snap.currentTemp);
    if (today) {
        parts.push('，气温', String(today.low), '到', String(today.high), '度', '，当前', String(current), '度');
        let maxProb = today.precipProb || 0;
        for (const hp of (snap.hourly || []))
            maxProb = Math.max(maxProb, hp.precipProb || 0);
        if (maxProb >= 50)
            parts.push('，降水概率约', String(maxProb), '%，出门记得带伞');
    } else {
        parts.push('，当前气温', String(current), '度');
        if (snap.humidity > 0)
            parts.push('，湿度', String(snap.humidity), '%');
    }
    parts.push('。祝你今天顺利。');
    return parts.join('');
}

function readTextFile(path) {
    try {
        const file = Gio.File.new_for_path(path);
        if (!file.query_exists(null))
            return null;
        const [ok, contents] = file.load_contents(null);
        if (!ok)
            return null;
        return new TextDecoder('utf-8').decode(contents);
    } catch (e) {
        return null;
    }
}

function writeTextFile(path, text) {
    try {
        GLib.mkdir_with_parents(GLib.path_get_dirname(path), 0o755);
        const file = Gio.File.new_for_path(path);
        const bytes = new TextEncoder().encode(text);
        file.replace_contents(bytes, null, false, Gio.FileCreateFlags.REPLACE_DESTINATION, null);
        return true;
    } catch (e) {
        logError(e, 'qingyu-weather: write file failed');
        return false;
    }
}

function clamp(v, min, max) {
    return Math.max(min, Math.min(max, v));
}

function round(v) {
    return Math.round(Number.isFinite(v) ? v : 0);
}

function cityKey(city) {
    return `${Number(city.lat).toFixed(4)},${Number(city.lon).toFixed(4)}`;
}

function cachePath(city) {
    const hash = GLib.compute_checksum_for_string(GLib.ChecksumType.SHA256, cityKey(city), -1).substring(0, 20);
    return GLib.build_filenamev([CACHE_DIR, `cache_${hash}.json`]);
}

function weekdayCn(day) {
    return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][day];
}

function lunarInfo(year, month, day) {
    try {
        if (year < CALENDAR_START_YEAR || year > CALENDAR_END_YEAR)
            return null;
        const targetMs = Date.UTC(year, month - 1, day);
        let lunarYear = year;
        let rec = LUNAR_RECORDS[lunarYear - CALENDAR_START_YEAR];
        let cnyMonth = parseInt(rec.slice(0, 2), 10);
        let cnyDay = parseInt(rec.slice(2, 4), 10);
        if (targetMs < Date.UTC(lunarYear, cnyMonth - 1, cnyDay)) {
            lunarYear = year - 1;
            if (lunarYear < CALENDAR_START_YEAR)
                return null;
            rec = LUNAR_RECORDS[lunarYear - CALENDAR_START_YEAR];
            cnyMonth = parseInt(rec.slice(0, 2), 10);
            cnyDay = parseInt(rec.slice(2, 4), 10);
        }
        let offset = Math.round((targetMs - Date.UTC(lunarYear, cnyMonth - 1, cnyDay)) / 86400000);
        const leap = parseInt(rec.slice(4, 6), 10);
        const mask = parseInt(rec.slice(6, 10), 16);
        let idx = 0;
        for (let m = 1; m <= 12; m++) {
            let len = ((mask >> idx) & 1) !== 0 ? 30 : 29;
            if (offset < len) {
                return {
                    month: m,
                    day: offset + 1,
                    leap: false,
                    lastDay: m === 12 && offset + 1 === len,
                    text: `农历${LUNAR_MONTH_NAMES[m - 1]}月${LUNAR_DAY_NAMES[offset + 1]}`,
                };
            }
            offset -= len;
            idx++;
            if (leap === m) {
                len = ((mask >> idx) & 1) !== 0 ? 30 : 29;
                if (offset < len) {
                    return {
                        month: m,
                        day: offset + 1,
                        leap: true,
                        lastDay: m === 12 && offset + 1 === len,
                        text: `农历闰${LUNAR_MONTH_NAMES[m - 1]}月${LUNAR_DAY_NAMES[offset + 1]}`,
                    };
                }
                offset -= len;
                idx++;
            }
        }
    } catch (e) {
        // 忽略数据异常，仅不显示农历
    }
    return null;
}

function lunarText(year, month, day) {
    const info = lunarInfo(year, month, day);
    return info ? info.text : '';
}

// 当天节日：公历节日 + 农历传统节日；同日多个节日用「、」连接。
function festivalText(year, month, day) {
    const names = [];
    switch (month * 100 + day) {
        case 101: names.push('元旦'); break;
        case 214: names.push('情人节'); break;
        case 308: names.push('妇女节'); break;
        case 312: names.push('植树节'); break;
        case 501: names.push('劳动节'); break;
        case 504: names.push('青年节'); break;
        case 601: names.push('儿童节'); break;
        case 910: names.push('教师节'); break;
        case 1001: names.push('国庆节'); break;
        case 1224: names.push('平安夜'); break;
        case 1225: names.push('圣诞节'); break;
    }
    const info = lunarInfo(year, month, day);
    if (info) {
        if (!info.leap) {
            switch (info.month * 100 + info.day) {
                case 101: names.push('春节'); break;
                case 115: names.push('元宵节'); break;
                case 505: names.push('端午节'); break;
                case 707: names.push('七夕节'); break;
                case 815: names.push('中秋节'); break;
                case 909: names.push('重阳节'); break;
                case 1208: names.push('腊八节'); break;
            }
        }
        if (info.lastDay) names.push('除夕');
    }
    return names.join('、');
}

// 仅在当天交节气时返回节气名，非节气日返回空。
function solarTerm(year, month, day) {
    try {
        if (year < CALENDAR_START_YEAR || year > CALENDAR_END_YEAR)
            return '';
        const key = month * 100 + day;
        const rec = TERM_RECORDS[year - CALENDAR_START_YEAR];
        for (let i = 0; i < 24; i++) {
            const v = parseInt(rec.slice(i * 4, i * 4 + 4), 10);
            if (v === key) return TERM_NAMES[i];
            if (v > key) break;
        }
        return '';
    } catch (e) {
        return '';
    }
}

function weekdayEn(day) {
    return ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'][day];
}

function dateLineText(year, month, day) {
    const dt = new Date(year, month - 1, day);
    const fest = festivalText(year, month, day);
    if (Loc.isEnglish()) {
        const head = fest
            ? `${Loc.T(fest)} (${Loc.monthShort(month)} ${day})`
            : `${Loc.monthShort(month)} ${day} ${weekdayEn(dt.getDay())}`;
        const parts = [head];
        const info = lunarInfo(year, month, day);
        if (info)
            parts.push(`Lunar ${info.leap ? 'leap ' : ''}${info.month}/${info.day}`);
        const term = solarTerm(year, month, day);
        if (term)
            parts.push(Loc.Term(term));
        return parts.join(' · ');
    }
    const parts = [fest ? `${month}月${day}日 ${fest}` : `${month}月${day}日 ${weekdayCn(dt.getDay())}`];
    const lunar = lunarText(year, month, day);
    if (lunar) parts.push(lunar);
    const term = solarTerm(year, month, day);
    if (term) parts.push(term);
    return parts.join(' · ');
}

function wmoText(code) {
    const map = {
        0: '晴', 1: '晴间多云', 2: '多云', 3: '阴',
        45: '雾', 48: '雾凇',
        51: '小毛毛雨', 53: '毛毛雨', 55: '浓毛毛雨', 56: '冻毛毛雨', 57: '强冻毛毛雨',
        61: '小雨', 63: '中雨', 65: '大雨', 66: '冻雨', 67: '强冻雨',
        71: '小雪', 73: '中雪', 75: '大雪', 77: '雪粒',
        80: '阵雨', 81: '强阵雨', 82: '暴雨', 85: '阵雪', 86: '强阵雪',
        95: '雷阵雨', 96: '雷暴伴冰雹', 99: '强雷暴伴冰雹',
    };
    return map[code] || '多云';
}

function wmoCategory(code) {
    if (code === 0) return 'clear';
    if (code === 1 || code === 2) return 'partly';
    if (code === 3) return 'cloudy';
    if (code === 45 || code === 48) return 'fog';
    if ([51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82].includes(code)) return 'rain';
    if ([71, 73, 75, 77, 85, 86].includes(code)) return 'snow';
    if ([95, 96, 99].includes(code)) return 'thunder';
    return 'cloudy';
}

function weatherEmoji(code, isNight) {
    const cat = wmoCategory(code);
    if (cat === 'clear') return isNight ? '🌙' : '☀️';
    if (cat === 'partly') return isNight ? '☁️' : '🌤️';
    if (cat === 'cloudy') return '☁️';
    if (cat === 'fog') return '🌫️';
    if (cat === 'rain') return '🌧️';
    if (cat === 'snow') return '🌨️';
    if (cat === 'thunder') return '⛈️';
    return '☁️';
}

function aqiCategory(aqi) {
    if (aqi <= 50) return '优';
    if (aqi <= 100) return '良';
    if (aqi <= 150) return '轻度污染';
    if (aqi <= 200) return '中度污染';
    if (aqi <= 300) return '重度污染';
    return '严重污染';
}

function windDir(deg) {
    const d = ((deg % 360) + 360) % 360;
    if (d >= 337.5 || d < 22.5) return '北风';
    if (d < 67.5) return '东北风';
    if (d < 112.5) return '东风';
    if (d < 157.5) return '东南风';
    if (d < 202.5) return '南风';
    if (d < 247.5) return '西南风';
    if (d < 292.5) return '西风';
    return '西北风';
}

function windLevel(kmh) {
    const steps = [1, 6, 12, 20, 29, 39, 50, 62, 75, 89, 103, 118];
    for (let i = 0; i < steps.length; i++) {
        if (kmh < steps[i]) return i;
    }
    return 12;
}

function parseWeather(city, root, airRoot) {
    if (!root || !root.current)
        throw new Error('天气数据缺少 current');
    const cur = root.current;
    const snapshot = {
        cityName: city.name,
        lat: city.lat,
        lon: city.lon,
        currentTemp: Number(cur.temperature_2m) || 0,
        feelsLike: Number(cur.apparent_temperature ?? cur.temperature_2m) || 0,
        humidity: round(cur.relative_humidity_2m),
        code: round(cur.weather_code),
        isDay: cur.is_day !== 0,
        windSpeed: Number(cur.wind_speed_10m) || 0,
        windDeg: Number(cur.wind_direction_10m) || 0,
        currentTime: typeof cur.time === 'string' ? cur.time : '',
        aqi: null,
        hourly: [],
        daily: [],
        fetchedAt: Date.now(),
    };

    if (airRoot && airRoot.current && typeof airRoot.current.us_aqi === 'number')
        snapshot.aqi = airRoot.current.us_aqi;

    const hourly = root.hourly;
    if (hourly && Array.isArray(hourly.time)) {
        const prefix = snapshot.currentTime.length >= 13 ? snapshot.currentTime.slice(0, 13) : '';
        let start = -1;
        for (let i = 0; i < hourly.time.length; i++) {
            if (prefix && String(hourly.time[i]).slice(0, 13) === prefix) {
                start = i;
                break;
            }
        }
        if (start < 0) start = 0;
        for (let k = 0; k < 24 && start + k < hourly.time.length; k++) {
            const idx = start + k;
            const t = String(hourly.time[idx] || '');
            const hour = t.length >= 13 ? parseInt(t.slice(11, 13), 10) : 0;
            snapshot.hourly.push({
                label: k === 0 ? '现在' : `${hour}时`,
                hour,
                temp: round(hourly.temperature_2m?.[idx]),
                code: round(hourly.weather_code?.[idx]),
                precipProb: round(hourly.precipitation_probability?.[idx]),
                windSpeed: Number(hourly.wind_speed_10m?.[idx]) || 0,
                night: hour < 6 || hour >= 18,
            });
        }
    }

    const daily = root.daily;
    if (daily && Array.isArray(daily.time)) {
        for (let i = 0; i < 3 && i < daily.time.length; i++) {
            const t = String(daily.time[i] || '');
            const parts = t.split('-').map(Number);
            let label = i === 0 ? '今天' : (i === 1 ? '明天' : '后天');
            let dateLabel = t;
            if (parts.length === 3 && parts.every(Number.isFinite)) {
                const dt = new Date(parts[0], parts[1] - 1, parts[2]);
                dateLabel = `${parts[1]}/${parts[2]}`;
                if (i === 0) label = '今天';
            }
            snapshot.daily.push({
                weekday: label,
                dateLabel,
                code: round(daily.weather_code?.[i]),
                high: round(daily.temperature_2m_max?.[i]),
                low: round(daily.temperature_2m_min?.[i]),
                precipProb: round(daily.precipitation_probability_max?.[i]),
                sunrise: typeof daily.sunrise?.[i] === 'string' ? daily.sunrise[i] : '',
                sunset: typeof daily.sunset?.[i] === 'string' ? daily.sunset[i] : '',
            });
        }
    }

    if (snapshot.currentTime.length >= 16) {
        snapshot.updatedText = snapshot.currentTime.slice(11, 16);
        const parts = snapshot.currentTime.slice(0, 10).split('-').map(Number);
        if (parts.length === 3 && parts.every(Number.isFinite)) {
            snapshot.dateText = dateLineText(parts[0], parts[1], parts[2]);
        }
    }
    if (!snapshot.dateText) {
        const now = new Date();
        snapshot.dateText = dateLineText(now.getFullYear(), now.getMonth() + 1, now.getDate());
    }
    if (!snapshot.updatedText) {
        const now = new Date();
        snapshot.updatedText = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
    }
    return snapshot;
}

export default class QingyuWeatherExtension extends Extension {
    enable() {
        this._active = true;
        this._timerId = 0;
        this._renderId = 0;
        this._monitorChangedId = 0;
        this._alarmTimerId = 0;
        this._alarmDialog = null;
        this._nextAlarmAt = null;
        this._alarmPreparedFor = 0;
        this._serial = 0;
        this._extensionMachine = null;
        this._extensionMachineAt = 0;
        this._extensionTimerId = 0;
        this._loading = false;
        this._error = '';
        this._data = null;
        this._root = null;
        this._dragAction = null;

        this._config = this._readConfig();
        this._session = new Soup.Session();
        if (this._config.extensionExpanded)
            this._startExtensionMachineTimer();
        try {
            this._session.timeout = 15;
        } catch (e) {
            // 旧版 libsoup 没有 timeout 属性时忽略
        }

        this._loadCacheForCurrentCity();
        this._createWidget();
        this._refresh(true);

        const minutes = [30, 60, 120].includes(this._config.refreshMinutes) ? this._config.refreshMinutes : 30;
        this._timerId = GLib.timeout_add_seconds(GLib.PRIORITY_DEFAULT, minutes * 60, () => {
            this._refresh(false);
            return GLib.SOURCE_CONTINUE;
        });
        this._syncAlarmSchedule();
        this._alarmTimerId = GLib.timeout_add_seconds(GLib.PRIORITY_DEFAULT, 1, () => {
            this._checkWeatherAlarm();
            return GLib.SOURCE_CONTINUE;
        });
        this._monitorChangedId = Main.layoutManager.connect('monitors-changed', () => {
            this._clampPosition();
        });
    }

    disable() {
        this._active = false;
        if (this._timerId) {
            GLib.source_remove(this._timerId);
            this._timerId = 0;
        }
        if (this._alarmTimerId) {
            GLib.source_remove(this._alarmTimerId);
            this._alarmTimerId = 0;
        }
        this._stopExtensionMachineTimer();
        this._extensionMachine = null;
        if (this._renderId) {
            GLib.source_remove(this._renderId);
            this._renderId = 0;
        }
        if (this._alarmDialog) {
            try {
                this._alarmDialog.close();
            } catch (e) {
                // 忽略
            }
            this._alarmDialog = null;
        }
        this._nextAlarmAt = null;
        this._alarmPreparedFor = 0;
        if (this._monitorChangedId) {
            Main.layoutManager.disconnect(this._monitorChangedId);
            this._monitorChangedId = 0;
        }
        if (this._session) {
            try {
                this._session.abort();
            } catch (e) {
                // 忽略
            }
            this._session = null;
        }
        if (this._root) {
            this._root.destroy();
            this._root = null;
        }
        this._dragAction = null;
        this._data = null;
        this._config = null;
    }

    // ---------------- config / cache ----------------

    _readConfig() {
        const def = defaultConfig();
        const text = readTextFile(CONFIG_PATH);
        if (text === null) {
            writeTextFile(CONFIG_PATH, JSON.stringify(def, null, 2));
            Loc.setLanguage(def.language);
            return def;
        }
        try {
            const parsed = JSON.parse(text);
            const cfg = Object.assign(def, parsed);
            if (!Array.isArray(cfg.cities) || cfg.cities.length === 0) {
                cfg.cities = def.cities;
            } else {
                cfg.cities = cfg.cities
                    .filter(c => c && typeof c.name === 'string' && Number.isFinite(Number(c.lat)) && Number.isFinite(Number(c.lon)))
                    .map(c => ({name: c.name, lat: Number(c.lat), lon: Number(c.lon)}));
                if (cfg.cities.length === 0)
                    cfg.cities = def.cities;
            }
            cfg.cityIndex = clamp(Number(cfg.cityIndex) || 0, 0, cfg.cities.length - 1);
            cfg.skin = clamp(Number(cfg.skin) || 0, 0, SKINS.length - 1);
            cfg.size = clamp(Number(cfg.size) || 0, 0, SIZES.length - 1);
            cfg.font = clamp(Number(cfg.font) || 0, 0, FONTS.length - 1);
            cfg.opacity = OPACITIES.includes(Number(cfg.opacity)) ? Number(cfg.opacity) : 100;
            cfg.refreshMinutes = [30, 60, 120].includes(Number(cfg.refreshMinutes)) ? Number(cfg.refreshMinutes) : 30;
            cfg.weatherAlarmEnabled = cfg.weatherAlarmEnabled === true;
            cfg.weatherAlarmTime = normalizeAlarmTime(cfg.weatherAlarmTime) || '07:00';
            cfg.weatherAlarmRepeat = normalizeAlarmRepeat(cfg.weatherAlarmRepeat);
            cfg.weatherAlarmLastFired = typeof cfg.weatherAlarmLastFired === 'string' ? cfg.weatherAlarmLastFired : '';
            cfg.extensionExpanded = cfg.extensionExpanded === true;
            cfg.language = Loc.normalizeLanguage(cfg.language);
            Loc.setLanguage(cfg.language);
            cfg.x = cfg.x === null || cfg.x === undefined || !Number.isFinite(Number(cfg.x)) ? null : Number(cfg.x);
            cfg.y = cfg.y === null || cfg.y === undefined || !Number.isFinite(Number(cfg.y)) ? null : Number(cfg.y);
            return cfg;
        } catch (e) {
            logError(e, 'qingyu-weather: config parse failed, using defaults');
            Loc.setLanguage(def.language);
            return def;
        }
    }

    _saveConfig() {
        if (!this._config)
            return;
        writeTextFile(CONFIG_PATH, JSON.stringify(this._config, null, 2));
    }

    _currentCity() {
        const cities = this._config.cities;
        const idx = clamp(this._config.cityIndex, 0, cities.length - 1);
        return cities[idx];
    }

    _loadCacheForCurrentCity() {
        this._data = null;
        const city = this._currentCity();
        const text = readTextFile(cachePath(city));
        if (!text)
            return;
        try {
            const cached = JSON.parse(text);
            if (!cached || !cached.weather)
                return;
            const weather = typeof cached.weather === 'string' ? JSON.parse(cached.weather) : cached.weather;
            let air = null;
            if (cached.air) {
                try {
                    air = typeof cached.air === 'string' ? JSON.parse(cached.air) : cached.air;
                } catch (e) {
                    air = null;
                }
            }
            this._data = parseWeather(city, weather, air);
        } catch (e) {
            this._data = null;
        }
    }

    _saveCache(city, weather, air) {
        try {
            const payload = {
                savedAt: Date.now(),
                weather: JSON.stringify(weather),
                air: air ? JSON.stringify(air) : '',
            };
            writeTextFile(cachePath(city), JSON.stringify(payload));
        } catch (e) {
            // 缓存失败不影响显示
        }
    }

    // ---------------- network ----------------

    _refresh() {
        if (!this._active || this._loading)
            return false;
        const city = this._currentCity();
        this._loading = true;
        this._error = '';
        const serial = ++this._serial;
        this._scheduleRender();

        const lat = Number(city.lat).toFixed(4);
        const lon = Number(city.lon).toFixed(4);
        const weatherUrl = 'https://api.open-meteo.com/v1/forecast' +
            `?latitude=${lat}&longitude=${lon}` +
            '&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,wind_direction_10m,is_day' +
            '&hourly=temperature_2m,weather_code,precipitation_probability,wind_speed_10m' +
            '&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset' +
            '&timezone=auto&forecast_days=4&wind_speed_unit=kmh';
        const airUrl = 'https://air-quality-api.open-meteo.com/v1/air-quality' +
            `?latitude=${lat}&longitude=${lon}&current=us_aqi&timezone=auto`;

        this._getJson(weatherUrl, (weather, err) => {
            if (!this._active || serial !== this._serial)
                return;
            if (err || !weather) {
                this._loading = false;
                this._error = this._data ? '更新失败，已保留上次数据' : '获取天气失败，请检查网络后重试';
                this._scheduleRender();
                return;
            }
            this._getJson(airUrl, (air) => {
                if (!this._active || serial !== this._serial)
                    return;
                try {
                    const snapshot = parseWeather(city, weather, air);
                    this._data = snapshot;
                    this._saveCache(city, weather, air);
                    this._error = '';
                } catch (e) {
                    this._error = this._data ? '更新失败，已保留上次数据' : '天气数据解析失败';
                }
                this._loading = false;
                this._scheduleRender();
            });
        });
        return true;
    }

    _getJson(url, callback) {
        let message;
        try {
            message = Soup.Message.new('GET', url);
        } catch (e) {
            callback(null, e);
            return;
        }
        if (!message) {
            callback(null, new Error('无法创建请求'));
            return;
        }
        try {
            message.request_headers.append('User-Agent', 'QingyuWeatherGNOME/1.0 (https://github.com/fuermos/qingyu-weather)');
        } catch (e) {
            // 忽略
        }
        this._session.send_and_read_async(message, GLib.PRIORITY_DEFAULT, null, (session, res) => {
            try {
                const bytes = session.send_and_read_finish(res);
                const status = message.get_status();
                if (status !== Soup.Status.OK)
                    throw new Error(`HTTP ${status}`);
                const text = new TextDecoder('utf-8').decode(bytes.get_data());
                callback(JSON.parse(text), null);
            } catch (e) {
                callback(null, e);
            }
        });
    }

    // ---------------- weather alarm ----------------

    _syncAlarmSchedule() {
        this._alarmPreparedFor = 0;
        if (!this._config || !this._config.weatherAlarmEnabled) {
            this._nextAlarmAt = null;
            return;
        }
        this._nextAlarmAt = computeNextAlarm(
            new Date(),
            this._config.weatherAlarmTime,
            this._config.weatherAlarmRepeat,
            this._config.weatherAlarmLastFired
        );
    }

    _checkWeatherAlarm() {
        if (!this._active || !this._config || !this._config.weatherAlarmEnabled)
            return;
        const now = new Date();
        if (!this._nextAlarmAt) {
            this._syncAlarmSchedule();
            return;
        }
        const nowMs = now.getTime();
        const targetMs = this._nextAlarmAt.getTime();
        if (targetMs > nowMs + 9 * 86400_000 || targetMs < nowMs - 2 * 86400_000) {
            this._syncAlarmSchedule();
            return;
        }
        // 提前 1 分钟刷新当前城市数据，到点直接用已更新的数据播报，不等待网络。
        if (nowMs >= targetMs - ALARM_PRE_LEAD_MS && nowMs < targetMs) {
            if (this._alarmPreparedFor !== targetMs) {
                this._alarmPreparedFor = targetMs;
                if (!this._loading)
                    this._refresh();
            }
            return;
        }
        if (nowMs < targetMs)
            return;
        if (nowMs - targetMs > 15 * 60_000) {
            this._syncAlarmSchedule();
            return;
        }
        const firedKey = alarmKey(this._nextAlarmAt);
        this._config.weatherAlarmLastFired = firedKey;
        this._saveConfig();
        this._syncAlarmSchedule();
        const cityName = (this._data && this._data.cityName) || this._currentCity().name;
        const text = buildWeatherAlarmText(this._data, cityName, now);
        this._notifyAndSpeakWeatherAlarm(text);
    }

    _runCommand(argv) {
        try {
            Gio.Subprocess.new(argv, Gio.SubprocessFlags.NONE);
            return true;
        } catch (e) {
            return false;
        }
    }

    _notifyAndSpeakWeatherAlarm(text) {
        const appName = Loc.isEnglish() ? 'Qingyu Weather' : '晴屿天气';
        const title = Loc.isEnglish() ? 'Qingyu Weather · Weather alarm' : '晴屿天气 · 天气闹钟';
        if (GLib.find_program_in_path('notify-send'))
            this._runCommand(['notify-send', '-a', appName, '-t', '10000', title, text]);
        if (GLib.find_program_in_path('spd-say')) {
            this._runCommand(['spd-say', '-w', '-l', Loc.isEnglish() ? 'en-US' : 'zh-CN', text]);
        } else if (GLib.find_program_in_path('espeak-ng')) {
            this._runCommand(['espeak-ng', '-v', Loc.isEnglish() ? 'en' : 'zh', text]);
        } else if (GLib.find_program_in_path('espeak')) {
            this._runCommand(['espeak', '-v', Loc.isEnglish() ? 'en' : 'zh', text]);
        } else if (GLib.find_program_in_path('canberra-gtk-play')) {
            this._runCommand(['canberra-gtk-play', '-i', 'alarm-clock-elapsed']);
        } else if (GLib.find_program_in_path('paplay')) {
            this._runCommand(['paplay', '/usr/share/sounds/freedesktop/stereo/alarm-clock-elapsed.oga']);
        }
    }

    _showWeatherAlarmDialog() {
        if (this._alarmDialog) {
            try {
                this._alarmDialog.close();
            } catch (e) {
                // 忽略
            }
            this._alarmDialog = null;
        }
        const dialog = new ModalDialog.ModalDialog({styleClass: 'qy-alarm-dialog'});
        this._alarmDialog = dialog;
        try {
            dialog.connect('destroy', () => {
                if (this._alarmDialog === dialog)
                    this._alarmDialog = null;
            });
        } catch (e) {
            // 忽略
        }
        const box = new St.BoxLayout({
            vertical: true,
            spacing: 10,
            style_class: 'qy-alarm-box',
        });
        const statusLabel = new St.Label({text: '', style_class: 'qy-primary'});
        const hintLabel = new St.Label({text: T('提前 1 分钟刷新当前城市数据，到点立即播报；需保持登录并运行 GNOME Shell。'), style_class: 'qy-secondary qy-alarm-hint'});
        const toggleBtn = new St.Button({label: '', can_focus: true, style_class: 'qy-dialog-btn'});
        const refreshStatus = () => {
            const cfg = this._config;
            statusLabel.text = cfg.weatherAlarmEnabled
                ? T(`天气闹钟：已开启（${ALARM_REPEAT_LABELS[cfg.weatherAlarmRepeat]} ${cfg.weatherAlarmTime}）`)
                : T('天气闹钟：已关闭');
            toggleBtn.label = T(cfg.weatherAlarmEnabled ? '关闭天气闹钟' : '开启天气闹钟');
        };
        toggleBtn.connect('clicked', () => {
            this._config.weatherAlarmEnabled = !this._config.weatherAlarmEnabled;
            this._config.weatherAlarmLastFired = '';
            this._saveConfig();
            this._syncAlarmSchedule();
            refreshStatus();
        });

        box.add_child(statusLabel);
        box.add_child(toggleBtn);

        const timeRow = new St.BoxLayout({vertical: false, spacing: 8});
        timeRow.add_child(new St.Label({text: T('时间（24 小时制）：'), y_align: Clutter.ActorAlign.CENTER}));
        const timeEntry = new St.Entry({
            text: this._config.weatherAlarmTime,
            hint_text: 'HH:MM',
            can_focus: true,
            style_class: 'qy-alarm-entry',
        });
        const saveTimeBtn = new St.Button({label: T('保存时间'), can_focus: true, style_class: 'qy-dialog-btn'});
        timeRow.add_child(timeEntry);
        timeRow.add_child(saveTimeBtn);
        box.add_child(timeRow);

        const repeatRow = new St.BoxLayout({vertical: false, spacing: 8});
        const repeatLabel = new St.Label({
            text: T(`重复：${ALARM_REPEAT_LABELS[this._config.weatherAlarmRepeat]}`),
            y_align: Clutter.ActorAlign.CENTER,
        });
        repeatRow.add_child(repeatLabel);
        for (const rule of ALARM_REPEATS) {
            const btn = new St.Button({label: T(ALARM_REPEAT_LABELS[rule]), can_focus: true, style_class: 'qy-dialog-btn'});
            btn.connect('clicked', () => {
                this._config.weatherAlarmRepeat = rule;
                this._config.weatherAlarmLastFired = '';
                this._saveConfig();
                this._syncAlarmSchedule();
                repeatLabel.text = T(`重复：${ALARM_REPEAT_LABELS[rule]}`);
                refreshStatus();
            });
            repeatRow.add_child(btn);
        }
        box.add_child(repeatRow);

        saveTimeBtn.connect('clicked', () => {
            const next = normalizeAlarmTime(timeEntry.get_text());
            if (!next) {
                hintLabel.text = T('时间格式应为 24 小时制 HH:MM，例如 06:20');
                return;
            }
            this._config.weatherAlarmTime = next;
            this._config.weatherAlarmLastFired = '';
            this._saveConfig();
            this._syncAlarmSchedule();
            timeEntry.set_text(next);
            hintLabel.text = T('时间已保存：' + next + '（提前 1 分钟刷新数据）');
            refreshStatus();
        });

        const previewBtn = new St.Button({label: T('试听天气播报'), can_focus: true, style_class: 'qy-dialog-btn'});
        previewBtn.connect('clicked', () => {
            const cityName = (this._data && this._data.cityName) || this._currentCity().name;
            const text = buildWeatherAlarmText(this._data, cityName, new Date());
            this._notifyAndSpeakWeatherAlarm(T('你好，这是晴屿天气的语音播报试听。') + text);
        });
        box.add_child(previewBtn);
        box.add_child(hintLabel);

        dialog.contentLayout.add_child(box);
        dialog.setButtons([{
            label: T('关闭'),
            action: () => dialog.close(),
            key: Clutter.KEY_Escape,
        }]);
        refreshStatus();
        dialog.open();
    }

    // ---------------- widget ----------------

    _createWidget() {
        this._root = new St.BoxLayout({
            vertical: true,
            reactive: true,
            track_hover: true,
            style_class: 'qy-card',
        });
        this._applyRootClasses();
        this._setupDrag();
        const bgGroup = Main.layoutManager._backgroundGroup || Main.layoutManager.backgroundGroup;
        if (!bgGroup) {
            logError(new Error('backgroundGroup unavailable'), 'qingyu-weather');
            return;
        }
        bgGroup.add_child(this._root);
        this._restorePosition();
        this._render();
    }

    _applyRootClasses() {
        if (!this._root)
            return;
        const all = [
            ...SKINS.map(s => `qy-skin-${s}`),
            ...SIZES.map(s => `qy-size-${s}`),
            ...FONTS.map(s => `qy-font-${s}`),
        ];
        for (const cls of all)
            this._root.remove_style_class_name(cls);
        this._root.add_style_class_name(`qy-skin-${SKINS[this._config.skin]}`);
        this._root.add_style_class_name(`qy-size-${SIZES[this._config.size]}`);
        this._root.add_style_class_name(`qy-font-${FONTS[this._config.font]}`);
        // 组件挂在 backgroundGroup 桌面层，始终不遮挡普通窗口；这里应用整体透明度。
        const opacity = OPACITIES.includes(Number(this._config.opacity)) ? Number(this._config.opacity) : 100;
        this._root.set_opacity(opacity / 100);
    }

    _setupDrag() {
        const action = new Clutter.DragAction({drag_axis: Clutter.DragAxis.BOTH});
        this._root.add_action(action);
        let startX = 0;
        let startY = 0;
        action.connect('drag-begin', () => {
            if (!this._root)
                return;
            startX = this._root.x;
            startY = this._root.y;
        });
        action.connect('drag-progress', (a, actor, dx, dy) => {
            if (!this._root)
                return;
            const pos = this._clampXY(Math.round(startX + dx), Math.round(startY + dy));
            this._root.set_position(pos.x, pos.y);
        });
        action.connect('drag-end', () => {
            if (!this._root || !this._config)
                return;
            this._config.x = this._root.x;
            this._config.y = this._root.y;
            this._saveConfig();
        });
        this._dragAction = action;
    }

    _monitorBounds() {
        const monitors = Main.layoutManager.monitors || [];
        if (monitors.length === 0) {
            const mon = Main.layoutManager.primaryMonitor;
            if (!mon)
                return {left: 0, top: 0, right: 1920, bottom: 1080};
            return {left: mon.x, top: mon.y, right: mon.x + mon.width, bottom: mon.y + mon.height};
        }
        let left = Infinity, top = Infinity, right = -Infinity, bottom = -Infinity;
        for (const m of monitors) {
            left = Math.min(left, m.x);
            top = Math.min(top, m.y);
            right = Math.max(right, m.x + m.width);
            bottom = Math.max(bottom, m.y + m.height);
        }
        return {left, top, right, bottom};
    }

    _clampXY(x, y) {
        const bounds = this._monitorBounds();
        const w = this._root ? (this._root.get_width() || 448) : 448;
        const h = this._root ? (this._root.get_height() || 300) : 300;
        return {
            x: clamp(x, bounds.left + 4, Math.max(bounds.left + 4, bounds.right - w - 4)),
            y: clamp(y, bounds.top + 4, Math.max(bounds.top + 4, bounds.bottom - h - 4)),
        };
    }

    _restorePosition() {
        if (!this._root)
            return;
        if (this._config.x !== null && this._config.y !== null) {
            const pos = this._clampXY(Math.round(this._config.x), Math.round(this._config.y));
            this._root.set_position(pos.x, pos.y);
        } else {
            GLib.idle_add(GLib.PRIORITY_DEFAULT_IDLE, () => {
                if (!this._root || !this._config)
                    return GLib.SOURCE_REMOVE;
                if (this._config.x === null || this._config.y === null)
                    this._placeDefault();
                return GLib.SOURCE_REMOVE;
            });
        }
    }

    _placeDefault() {
        if (!this._root || !this._config)
            return;
        const mon = Main.layoutManager.primaryMonitor;
        if (!mon)
            return;
        const w = this._root.get_width() || 448;
        const x = mon.x + mon.width - w - 40;
        const y = mon.y + 50;
        const pos = this._clampXY(x, y);
        this._root.set_position(pos.x, pos.y);
    }

    _clampPosition() {
        if (!this._root || !this._config)
            return;
        if (this._config.x === null || this._config.y === null) {
            this._placeDefault();
            return;
        }
        const pos = this._clampXY(Math.round(this._root.x), Math.round(this._root.y));
        this._root.set_position(pos.x, pos.y);
    }

    _scheduleRender() {
        if (this._renderId)
            return;
        this._renderId = GLib.idle_add(GLib.PRIORITY_DEFAULT_IDLE, () => {
            this._renderId = 0;
            if (this._active && this._root)
                this._render();
            return GLib.SOURCE_REMOVE;
        });
    }

    _makeButton(text, accessibleName, styleClass, onClick) {
        const btn = new St.Button({
            style_class: `qy-btn ${styleClass}`,
            reactive: true,
            can_focus: true,
            child: new St.Label({
                text: T(text),
                style_class: 'qy-primary qy-btn-text',
                x_align: Clutter.ActorAlign.CENTER,
                y_align: Clutter.ActorAlign.CENTER,
            }),
        });
        try {
            btn.accessible_name = T(accessibleName);
        } catch (e) {
            // 忽略
        }
        btn.connect('clicked', () => onClick());
        return btn;
    }

    _makeSpacer() {
        return new St.Widget({x_expand: true});
    }

    // ---------------- desktop extension pack ----------------

    _toggleExtension() {
        this._config.extensionExpanded = !this._config.extensionExpanded;
        this._saveConfig();
        if (this._config.extensionExpanded) {
            this._startExtensionMachineTimer();
        } else {
            this._stopExtensionMachineTimer();
        }
        this._scheduleRender();
    }

    _toggleLanguage() {
        this._config.language = Loc.isEnglish() ? 'zh' : 'en';
        Loc.setLanguage(this._config.language);
        this._saveConfig();
        this._scheduleRender();
    }

    _startExtensionMachineTimer() {
        if (this._extensionTimerId)
            return;
        this._sampleExtensionMachine();
        this._extensionTimerId = GLib.timeout_add_seconds(GLib.PRIORITY_DEFAULT, 5, () => {
            if (!this._active || !this._config || !this._config.extensionExpanded)
                return GLib.SOURCE_CONTINUE;
            this._sampleExtensionMachine();
            return GLib.SOURCE_CONTINUE;
        });
    }

    _stopExtensionMachineTimer() {
        if (this._extensionTimerId) {
            GLib.source_remove(this._extensionTimerId);
            this._extensionTimerId = 0;
        }
        this._extensionMachine = null;
    }

    _readProcText(path) {
        try {
            const [ok, bytes] = GLib.file_get_contents(path);
            if (!ok || !bytes)
                return '';
            return new TextDecoder('utf-8').decode(bytes);
        } catch (e) {
            return '';
        }
    }

    _sampleExtensionMachine() {
        let diskFreeBytes = 0, diskTotalBytes = 0;
        try {
            const info = Gio.File.new_for_path('/').query_filesystem_info('filesystem::free,filesystem::size', null);
            diskFreeBytes = info.get_attribute_uint64('filesystem::free');
            diskTotalBytes = info.get_attribute_uint64('filesystem::size');
        } catch (e) {
            // 取不到磁盘属性时显示 0，不影响其他状态
        }
        const raw = {
            loadavg: this._readProcText('/proc/loadavg'),
            meminfo: this._readProcText('/proc/meminfo'),
            uptime: this._readProcText('/proc/uptime'),
            cores: typeof GLib.get_num_processors === 'function' ? GLib.get_num_processors() : 1,
            diskFreeBytes,
            diskTotalBytes,
        };
        this._extensionMachine = parseMachineStatus(raw);
        this._extensionMachineAt = Date.now();
        if (this._active && this._root && this._config && this._config.extensionExpanded)
            this._scheduleRender();
    }

    _makeExtensionPanel() {
        const panel = new St.BoxLayout({
            vertical: true,
            style_class: 'qy-panel qy-extension',
            x_expand: true,
            spacing: 2,
        });
        panel.add_child(new St.Label({
            text: T('扩展面板 · 散步、骑行与机器'),
            style_class: 'qy-secondary qy-ext-title',
            x_align: Clutter.ActorAlign.START,
        }));
        const advice = buildWalkingAdvice(this._data, new Date());
        const adviceRow = new St.BoxLayout({
            vertical: false,
            style_class: 'qy-ext-row',
            x_expand: true,
            spacing: 8,
        });
        adviceRow.add_child(new St.Label({
            text: T(advice.verdict),
            style_class: 'qy-primary qy-ext-verdict',
            y_align: Clutter.ActorAlign.CENTER,
        }));
        adviceRow.add_child(new St.Label({
            text: T(advice.headline),
            style_class: 'qy-primary qy-ext-headline',
            x_expand: true,
            x_align: Clutter.ActorAlign.START,
            y_align: Clutter.ActorAlign.CENTER,
        }));
        panel.add_child(adviceRow);
        panel.add_child(new St.Label({
            text: T(advice.detail),
            style_class: 'qy-secondary qy-ext-detail',
            x_align: Clutter.ActorAlign.START,
        }));
        const riding = buildRidingAdvice(this._data, new Date());
        const ridingRow = new St.BoxLayout({
            vertical: false,
            style_class: 'qy-ext-row',
            x_expand: true,
            spacing: 8,
        });
        ridingRow.add_child(new St.Label({
            text: T(riding.verdict),
            style_class: 'qy-primary qy-ext-verdict',
            y_align: Clutter.ActorAlign.CENTER,
        }));
        ridingRow.add_child(new St.Label({
            text: T(riding.headline),
            style_class: 'qy-primary qy-ext-headline',
            x_expand: true,
            x_align: Clutter.ActorAlign.START,
            y_align: Clutter.ActorAlign.CENTER,
        }));
        panel.add_child(ridingRow);
        panel.add_child(new St.Label({
            text: T(riding.detail),
            style_class: 'qy-secondary qy-ext-detail',
            x_align: Clutter.ActorAlign.START,
        }));
        panel.add_child(new St.Label({
            text: T(formatSunLine(advice)),
            style_class: 'qy-secondary qy-ext-sun',
            x_align: Clutter.ActorAlign.START,
        }));
        panel.add_child(new St.Widget({style_class: 'qy-ext-divider', x_expand: true}));
        const lines = formatMachineLines(this._extensionMachine);
        const classes = ['qy-primary qy-ext-machine', 'qy-secondary qy-ext-machine', 'qy-secondary qy-ext-hint'];
        for (let i = 0; i < lines.length; i++) {
            panel.add_child(new St.Label({
                text: T(lines[i]),
                style_class: classes[Math.min(i, classes.length - 1)],
                x_align: Clutter.ActorAlign.START,
            }));
        }
        return panel;
    }

    _render() {
        if (!this._root || !this._config)
            return;
        this._root.destroy_all_children();
        const city = this._currentCity();
        const snap = this._data;

        // 顶部：城市 + 功能按钮
        const header = new St.BoxLayout({
            vertical: false,
            style_class: 'qy-header',
            x_expand: true,
        });
        header.add_child(this._makeButton(`${city.name}  ▾`, '切换城市', 'qy-city-btn qy-city', () => this._cycleCity()));
        header.add_child(this._makeSpacer());
        header.add_child(this._makeButton('文', '切换字体', 'qy-icon-btn qy-font-btn', () => this._cycleFont()));
        header.add_child(this._makeButton('Aa', '调整字号', 'qy-icon-btn qy-size-btn', () => this._cycleSize()));
        header.add_child(this._makeButton('◐', '切换配色风格', 'qy-icon-btn qy-skin-btn', () => this._cycleSkin()));
        header.add_child(this._makeButton('◑', '调整透明度', 'qy-icon-btn qy-opacity-btn', () => this._cycleOpacity()));
        header.add_child(this._makeButton('⏰', '天气闹钟', 'qy-icon-btn qy-alarm-btn', () => this._showWeatherAlarmDialog()));
        header.add_child(this._makeButton(Loc.isEnglish() ? '中' : 'EN', '切换语言', 'qy-icon-btn qy-lang-btn', () => this._toggleLanguage()));
        header.add_child(this._makeButton(
            this._config.extensionExpanded ? '▴' : '▾',
            this._config.extensionExpanded ? '收起扩展面板' : '展开扩展面板',
            'qy-icon-btn qy-expand-btn',
            () => this._toggleExtension()
        ));
        header.add_child(this._makeButton('↻', '刷新天气', 'qy-icon-btn qy-refresh-btn', () => this._refresh(true)));
        this._root.add_child(header);

        // 日期与状态
        let metaText;
        let metaClass = 'qy-secondary qy-meta';
        if (this._loading)
            metaText = T('正在更新…');
        else if (this._error) {
            metaText = T(this._error);
            metaClass = 'qy-warn qy-meta';
        } else if (snap) {
            metaText = Loc.isEnglish()
                ? `${snap.dateText} · updated ${snap.updatedText}`
                : `${snap.dateText} · ${snap.updatedText} 更新`;
        } else {
            metaText = T('等待刷新');
        }

        const metaRow = new St.BoxLayout({
            vertical: false,
            style_class: 'qy-meta-row',
            x_expand: true,
        });
        metaRow.add_child(new St.Label({
            text: metaText,
            style_class: metaClass,
            x_expand: true,
            x_align: Clutter.ActorAlign.START,
        }));
        if (snap && snap.aqi !== null && snap.aqi !== undefined) {
            metaRow.add_child(new St.Bin({
                style_class: 'qy-pill',
                x_align: Clutter.ActorAlign.END,
                child: new St.Label({
                    text: `AQI ${round(snap.aqi)} ${T(aqiCategory(snap.aqi))}`,
                    style_class: 'qy-pill-text qy-meta',
                }),
            }));
        }
        this._root.add_child(metaRow);

        if (!snap) {
            const empty = new St.BoxLayout({
                vertical: true,
                style_class: 'qy-empty',
                x_expand: true,
            });
            empty.add_child(new St.Label({
                text: this._loading ? T('正在获取最新天气…') : T(this._error || '暂无天气数据'),
                style_class: 'qy-primary qy-empty-title',
                x_align: Clutter.ActorAlign.CENTER,
            }));
            empty.add_child(new St.Label({
                text: T('点击右上角 ↻ 刷新按钮重试'),
                style_class: 'qy-secondary qy-empty-hint',
                x_align: Clutter.ActorAlign.CENTER,
            }));
            this._root.add_child(empty);
            if (this._config.extensionExpanded)
                this._root.add_child(this._makeExtensionPanel());
            this._root.add_child(this._makeFooter());
            return;
        }

        // 当前天气
        const mainRow = new St.BoxLayout({
            vertical: false,
            style_class: 'qy-main',
            x_expand: true,
        });
        mainRow.add_child(new St.Label({
            text: `${round(snap.currentTemp)}°`,
            style_class: 'qy-primary qy-temp',
            y_align: Clutter.ActorAlign.CENTER,
        }));
        mainRow.add_child(new St.Label({
            text: weatherEmoji(snap.code, !snap.isDay),
            style_class: 'qy-icon',
            y_align: Clutter.ActorAlign.CENTER,
        }));
        const info = new St.BoxLayout({
            vertical: true,
            style_class: 'qy-info',
            x_expand: true,
            y_align: Clutter.ActorAlign.CENTER,
        });
        info.add_child(new St.Label({
            text: T(wmoText(snap.code)),
            style_class: 'qy-primary qy-weather',
        }));
        info.add_child(new St.Label({
            text: T(`体感 ${round(snap.feelsLike)}° · 湿度 ${snap.humidity}%`),
            style_class: 'qy-secondary qy-detail',
        }));
        const day0 = snap.daily[0];
        if (day0) {
            info.add_child(new St.Label({
                text: T(`最高 ${day0.high}° / 最低 ${day0.low}°`),
                style_class: 'qy-secondary qy-detail',
            }));
        }
        info.add_child(new St.Label({
            text: T(`${windDir(snap.windDeg)} ${windLevel(snap.windSpeed)}级 · ${round(snap.windSpeed)} km/h`),
            style_class: 'qy-secondary qy-detail',
        }));
        mainRow.add_child(info);
        this._root.add_child(mainRow);

        // 逐小时
        const hourlyPanel = new St.BoxLayout({
            vertical: false,
            style_class: 'qy-panel qy-hourly',
            x_expand: true,
        });
        const hours = snap.hourly.slice(0, 6);
        for (const hp of hours) {
            const cell = new St.BoxLayout({
                vertical: true,
                style_class: 'qy-hour-cell',
                x_expand: true,
            });
            cell.add_child(new St.Label({
                text: T(hp.label),
                style_class: 'qy-secondary qy-h-time',
                x_align: Clutter.ActorAlign.CENTER,
            }));
            cell.add_child(new St.Label({
                text: weatherEmoji(hp.code, hp.night),
                style_class: 'qy-h-icon',
                x_align: Clutter.ActorAlign.CENTER,
            }));
            cell.add_child(new St.Label({
                text: `${hp.temp}°`,
                style_class: 'qy-primary qy-h-temp',
                x_align: Clutter.ActorAlign.CENTER,
            }));
            const hasPrecip = hp.precipProb >= 20;
            cell.add_child(new St.Label({
                text: hasPrecip ? `${hp.precipProb}%` : ' ',
                style_class: hasPrecip ? 'qy-rain-text qy-h-precip' : 'qy-h-precip',
                x_align: Clutter.ActorAlign.CENTER,
            }));
            hourlyPanel.add_child(cell);
        }
        this._root.add_child(hourlyPanel);

        // 未来三天
        const dailyPanel = new St.BoxLayout({
            vertical: false,
            style_class: 'qy-panel qy-daily',
            x_expand: true,
        });
        for (const dp of snap.daily.slice(0, 3)) {
            const cell = new St.BoxLayout({
                vertical: true,
                style_class: 'qy-day-cell',
                x_expand: true,
            });
            cell.add_child(new St.Label({
                text: T(dp.weekday),
                style_class: 'qy-primary qy-d-weekday',
                x_align: Clutter.ActorAlign.CENTER,
            }));
            cell.add_child(new St.Label({
                text: weatherEmoji(dp.code, false),
                style_class: 'qy-d-icon',
                x_align: Clutter.ActorAlign.CENTER,
            }));
            cell.add_child(new St.Label({
                text: `${dp.low}° / ${dp.high}°`,
                style_class: 'qy-secondary qy-d-temp',
                x_align: Clutter.ActorAlign.CENTER,
            }));
            dailyPanel.add_child(cell);
        }
        this._root.add_child(dailyPanel);

        if (this._config.extensionExpanded)
            this._root.add_child(this._makeExtensionPanel());
        this._root.add_child(this._makeFooter());
    }

    _makeFooter() {
        const footer = new St.BoxLayout({
            vertical: false,
            style_class: 'qy-footer-row',
            x_expand: true,
        });
        footer.add_child(new St.Label({
            text: T('天气数据：Open-Meteo · CC BY 4.0'),
            style_class: 'qy-secondary qy-footer',
            x_expand: true,
            x_align: Clutter.ActorAlign.START,
        }));
        footer.add_child(new St.Label({
            text: T(`主题：${SKIN_LABELS[this._config.skin]} · 拖动移动`),
            style_class: 'qy-secondary qy-footer',
            x_align: Clutter.ActorAlign.END,
        }));
        return footer;
    }

    // ---------------- actions ----------------

    _cycleCity() {
        const count = this._config.cities.length;
        if (count <= 1)
            return;
        this._serial++;
        this._loading = false;
        this._error = '';
        this._config.cityIndex = (this._config.cityIndex + 1) % count;
        this._saveConfig();
        this._loadCacheForCurrentCity();
        this._scheduleRender();
        this._refresh(true);
    }

    _cycleFont() {
        this._config.font = (this._config.font + 1) % FONTS.length;
        this._applyRootClasses();
        this._saveConfig();
        this._scheduleRender();
    }

    _cycleOpacity() {
        const current = Number(this._config.opacity);
        const idx = Math.max(0, OPACITIES.indexOf(OPACITIES.includes(current) ? current : 100));
        this._config.opacity = OPACITIES[(idx + 1) % OPACITIES.length];
        this._applyRootClasses();
        this._saveConfig();
        this._scheduleRender();
    }

    _cycleSize() {
        this._config.size = (this._config.size + 1) % SIZES.length;
        this._applyRootClasses();
        this._saveConfig();
        GLib.idle_add(GLib.PRIORITY_DEFAULT_IDLE, () => {
            if (this._active && this._root)
                this._clampPosition();
            return GLib.SOURCE_REMOVE;
        });
    }

    _cycleSkin() {
        this._config.skin = (this._config.skin + 1) % SKINS.length;
        this._applyRootClasses();
        this._saveConfig();
        this._scheduleRender();
    }
}