// 晴屿天气桌面端轻量多语言（GNOME Shell 扩展）。
// 纯 JS 模块，不依赖 GI；由 extension.js 读取 i18n-en.json 后调用 init()。

let language = 'zh';
let exact = {};

export function init(dict) {
    exact = (dict && typeof dict === 'object') ? dict : {};
    rules.length = 0;
    buildRules();
}

export function normalizeLanguage(id) {
    return String(id || '').trim().toLowerCase() === 'en' ? 'en' : 'zh';
}

export function setLanguage(id) {
    language = normalizeLanguage(id);
}

export function getLanguage() {
    return language;
}

export function isEnglish() {
    return language === 'en';
}

const rules = [];

function add(pattern, render) {
    rules.push({re: new RegExp(pattern, 'su'), render});
}

function monthShort(month) {
    const m = Number(month);
    const names = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
    return (m >= 1 && m <= 12) ? names[m - 1] : String(month);
}

function buildRules() {
    add('^(\\d+)月(\\d+)日 (.+)$', m => `${monthShort(m[1])} ${m[2]} ${T(m[3])}`);
    add('^(\\d+)/(\\d+) (.+)$', m => `${monthShort(m[1])}/${m[2]} ${T(m[3])}`);
    add('^(\\d+)时$', m => `${m[1]}:00`);
    add('^(\\d+)天(\\d+)小时$', m => `${m[1]}d ${m[2]}h`);
    add('^(\\d+)小时(\\d+)分$', m => `${m[1]}h ${m[2]}m`);
    add('^(\\d+)分钟$', m => `${m[1]} min`);
    add('^日照 (\\d+)小时(\\d+)分$', m => `Daylight ${m[1]}h ${m[2]}m`);
    add('^日出 (.+) · 日落 (.+) · 日照 (\\d+)小时(\\d+)分$', m => `Sunrise ${m[1]} · Sunset ${m[2]} · Daylight ${m[3]}h ${m[4]}m`);
    add('^日出 (.+) · 日落 (.+)$', m => `Sunrise ${m[1]} · Sunset ${m[2]}`);
    add('^日出 (.+)$', m => `Sunrise ${m[1]}`);
    add('^日落 (.+)$', m => `Sunset ${m[1]}`);

    add('^体感 (-?\\d+)° · 湿度 (\\d+)%$', m => `Feels ${m[1]}° · Humidity ${m[2]}%`);
    add('^最高 (-?\\d+)° / 最低 (-?\\d+)°$', m => `High ${m[1]}° / Low ${m[2]}°`);
    add('^(.+) (\\d+)级 · (\\d+) km/h$', m => `${T(m[1])} · Force ${m[2]} · ${m[3]} km/h`);
    add('^AQI (\\d+) (.+)$', m => `AQI ${m[1]} ${T(m[2])}`);
    add('^(.+) · (.+) 更新$', m => `${T(m[1])} · ${T(m[2])} updated`);

    add('^今天 (\\d+:\\d+)–(\\d+:\\d+) 散步$', m => `Walk today ${m[1]}–${m[2]}`);
    add('^明天 (\\d+:\\d+)–(\\d+:\\d+) 散步$', m => `Walk tomorrow ${m[1]}–${m[2]}`);
    add('^今天 (\\d+:\\d+)–(\\d+:\\d+) 骑摩托$', m => `Ride today ${m[1]}–${m[2]}`);
    add('^明天 (\\d+:\\d+)–(\\d+:\\d+) 骑摩托$', m => `Ride tomorrow ${m[1]}–${m[2]}`);
    add('^明天日出 (\\d+:\\d+)，白天光线充足时再骑车$', m => `Tomorrow's sunrise ${m[1]}, ride again in daylight`);
    add('^当前 (-?\\d+)°，骑行注意保暖与防风$', m => `Now ${m[1]}° — dress warm and block the wind`);
    add('^气温 (-?\\d+)°$', m => `Temp ${m[1]}°`);
    add('^降水 (\\d+)%$', m => `Rain ${m[1]}%`);
    add('^当前 (-?\\d+)°，外出注意体感温度$', m => `Now ${m[1]}° — dress for how it feels`);
    add('^明天日出 (\\d+:\\d+)(，白天合适时段气温更舒适)?$', m => `Tomorrow's sunrise ${m[1]}${m[2] ? ', daytime feels more comfortable' : ''}`);
    add('^CPU 负载 (\\d+)% \\(([\\d.]+)\\) · 内存 (.+)$', m => `CPU load ${m[1]}% (${m[2]}) · RAM ${m[3]}`);
    add('^CPU (\\d+)%$', m => `CPU ${m[1]}%`);
    add('^内存 (.+)$', m => `RAM ${m[1]}`);
    add('^磁盘可用 (.+) / (.+) · 已运行 (.+)$', m => `Disk free ${m[1]} / ${m[2]} · Uptime ${T(m[3])}`);
    add('^磁盘可用 (.+)$', m => `Disk free ${m[1]}`);
    add('^已运行 (.+)$', m => `Uptime ${T(m[1])}`);

    add('^天气闹钟：已开启（(.+?) (\\d{1,2}:\\d{2})）$', m => `Weather alarm: on (${T(m[1])} ${m[2]})`);
    add('^重复：(.+)$', m => `Repeat: ${T(m[1])}`);
    add('^时间已保存：(.+)（提前 1 分钟刷新数据）$', m => `Time saved: ${m[1]} (refreshes 1 minute early)`);
    add('^主题：(.+) · 拖动移动$', m => `Theme: ${T(m[1])} · Drag to move`);
    add('^(.+)（(\\d+)%）$', m => `${T(m[1])} (${m[2]}%)`);
    add('^🌡️ (.+) 天气突变提醒$', m => `🌡️ ${m[1]} weather change alert`);
    add('^☔ (.+) 降雨提醒$', m => `☔ Rain reminder for ${m[1]}`);
    add('^❄️ (.+) 降雪提醒$', m => `❄️ Snow reminder for ${m[1]}`);
    add('^(.+)预警$', m => `${T(m[1])} alert`);
}

function fallback(text) {
    if (!text || text.length > 260)
        return text;
    const separators = [' · ', ' / ', '、', '，', ', '];
    for (const sep of separators) {
        if (!text.includes(sep))
            continue;
        const parts = text.split(sep);
        if (parts.length < 2 || parts.length > 8)
            continue;
        let changed = false;
        const out = parts.map(p => {
            const translated = T(p);
            if (translated !== p)
                changed = true;
            return translated;
        });
        if (changed)
            return out.join(sep === '，' ? ', ' : sep);
    }
    return text;
}

export function T(text) {
    if (!isEnglish() || text === null || text === undefined)
        return text;
    const s = String(text);
    if (!s)
        return s;
    if (Object.prototype.hasOwnProperty.call(exact, s))
        return exact[s];
    for (const rule of rules) {
        const m = rule.re.exec(s);
        if (m)
            return rule.render(m);
    }
    return fallback(s);
}

export function Term(term) {
    if (!isEnglish())
        return term;
    if (term === '小雪') return 'Minor Snow';
    if (term === '大雪') return 'Major Snow';
    return T(term);
}

export function optionLabel(zh, en) {
    return isEnglish() ? en : zh;
}