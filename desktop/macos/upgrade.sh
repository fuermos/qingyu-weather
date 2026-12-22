#!/usr/bin/env bash
# 一键检查并升级 macOS 桌面组件到 GitHub 最新桌面版
# 用法：bash upgrade.sh
set -euo pipefail

REPO="fuermos/qingyu-weather"
DEST_DIR="$HOME/Applications"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

echo "正在检查最新版本…"
ASSET="$(python3 - "$REPO" "$TMP" <<'PY'
import json
import sys
import urllib.request
from pathlib import Path

repo, tmp = sys.argv[1], sys.argv[2]
req = urllib.request.Request(
    f"https://api.github.com/repos/{repo}/releases?per_page=30",
    headers={"User-Agent": "qingyu-weather-desktop-updater/1.0", "Accept": "application/vnd.github+json"},
)
try:
    with urllib.request.urlopen(req, timeout=30) as r:
        releases = json.load(r)
except Exception as e:
    print(f"检查更新失败：{e}", file=sys.stderr)
    sys.exit(1)

def ver(tag):
    raw = ""
    if tag.startswith("v") and tag[1:2].isdigit():
        raw = tag[1:]
    elif tag.startswith("desktop-v"):
        raw = tag[len("desktop-v"):]
    if not raw:
        return None
    try:
        parts = tuple(int(x) for x in raw.split(".")[:3])
        if len(parts) < 2:
            return None
        return parts + (0,) * (3 - len(parts))
    except Exception:
        return None

best = None
for rel in releases:
    if rel.get("draft") or rel.get("prerelease"):
        continue
    tag = rel.get("tag_name") or ""
    v = ver(tag)
    if v is None:
        continue
    for asset in rel.get("assets") or []:
        name = (asset.get("name") or "").lower()
        if "macos" in name and name.endswith(".zip"):
            if best is None or v > best["ver"]:
                best = {"tag": tag, "ver": v, "url": asset["browser_download_url"], "name": asset["name"], "size": asset.get("size") or 0}
if not best:
    print("未找到 macOS 发布包（可能尚未构建完成）", file=sys.stderr)
    sys.exit(1)

dest = Path(tmp) / best["name"]
print(f"发现 {best['tag']}：{best['name']}", file=sys.stderr)
urllib.request.urlretrieve(best["url"], dest)
if best["size"] and dest.stat().st_size != best["size"]:
    print("下载文件大小不一致，已中止", file=sys.stderr)
    sys.exit(1)
print(dest)
PY
)"

mkdir -p "$TMP/unpacked" "$DEST_DIR"
/usr/bin/ditto -x -k "$ASSET" "$TMP/unpacked"
NEW_APP="$(find "$TMP/unpacked" -maxdepth 2 -name '*.app' | head -n 1)"
if [ -z "$NEW_APP" ]; then
    echo "更新包内未找到 .app" >&2
    exit 1
fi

pkill -x QingyuWeatherDesktop >/dev/null 2>&1 || true
sleep 1
SRC_APP="$HOME/Applications/QingyuWeather.app"
if [ -d "$SRC_APP" ]; then
    rm -rf "$SRC_APP"
elif [ -d "/Applications/QingyuWeather.app" ]; then
    rm -rf "/Applications/QingyuWeather.app"
fi
cp -R "$NEW_APP" "$DEST_DIR/QingyuWeather.app"
xattr -dr com.apple.quarantine "$DEST_DIR/QingyuWeather.app" >/dev/null 2>&1 || true
open "$DEST_DIR/QingyuWeather.app"
echo "升级完成：$DEST_DIR/QingyuWeather.app"