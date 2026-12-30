# 瞬码 2FA

Android 本地 TOTP 验证器和账号记事簿，支持 Android 8.0 及以上版本。

[下载最新版 APK](https://github.com/FZZZZZZZZZ19/2FA/releases/latest) · [全部版本](https://github.com/FZZZZZZZZZ19/2FA/releases)

## 使用

首页右上角的太阳或月亮图标可切换浅色和深色模式。应用会记住你的选择。点按验证码后，复制图标会短暂变为对勾。

- 点击「添加账号」，填写账号、密码、2FA 密钥、标签和备注。除账号外均可留空。
- 密钥支持 Base32 和 otpauth://totp/ 链接。首页显示动态码和倒计时，点按数字复制。通过链接可指定 6 位或 8 位、周期及 SHA1、SHA256、SHA512。
- 已保存密码的账号卡片提供「复制账号」和「复制密码」。复制密码无需显示明文，详情页也可直接复制当前输入的密码或密钥。
- 点星标置顶常用账号，长按账号名称复制账号。点击标签可配合搜索框筛选，再点一次取消。动态码最后 5 秒变为橙色，复制时会提示剩余秒数。
- 在「详情」里查看或编辑记录。搜索范围包括账号、标签和备注。临时生成的密钥只有主动保存后才会进入记事簿。
- 从旧版升级请直接覆盖安装。v1.1 的四栏数据会以空密码读取。请先自行保留密钥和恢复码，清除数据或卸载会删除记录。

## 隐私与更新

记事簿通过 Android Keystore 和 AES-GCM 加密保存在本机。应用没有独立解锁步骤，能打开应用的人可以查看密码和验证码。重要账号建议分开保存密码和第二因素。复制操作会把内容放入系统剪贴板。

v1.3 起点击首页「检查更新」会直连 GitHub 的最新正式版接口，不发送账号信息。日常生成验证码不需要网络。确认下载后，应用会校验 APK 大小、SHA-256、包名、版本和签名，再启动系统安装界面。首次安装更新可能需要在系统设置中允许此来源。无法连接时可从上方发布页手动下载。

## 构建和发布

使用 JDK 17、Android SDK 37 和 Gradle Wrapper。在项目根目录运行 ./gradlew test lintRelease assembleRelease，Windows 使用 gradlew.bat。发布包需要自行签名，仓库不含私钥。自签构建无法覆盖不同签名的官方包。

发布新版本时递增 versionCode，使用数字版本号（例如 1.4 或 1.4.1）。在对应提交创建正式 Release，标签为 v1.4，上传同签名的 Pulse2FA-1.4.apk，并将它设为最新正式版。应用按此命名规则识别安装包，并读取 GitHub 提供的 SHA-256 摘要。

从 v1.3.1 起，若 GitHub API 暂时不可用，应用会直接读取最新 Release 的 update.json。上传 APK 后，将该 Release API 响应中的 tag_name、draft（false）、prerelease（false）、assets 四项保存为 UTF-8 JSON 并作为 update.json 上传。assets 数组中的 APK 需包含 name、browser_download_url、size 和 digest。两条路径使用相同的安装包校验。
