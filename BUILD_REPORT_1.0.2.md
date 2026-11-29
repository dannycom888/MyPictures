# My Pictures v1.0.2 构建报告

构建日期：2026-11-29（America/New_York）

## 发布状态（重要）
- 用户 2026-11-29 定稿图标 A2 后随即说「先等」：**A2 版目前只在本地构建完成，未发版**——未推送 A2 相关提交、未替换 GitHub Release 资产，等用户下一步通知再发。
- 此前已发布的 v1.0.2 Release（https://github.com/dannycom888/MyPictures/releases/tag/v1.0.2 ，commit 2ec9c3a）装的是 A 版原发光图标（APK 5,556,176 字节，SHA-256 `46889919ab9d500ff5085a493b8c460fdbf4a475ca134ed2674eef97786b0b51`）；发版时以本地这份 A2 构建替换即可。

- 注（2026-11-29 后续）：用户随后改定 A4 为最终图标，A2 本地构建未发版即被取代，定稿图标随 v1.0.3 发布（见 BUILD_REPORT_1.0.3.md）。

## 产物（本地 A2 定稿构建）
- APK：`MyPictures-1.0.2.apk`（项目根目录，已覆盖为 A2 构建）
- 大小：5,565,483 字节（约 5.3 MB）
- SHA-256：`519e8226c34b439180eba02b48bc4f223219c1ecda70c3cfe3f0b8ae2fb09a3f`
- 包名 / 版本：`com.dannycom888.mypictures`，versionName 1.0.2 / versionCode 3
- minSdk 26 / targetSdk 36 / compileSdk 36（与 v1.0.1 相同）
- 签名：共享 keystore（与 v1.0.0 / v1.0.1 同一把），证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`，apksigner 验证通过

## 本版改动：只换图标（定稿 A2），其他一概不动
- 与 v1.0.1 的 diff 只有两类：**图标资源**（master + 自适应前景 + 五档 legacy + round）与**版本号**（versionCode 2→3、versionName 1.0.1→1.0.2）。功能代码零改动。
- 图标定稿过程：A（黑线再细）/ B（深藏青）两候选中用户先挑定 A；随后又补「白色发光再多些」，A2 发光加强版出对比图后用户点定「用 A2 定稿」。本构建装入的就是 **A2 定稿版**（细黑线 + 加强白色发光晕）。
- master：`icon/mypictures-icon-1024.png` 已更新为 A2，与 `icon/mypictures-icon-A2-glow.png` md5 一致：`d29161e7ea9fcebff9ca3a1f49ff500d`（117,287 字节）。（A 原版为 md5 `429a31bd260283ebb7f35b8b6207294c`，文件 `icon/mypictures-icon-A-thinblack.png` 仍保留。）
- 生成方式与 v1.0.1 完全相同（脚本 `icon/make_launcher_icons.py`，打包前现读 master 生成）：自适应图标 = 白底 + 前景（master 缩至约 78%）居中防裁切；legacy 五档密度（48/72/96/144/192）+ round 版齐备。

## 图标核查结论
- 渲染核查图 `icon/icon-render-check.png` 已按 A2 更新并目检：方形遮罩 / 圆形遮罩下花瓣与 M 完整不被切，M 居中；96px、48px 下花瓣与 M 仍可辨认；与 A2 原图比对，M 周围白色发光明显比 A 原版更强更扩（晕染进花瓣中心区），细黑线、彩条、圆角一致，确认装入的是 A2 而非 A 原版。
- APK 内实物复核：从最终 APK 解出的 xxxhdpi 启动图标与 A2 生成的图标资源**逐像素一致**，确认打包无误。

## 权限清单（aapt 实测，与 v1.0.1 完全一致、零改动）
`READ_MEDIA_IMAGES`、`READ_MEDIA_VIDEO`（低版本 `READ_EXTERNAL_STORAGE` maxSdk 32）、`ACCESS_WIFI_STATE`、`CHANGE_WIFI_MULTICAST_STATE`，及 Cast 框架合并的 `INTERNET`、`ACCESS_NETWORK_STATE`、`FOREGROUND_SERVICE` 与 `com.dannycom888.mypictures.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。

## 测试
- 单元测试 **19 个，失败+错误 0**（与 v1.0.1 相同的一套；本版未改任何功能代码）。
- 构建：`testDebugUnitTest` + `assembleRelease` 均成功。

## 真机待验点
- 桌面实际观感：A2 加强发光在方形/圆形遮罩下是否过亮、M 辨识度（渲染图已核，真机再确认一眼即可）。
