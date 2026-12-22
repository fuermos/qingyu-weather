#!/usr/bin/env bash
# 一键检查并升级 Ubuntu 桌面组件到 GitHub 最新桌面版
# 用法：bash upgrade.sh
set -euo pipefail

REPO="fuermos/qingyu-weather"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

if ! command -v python3 >/dev/null 2>&1; then
    echo "需要 python3 获取更新，请先安装：sudo apt install python3" >&2
    exit 1
fi

echo "正在检查最新版本…"
ASSET="$("python3" - "$REPO" "$TMP" <<'PY'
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
        if "ubuntu" in name and name.endswith(".zip"):
            if best is None or v > best["ver"]:
                best = {"tag": tag, "ver": v, "url": asset["browser_download_url"], "name": asset["name"], "size": asset.get("size") or 0}
if not best:
    print("未找到 Ubuntu 发布包", file=sys.stderr)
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

mkdir -p "$TMP/unpacked"
if command -v unzip >/dev/null 2>&1; then
    unzip -q "$ASSET" -d "$TMP/unpacked"
else
    python3 - "$ASSET" "$TMP/unpacked" <<'PY'
import sys, zipfile
zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])
PY
fi

INSTALLER="$(find "$TMP/unpacked" -maxdepth 2 -name install.sh | head -n 1)"
if [ -z "$INSTALLER" ]; then
    echo "更新包内未找到 install.sh" >&2
    exit 1
fi

bash "$INSTALLER"
echo "升级完成。若组件未刷新，请注销并重新登录，或执行："
echo "  gnome-extensions disable qingyu-weather@fuermos && gnome-extensions enable qingyu-weather@fuermos"