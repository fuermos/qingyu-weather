# 统一全平台发布（Actions 模板）

`desktop-release.yml` 是可直接使用的 GitHub Actions 工作流模板：发版时只打一个 `vX.Y.Z` tag，Android APK 与桌面端资产都进入同一个 Release。

- 在 Ubuntu 运行器上读取仓库根目录 `VERSION`，执行 `desktop/ubuntu/package.sh`，把 `qingyu-weather-desktop-ubuntu-v<VERSION>.zip` 上传到 `vX.Y.Z` Release；
- 在 macOS 运行器上读取 `VERSION`，执行 `desktop/macos/build.sh`，把 `qingyu-weather-desktop-macos-v<VERSION>.zip` 上传到同一个 `vX.Y.Z` Release；
- 若 Release 还不存在，会先创建它；已存在则仅追加资产，不覆盖 Android APK 与 Windows exe；
- 支持 tag push 自动触发，也支持在 Actions 页面手动触发并填写 tag。

## 启用方式（只需一次）

当前本机 GitHub Token 缺少 `workflow` 权限，无法通过 API 推送 `.github/workflows/` 文件，因此模板放在 `desktop/ci/` 目录：

1. 打开仓库的 GitHub 网页端，进入 `main` 分支；
2. 新建文件 `.github/workflows/release-desktop-assets.yml`，把 `desktop/ci/desktop-release.yml` 的全部内容粘贴进去并提交；
3. 以后每次发版推送 `vX.Y.Z` tag 时，macOS 与 Ubuntu 资产会自动上传到该版本的 Release；也可在 Actions 页面手动运行 `Release Desktop Assets` 并填写 tag。

如果不启用工作流，也可以在对应系统本地构建后手动上传到同一个 Release：

```bash
bash desktop/ubuntu/package.sh            # 读取根目录 VERSION
bash desktop/macos/build.sh               # 读取根目录 VERSION，需 macOS + Xcode CLT
```