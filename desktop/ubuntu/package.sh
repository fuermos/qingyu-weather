#!/usr/bin/env bash
# 打包 Ubuntu 桌面组件为可直接下载的 zip（无需克隆仓库）
# 用法：bash desktop/ubuntu/package.sh [version]
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
UUID="qingyu-weather@fuermos"
VERSION="${1:-1.0.0}"
DIST="$HERE/dist"
STAGE="$DIST/pkg"
ZIP="$DIST/qingyu-weather-desktop-ubuntu-v$VERSION.zip"
FONT_SRC="$ROOT/app/src/main/res/font"
LIC_SRC="$ROOT/app/src/main/assets/licenses"

rm -rf "$STAGE"
mkdir -p "$STAGE/$UUID" "$STAGE/fonts" "$DIST"

cp "$HERE/install.sh" "$HERE/upgrade.sh" "$STAGE/"
chmod +x "$STAGE/install.sh" "$STAGE/upgrade.sh"
cp "$HERE/$UUID/metadata.json" "$HERE/$UUID/extension.js" "$HERE/$UUID/stylesheet.css" "$STAGE/$UUID/"

if [ -f "$FONT_SRC/noto_sans_sc_medium.otf" ] && [ -f "$FONT_SRC/lxgwwenkai_lite_regular.ttf" ]; then
    cp "$FONT_SRC/noto_sans_sc_medium.otf" "$STAGE/fonts/noto_sans_sc_medium.otf"
    cp "$FONT_SRC/lxgwwenkai_lite_regular.ttf" "$STAGE/fonts/lxgwwenkai_lite_regular.ttf"
    cp "$LIC_SRC/OFL-NotoSansSC.txt" "$LIC_SRC/OFL-LXGWWenKai.txt" "$STAGE/fonts/"
else
    echo "未找到仓库内字体，发布包将不带内置字体（仍可用系统字体）" >&2
fi

rm -f "$ZIP"
if command -v zip >/dev/null 2>&1; then
    (cd "$STAGE" && zip -qr "$ZIP" .)
else
    echo "未找到 zip 命令，请先安装：sudo apt install zip" >&2
    exit 1
fi
rm -rf "$STAGE"
echo "打包完成：$ZIP"