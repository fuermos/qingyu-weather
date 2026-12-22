# 桌面端自动打包（GitHub Actions）

`desktop-release.yml` 是可直接使用的 GitHub Actions 工作流模板：在 Ubuntu 运行器上打包 Ubuntu zip，在 macOS 运行器上编译 `QingyuWeather.app` 并打 zip，然后自动创建/上传到 `desktop-v1.0.0` Release。

本仓库当前使用的 GitHub Token 没有 `workflow` 权限，无法通过 API 直接写入 `.github/workflows/`，所以模板暂存放在 `desktop/ci/`。启用方式（任选其一）：

1. **GitHub 网页端**：在 `desktop` 分支打开 `desktop/ci/desktop-release.yml` → 复制内容 → 点「Add file → Create new file」，文件名填 `.github/workflows/desktop-release.yml` → 粘贴并提交。提交后自动触发，也可在 Actions 页面点「Run workflow」。
2. **本地有 macOS/Linux**：执行 `bash desktop/macos/build.sh` 与 `bash desktop/ubuntu/package.sh` 后手动把 `desktop/macos/dist/*.zip` 上传到 Release。

工作流仅需仓库自带的 `GITHUB_TOKEN`（`permissions: contents: write`），不依赖任何额外 Secret。