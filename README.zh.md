<p align="center">
  <img src="docs/icon.png" width="112" alt="Better FGFC 应用图标">
</p>

<h1 align="center">Better FGFC: Search &amp; Updates</h1>

<p align="center">
  <b>监测 fgfc.lu 上卢森堡各市镇的招聘信息，显示哪些职位是新增、变更或已消失的。</b><br>
  离线数据库 · 变更跟踪 · 后台扫描 · 11 种语言
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0.0" src="https://img.shields.io/badge/Version-3.0.0-success"></a>
  <img alt="Internet: job sites only" src="https://img.shields.io/badge/Internet-job%20sites%20only-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

一款非官方 Android 应用，用于查看卢森堡各市镇及市镇联合体在 [fgfc.lu/fr-lu/jobs](https://www.fgfc.lu/fr-lu/jobs/) 上发布的职位。它读取招聘页面，把每个职位保存在手机上，并将每次扫描与上一次完全成功的扫描进行比较——让您立即看到哪些职位是**新增**、**变更**、**重新出现**或**已消失**的。

**下载：** APK 位于[发布页面](../../releases/latest)。需要 Android 8.0 或更高版本。

<p align="center">
  <img src="docs/screenshots/zh/1_home.png" width="200" alt="首页">
  <img src="docs/screenshots/zh/2_offers.png" width="200" alt="职位列表">
  <img src="docs/screenshots/zh/3_detail.png" width="200" alt="职位详情">
  <img src="docs/screenshots/zh/4_settings.png" width="200" alt="设置">
</p>

## 功能

- **按需扫描或后台扫描**（每 1、3、6、12 或 24 小时），出现新职位时发送通知。
- **进度显示**：百分比、已用时间和预计剩余时间——在应用内和通知中均可查看。
- **标签页** 新增 · 已变更 · 重新出现 · 已消失 · 全部当前职位，支持本地全文搜索、筛选（地区、截止日期、职业/薪资组、全职/兼职、身份、合同、部门、雇主、服务）和六种排序方式。已打开的职位会被标记为“已查看”并移到列表末尾。
- **招聘启事正文**：对于新增和已变更的职位，会加载雇主页面（如 Skeeled、市镇网站）的内容，并可离线搜索。
- **导出**当前列表为 TXT 或 PDF，可选简要或完整详情。
- **安全比较**：失败或不合理的扫描绝不会更改您的数据。
- **调试日志**（.txt 文件）：安装后的前 24 小时内始终记录，之后仅在每次启动后的第一分钟内记录——也可立即开启，时长可自选，直至持续记录。
- 一键**重置输入**和**重置设置**，另有**退出**按钮。
- **11 种语言**：英语、德语、普通话、印地语、西班牙语、法语、阿拉伯语、孟加拉语、葡萄牙语、俄语、乌尔都语。首次启动时应用以英语打开并询问您的语言。

## 隐私

无需账户，无跟踪，无广告，无云端。应用只访问 fgfc.lu 及其链接的雇主页面。所有职位、扫描历史、日志和设置都保存在您的设备上。本应用与 Fédération Générale de la Fonction Communale 及发布职位的市镇无关，也未使用 FGFC 标志。

## 从源代码构建

要求：JDK 17+ 和 Android SDK（平台 36，构建工具 36.0.0）。已包含 Gradle Wrapper。

```bash
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew testGithubDebugUnitTest
./gradlew assembleGithubRelease
```

如需签名发布版本，请创建 `signing/github.properties`，填写 `storeFile`、`storePassword`、`keyAlias` 和 `keyPassword`；没有该文件时，发布版 APK 不签名。`signing/` 文件夹已从 Git 中排除。

界面文字位于 `i18n/*.txt`（每行一条）。修改后运行 `python3 i18n/gen_strings.py i18n app/src/main/res`；该脚本会检查每种语言是否包含所有文字及相同的占位符。

## 许可证

依据 [Apache License 2.0](LICENSE) 授权。
