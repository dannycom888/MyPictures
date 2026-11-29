# My Pictures v1.0.3 构建报告

构建日期：2026-11-29（America/New_York）

## 产物
- APK：`MyPictures-1.0.3.apk`（项目根目录）
- 大小：5,565,532 字节（约 5.3 MB）
- SHA-256：`7e6c92bc24776ec5861dff1d1f65bb752ed238b35d515e7b936582050f48139d`
- 包名 / 版本：`com.dannycom888.mypictures`，versionName 1.0.3 / versionCode 4
- minSdk 26 / targetSdk 36 / compileSdk 36（与 v1.0.2 相同）
- 签名：共享 keystore（与 v1.0.0–v1.0.2 同一把），证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`，apksigner 验证通过

## 本版改动：只换定稿图标（A4），其他一概不动
- 与 v1.0.2 的 diff 只有两类：**图标资源**（master + 自适应前景 + 五档 legacy + round）与**版本号**（versionCode 3→4、versionName 1.0.2→1.0.3）。经 git diff 核对：功能代码（java/kotlin）、AndroidManifest 零改动。
- 图标定稿过程（续 v1.0.2 报告）：A2 定稿后用户又补两轮——「黑线再细，外面还有细白色栅格」（A3 候选）、「白线再大些 / 形成明显栅格」（A4 候选，白线加大到 5.5px），对比图经用户点定「用 A4 定稿」。A2 的本地构建未及发版即被 A4 取代，本版装入的就是 **A4 定稿版**：圆角栅格彩条 M，层次为彩条 → 细黑线（约 1.35px）→ 5.5px 白线（明显栅格）→ A2 加强白色发光晕。
- master 核对：开工先验 md5——`icon/mypictures-icon-1024.png` 与 `icon/mypictures-icon-A4-bigwhite.png` 均为 `b789246ff2e583e386ceb7b84ed01ae1`（118,732 字节），一致才开工。
- 生成方式与 v1.0.1 / v1.0.2 完全相同（脚本 `icon/make_launcher_icons.py`，打包前现读 master 生成）：自适应图标 = 白底 + 前景（master 缩至约 78%）居中防裁切；legacy 五档密度（48/72/96/144/192）+ round 版齐备。

## 图标核查结论
- 渲染核查图 `icon/icon-render-check.png` 已按 A4 更新并目检：方形遮罩 / 圆形遮罩下花瓣与 M 完整不被切，M 居中；大图下 M 的白色栅格分隔清晰可数（明显栅格，与 A4 原图一致）；96px、48px 下花瓣与 M 仍可辨认。
- APK 内实物复核：用 aapt2 从资源表定位条目，从最终 APK 解出 xxxhdpi 启动图标（192×192）与本次 A4 生成资源**逐像素一致（maxdiff 0）**；自适应前景（432×432）与生成资源均值差 0.014、仅 0.65% 像素有 aapt 重编码取整级微差（max 10），实质同一图。确认装入的确是 A4 定稿图标。

## 权限清单（aapt 实测，与 v1.0.2 完全一致、零改动）
`READ_MEDIA_IMAGES`、`READ_MEDIA_VIDEO`（低版本 `READ_EXTERNAL_STORAGE` maxSdk 32）、`ACCESS_WIFI_STATE`、`CHANGE_WIFI_MULTICAST_STATE`，及 Cast 框架合并的 `INTERNET`、`ACCESS_NETWORK_STATE`、`FOREGROUND_SERVICE` 与 `com.dannycom888.mypictures.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。

## 测试
- 单元测试：**19 个，0 失败，0 错误**（testDebugUnitTest 结果 XML 汇总，与 v1.0.1 / v1.0.2 相同的一套）。

## 发布
- GitHub Release v1.0.3：https://github.com/dannycom888/MyPictures/releases/tag/v1.0.3 （附 MyPictures-1.0.3.apk，资产大小与 digest 已核对与本地一致）
