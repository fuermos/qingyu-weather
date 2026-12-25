#!/usr/bin/env bash
# 安装晴屿天气 GNOME Shell 扩展（Ubuntu 24.04+ / GNOME 45+）
# 用法：bash install.sh
set -euo pipefail

UUID="qingyu-weather@fuermos"
HERE="$(cd "$(dirname "$0")" && pwd)"
SRC="$HERE/$UUID"
ROOT="$(cd "$HERE/../.." && pwd)"
DEST="$HOME/.local/share/gnome-shell/extensions/$UUID"

if [ ! -f "$SRC/extension.js" ]; then
    echo "未找到扩展文件：$SRC" >&2
    exit 1
fi

mkdir -p "$DEST"
cp "$SRC/metadata.json" "$SRC/extension.js" "$SRC/stylesheet.css" "$SRC/desktop-extension.js" "$SRC/localization.js" "$SRC/i18n-en.json" "$DEST/"
echo "已复制扩展到：$DEST"

# 可选：安装 SIL OFL 开源字体（思源黑体 / 霞鹜文楷），方便“文”按钮切换字体
# 发布包内字体在 $HERE/fonts；从仓库直接运行时回退到 app/src/main/res/font
FONT_SRC="$HERE/fonts"
if [ ! -f "$FONT_SRC/noto_sans_sc_medium.otf" ]; then
    FONT_SRC="$ROOT/app/src/main/res/font"
fi
LIC_SRC="$HERE/fonts"
if [ ! -f "$LIC_SRC/OFL-NotoSansSC.txt" ]; then
    LIC_SRC="$ROOT/app/src/main/assets/licenses"
fi
if [ -f "$FONT_SRC/lxgwwenkai_lite_regular.ttf" ] && [ -f "$FONT_SRC/noto_sans_sc_medium.otf" ]; then
    FONT_DEST="$HOME/.local/share/fonts/qingyu-weather"
    mkdir -p "$FONT_DEST"
    cp "$FONT_SRC/lxgwwenkai_lite_regular.ttf" "$FONT_DEST/LXGWWenKaiLite-Regular.ttf"
    cp "$FONT_SRC/noto_sans_sc_medium.otf" "$FONT_DEST/NotoSansSC-Medium.otf"
    [ -f "$LIC_SRC/OFL-LXGWWenKai.txt" ] && cp "$LIC_SRC/OFL-LXGWWenKai.txt" "$FONT_DEST/"
    [ -f "$LIC_SRC/OFL-NotoSansSC.txt" ] && cp "$LIC_SRC/OFL-NotoSansSC.txt" "$FONT_DEST/"
    if command -v fc-cache >/dev/null 2>&1; then
        fc-cache -f >/dev/null 2>&1 || true
    fi
    echo "已安装 OFL 开源字体到：$FONT_DEST"
else
    echo "未在仓库中找到内置字体，跳过字体安装（仍可使用系统字体）"
fi

if command -v gnome-extensions >/dev/null 2>&1; then
    gnome-extensions enable "$UUID" 2>/dev/null || true
    echo "尝试启用扩展：gnome-extensions enable $UUID"
fi

echo "完成。若组件未出现：注销并重新登录（Wayland 会话必需），然后执行："
echo "  gnome-extensions enable $UUID"
echo "配置文件：$HOME/.config/qingyu-weather-desktop/config.json"