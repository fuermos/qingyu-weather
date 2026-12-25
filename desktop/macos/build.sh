#!/usr/bin/env bash
# 构建 macOS 桌面组件（生成 dist/QingyuWeather.app，内嵌 SIL OFL 字体与许可文本）
# 需要：macOS 12+，已安装 Xcode Command Line Tools（xcode-select --install）
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
APP_NAME="QingyuWeather.app"
BUNDLE="$HERE/dist/$APP_NAME"
CONTENTS="$BUNDLE/Contents"
MACOS_DIR="$CONTENTS/MacOS"
RES_DIR="$CONTENTS/Resources"
FONTS_DIR="$RES_DIR/Fonts"
VERSION="$(tr -d '[:space:]' < "$ROOT/VERSION" 2>/dev/null || true)"
if [[ ! "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "仓库根目录 VERSION 格式应为 x.y.z：$VERSION" >&2
    exit 1
fi

if ! command -v swiftc >/dev/null 2>&1 && ! xcrun --find swiftc >/dev/null 2>&1; then
    echo "未找到 swiftc，请先安装 Xcode Command Line Tools：xcode-select --install" >&2
    exit 1
fi
SWIFTC="$(command -v swiftc || xcrun --find swiftc)"

mkdir -p "$MACOS_DIR" "$FONTS_DIR"
cp "$ROOT/app/src/main/resources/i18n/en.json" "$RES_DIR/i18n-en.json"

# swiftc 在多文件且含顶层启动代码时要求 main.swift；这里把独立扩展包
# DesktopExtension.swift 与主体源码合并为一个翻译单元编译，保持主体结构不变，
# 扩展包随 App 二进制一起打进安装包。
BUILD_TMP="$(mktemp -d)"
trap 'rm -rf "$BUILD_TMP"' EXIT
COMBINED="$BUILD_TMP/QingyuWeatherDesktop.swift"
cat "$HERE/DesktopExtension.swift" "$HERE/Localization.swift" "$HERE/QingyuWeatherWidget.swift" > "$COMBINED"

echo "正在编译 Swift 源码（主体 + 扩展包）..."
"$SWIFTC" -O \
    -framework Cocoa -framework CoreGraphics -framework Foundation \
    -o "$MACOS_DIR/QingyuWeatherDesktop" \
    "$COMBINED"
rm -rf "$BUILD_TMP"
trap - EXIT

cat > "$CONTENTS/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>CFBundleName</key>
    <string>晴屿天气</string>
    <key>CFBundleDisplayName</key>
    <string>晴屿天气桌面组件</string>
    <key>CFBundleIdentifier</key>
    <string>com.qingyu.weather.desktop</string>
    <key>CFBundleExecutable</key>
    <string>QingyuWeatherDesktop</string>
    <key>CFBundlePackageType</key>
    <string>APPL</string>
    <key>CFBundleShortVersionString</key>
    <string>${VERSION}</string>
    <key>CFBundleVersion</key>
    <string>${VERSION}</string>
    <key>LSMinimumSystemVersion</key>
    <string>12.0</string>
    <key>LSUIElement</key>
    <true/>
    <key>NSHighResolutionCapable</key>
    <true/>
    <key>NSPrincipalClass</key>
    <string>NSApplication</string>
    <key>ATSApplicationFontsPath</key>
    <string>Fonts</string>
</dict>
</plist>
PLIST

NOTO="$ROOT/app/src/main/res/font/noto_sans_sc_medium.otf"
WENKAI="$ROOT/app/src/main/res/font/lxgwwenkai_lite_regular.ttf"
LIC_DIR="$ROOT/app/src/main/assets/licenses"
if [ -f "$NOTO" ] && [ -f "$WENKAI" ]; then
    cp "$NOTO" "$FONTS_DIR/NotoSansSC-Medium.otf"
    cp "$WENKAI" "$FONTS_DIR/LXGWWenKaiLite-Regular.ttf"
    [ -f "$LIC_DIR/OFL-NotoSansSC.txt" ] && cp "$LIC_DIR/OFL-NotoSansSC.txt" "$FONTS_DIR/"
    [ -f "$LIC_DIR/OFL-LXGWWenKai.txt" ] && cp "$LIC_DIR/OFL-LXGWWenKai.txt" "$FONTS_DIR/"
    echo "已内嵌 OFL 字体：思源黑体 / 霞鹜文楷"
else
    echo "未找到仓库内字体文件，跳过内嵌字体（仍可使用系统字体）" >&2
fi

if command -v codesign >/dev/null 2>&1; then
    codesign --force --deep --sign - "$BUNDLE" >/dev/null 2>&1 || true
fi

ZIP="$HERE/dist/qingyu-weather-desktop-macos-v$VERSION.zip"
rm -f "$ZIP"
if command -v ditto >/dev/null 2>&1; then
    ditto -c -k --sequesterRsrc --keepParent "$BUNDLE" "$ZIP"
else
    (cd "$HERE/dist" && zip -qr "$ZIP" "$APP_NAME")
fi
echo "发布包：$ZIP"

echo "构建完成：$BUNDLE"
echo "运行：open \"$BUNDLE\""
echo "安装到应用程序（可选）：cp -R \"$BUNDLE\" /Applications/"