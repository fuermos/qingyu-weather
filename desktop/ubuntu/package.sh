#!/usr/bin/env bash
# 打包 Ubuntu 桌面组件为可直接下载的 zip（无需克隆仓库）
# 用法：bash desktop/ubuntu/package.sh [version]
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
UUID="qingyu-weather@fuermos"
VERSION="${1:-$(cat "$ROOT/VERSION" 2>/dev/null || echo 0.0.0)}"
VERSION="$(printf '%s' "$VERSION" | tr -d '[:space:]')"
if [[ ! "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "VERSION 格式应为 x.y.z：$VERSION" >&2
    exit 1
fi
DIST="$HERE/dist"
STAGE="$DIST/pkg"
ZIP="$DIST/qingyu-weather-desktop-ubuntu-v$VERSION.zip"
FONT_SRC="$ROOT/app/src/main/res/font"
LIC_SRC="$ROOT/app/src/main/assets/licenses"

rm -rf "$STAGE"
mkdir -p "$STAGE/$UUID" "$STAGE/fonts" "$DIST"

cp "$HERE/install.sh" "$HERE/upgrade.sh" "$STAGE/"
chmod +x "$STAGE/install.sh" "$STAGE/upgrade.sh"
cp "$HERE/$UUID/metadata.json" "$HERE/$UUID/extension.js" "$HERE/$UUID/stylesheet.css" "$HERE/$UUID/desktop-extension.js" "$HERE/$UUID/localization.js" "$HERE/$UUID/i18n-en.json" "$STAGE/$UUID/"

if [ -f "$FONT_SRC/noto_sans_sc_medium.otf" ] && [ -f "$FONT_SRC/lxgwwenkai_lite_regular.ttf" ]; then
    cp "$FONT_SRC/noto_sans_sc_medium.otf" "$STAGE/fonts/noto_sans_sc_medium.otf"
    cp "$FONT_SRC/lxgwwenkai_lite_regular.ttf" "$STAGE/fonts/lxgwwenkai_lite_regular.ttf"
    cp "$LIC_SRC/OFL-NotoSansSC.txt" "$LIC_SRC/OFL-LXGWWenKai.txt" "$STAGE/fonts/"
else
    echo "未找到仓库内字体，发布包将不带内置字体（仍可用系统字体）" >&2
fi

rm -f "$ZIP"
PYTHON_BIN=""
if command -v python3 >/dev/null 2>&1 && python3 -c 'import sys' >/dev/null 2>&1; then
    PYTHON_BIN="python3"
elif command -v python >/dev/null 2>&1 && python -c 'import sys' >/dev/null 2>&1; then
    PYTHON_BIN="python"
fi
if command -v zip >/dev/null 2>&1; then
    (cd "$STAGE" && zip -qr "$ZIP" .)
elif [ -n "$PYTHON_BIN" ]; then
    "$PYTHON_BIN" - "$STAGE" "$ZIP" <<'PY'
import os, sys, zipfile
stage, out = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    for root, _dirs, files in os.walk(stage):
        for f in sorted(files):
            full = os.path.join(root, f)
            arc = os.path.relpath(full, stage).replace(os.sep, "/")
            zi = zipfile.ZipInfo.from_file(full, arc)
            zi.compress_type = zipfile.ZIP_DEFLATED
            if arc.endswith(".sh"):
                zi.external_attr = (0o100755 & 0xFFFF) << 16
            with open(full, "rb") as src, z.open(zi, "w") as dst:
                dst.write(src.read())
PY
else
    echo "未找到 zip 或 python3 命令，请先安装其中之一" >&2
    exit 1
fi
rm -rf "$STAGE"
echo "打包完成：$ZIP"