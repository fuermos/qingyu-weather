import test from 'node:test';
import assert from 'node:assert/strict';
import {
    parseClock,
    buildWalkingAdvice,
    buildRidingAdvice,
    formatSunLine,
    parseMachineStatus,
    formatMachineLines,
    formatUptime,
} from '../qingyu-weather@fuermos/desktop-extension.js';

test('parseClock 支持 ISO 本地时间与 HH:MM', () => {
    assert.equal(parseClock('2026-12-25T06:20'), 380);
    assert.equal(parseClock('06:20'), 380);
    assert.equal(parseClock(''), -1);
});

test('散步建议 chooses a daylight suitable window and formats sun line', () => {
    const hourly = [];
    for (let h = 0; h < 24; h++) {
        hourly.push({hour: h, label: h === 0 ? '现在' : `${h}时`, temp: 16, code: 0, precipProb: 10, windSpeed: 8});
    }
    hourly[13].temp = 24;
    hourly[13].code = 1;
    hourly[13].precipProb = 5;
    const snap = {
        currentTime: '2026-12-25T06:00',
        currentTemp: 14,
        code: 0,
        windSpeed: 8,
        hourly,
        daily: [{sunrise: '2026-12-25T06:30', sunset: '2026-12-25T18:10', high: 22, low: 10, precipProb: 10}],
    };
    const advice = buildWalkingAdvice(snap, new Date(2026, 11, 25, 6, 0));
    assert.equal(advice.verdict, '适合散步');
    assert.match(advice.headline, /今天 \d\d:\d\d–\d\d:\d\d 散步/);
    assert.equal(advice.hasSunTimes, true);
    assert.match(formatSunLine(advice), /日出 06:30 · 日落 18:10 · 日照 11小时40分/);
});

test('rain blocks walking advice', () => {
    const snap = {
        currentTime: '2026-12-25T10:00',
        currentTemp: 12,
        code: 65,
        windSpeed: 20,
        hourly: [{hour: 10, label: '现在', temp: 12, code: 65, precipProb: 90, windSpeed: 20}],
        daily: [{sunrise: '2026-12-25T06:30', sunset: '2026-12-25T18:10', high: 14, low: 8, precipProb: 90}],
    };
    const advice = buildWalkingAdvice(snap, new Date(2026, 11, 25, 10, 0));
    assert.equal(advice.verdict, '暂不建议');
    assert.match(advice.detail, /降水/);
});

test('missing sun times degrades gracefully', () => {
    const advice = buildWalkingAdvice({
        currentTime: '2026-12-25T10:00',
        currentTemp: 18,
        code: 0,
        windSpeed: 5,
        hourly: [{hour: 10, label: '现在', temp: 18, code: 0, precipProb: 0, windSpeed: 5}],
        daily: [{sunrise: '', sunset: '', high: 20, low: 10, precipProb: 0}],
    }, new Date(2026, 11, 25, 10, 0));
    assert.equal(advice.hasSunTimes, false);
    assert.match(formatSunLine(advice), /暂未提供/);
});

test('parseMachineStatus parses Linux proc files and formats compact lines', () => {
    const st = parseMachineStatus({
        loadavg: '0.50 0.42 0.30 1/500 12345\n',
        meminfo: 'MemTotal:       16384000 kB\nMemFree:        1000000 kB\nMemAvailable:    6000000 kB\n',
        uptime: '90061.50 170000.00\n',
        cores: 4,
        diskFreeBytes: 120 * 1024 ** 3,
        diskTotalBytes: 512 * 1024 ** 3,
    });
    assert.equal(st.loadPercent, 13);
    assert.equal(st.memPercent, 63);
    assert.equal(st.memTotalGb.toFixed(1), '15.6');
    assert.equal(st.memUsedGb.toFixed(1), '9.9');
    assert.equal(formatUptime(st.uptimeSec), '1天1小时');
    const lines = formatMachineLines(st);
    assert.equal(lines.length, 3);
    assert.match(lines[0], /CPU 负载 13%.*内存 63%/);
    assert.match(lines[1], /磁盘可用 120 GB \/ 512 GB · 已运行 1天1小时/);
    assert.match(lines[2], /收起后停止采集/);
});

test('formatMachineLines handles null status', () => {
    const lines = formatMachineLines(null);
    assert.match(lines[0], /采样中/);
});

test('骑摩托建议 recommends daytime dry and calm window', () => {
    const hourly = [];
    for (let h = 0; h < 24; h++) {
        hourly.push({hour: h, label: h === 0 ? '现在' : `${h}时`, temp: 21, code: 1, precipProb: 10, windSpeed: 8});
    }
    hourly[10].code = 45; // 雾
    hourly[14].precipProb = 55;
    const snap = {
        currentTime: '2026-12-25T06:00',
        currentTemp: 14,
        code: 0,
        windSpeed: 8,
        hourly,
        daily: [
            {sunrise: '2026-12-25T06:30', sunset: '2026-12-25T18:10', high: 24, low: 12, precipProb: 10},
            {sunrise: '2026-12-26T06:31', sunset: '2026-12-26T18:11', high: 24, low: 12, precipProb: 10},
        ],
    };
    const advice = buildRidingAdvice(snap, new Date(2026, 11, 25, 6, 0));
    assert.equal(advice.verdict, '适合骑行');
    assert.match(advice.headline, /今天 \d\d:\d\d–\d\d:\d\d 骑摩托/);
    const startHour = Number(advice.headline.slice(3, 5));
    assert.ok(startHour >= 7 && startHour <= 16);
    assert.notEqual(startHour, 10);
    assert.doesNotMatch(advice.headline, /14:00–/);
    assert.match(advice.detail, /气温/);
});

test('骑摩托建议 blocks rain, fog and late night', () => {
    const rainy = {
        currentTime: '2026-12-25T10:00',
        currentTemp: 12,
        code: 65,
        windSpeed: 12,
        hourly: [{hour: 10, label: '现在', temp: 12, code: 65, precipProb: 90, windSpeed: 12}],
        daily: [{sunrise: '2026-12-25T06:30', sunset: '2026-12-25T18:10', high: 14, low: 8, precipProb: 90}],
    };
    const bad = buildRidingAdvice(rainy, new Date(2026, 11, 25, 10, 0));
    assert.equal(bad.verdict, '暂不建议');
    assert.equal(bad.headline, '今天暂不建议骑摩托');
    assert.match(bad.detail, /降水或大雾/);

    const clear = {
        currentTime: '2026-12-25T18:30',
        currentTemp: 12,
        code: 0,
        windSpeed: 5,
        hourly: [{hour: 18, label: '现在', temp: 12, code: 0, precipProb: 0, windSpeed: 5}],
        daily: [{sunrise: '2026-12-25T06:30', sunset: '2026-12-25T18:10', high: 14, low: 8, precipProb: 0}],
    };
    const evening = buildRidingAdvice(clear, new Date(2026, 11, 25, 18, 30));
    assert.equal(evening.verdict, '今晚已过');
    assert.match(evening.headline, /明天再骑车/);
});

test('骑摩托建议 handles null snapshot', () => {
    const advice = buildRidingAdvice(null, new Date(2026, 11, 25, 10, 0));
    assert.equal(advice.verdict, '暂不建议');
    assert.match(advice.headline, /暂无骑行建议/);
});
