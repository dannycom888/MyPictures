# My Pictures v1.0.2 构建报告

构建日期：2026-11-29（America/New_York）

## 产物
- APK：`MyPictures-1.0.2.apk`（项目根目录）
- 大小：5,556,176 字节（约 5.3 MB；v1.0.1 为 5,557,316 字节）
- SHA-256：`46889919ab9d500ff5085a493b8c460fdbf4a475ca134ed2674eef97786b0b51`
- 包名 / 版本：`com.dannycom888.mypictures`，versionName 1.0.2 / versionCode 3
- minSdk 26 / targetSdk 36 / compileSdk 36（与 v1.0.1 相同）
- 签名：共享 keystore（与 v1.0.0 / v1.0.1 同一把），证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`，apksigner 验证通过

## 本版改动：只换图标（定稿 A 版），其他一概不动
- 与 v1.0.1 的 diff 只有两类：**图标资源**（master + 自适应前景 + 五档 legacy + round）与**版本号**（versionCode 2→3、versionName 1.0.1→1.0.2）。功能代码零改动，`git status` 已逐项核对。
- 图标定稿：用户在 A（黑线再细）/ B（深藏青）两候选中挑定 **A 版**。`icon/mypictures-icon-A-thinblack.png` 已覆盖为 master `icon/mypictures-icon-1024.png`，覆盖后两文件 md5 一致：`429a31bd260283ebb7f35b8b6207294c`（104,060 字节）。
- 生成方式与 v1.0.1 完全相同（脚本 `icon/make_launcher_icons.py`，打包前现读 master 生成）：自适应图标 = 白底 + 前景（master 缩至约 78%）居中防裁切；legacy 五档密度（48/72/96/144/192）+ round 版齐备。
- **发光说明**：本版装入的是 **A 版原发光**。发光加强版（A2）正在并行制作、尚未定稿；待用户看对比挑定后，另发 v1.0.3 只换图标。

## 图标核查结论
- 渲染核查图 `icon/icon-render-check.png` 已更新并目检：方形遮罩 / 圆形遮罩下花瓣与 M 完整不被切，M 居中；96px、48px 下花瓣与 M 仍可辨认。
- 与 A 原图比对：装入的确是 A 的细黑线版——M 轮廓与条间分隔线明显比 v4 版（v1.0.1 所装）细，彩条、圆角、白色发光晕与 A 原图一致。
- APK 内实物复核：从最终 APK 解出的 xxxhdpi 启动图标与新生成的图标资源**逐像素一致**，确认打包无误。

## 权限清单（aapt 实测最终 APK）
与 v1.0.1 **完全一致、零改动**：`READ_MEDIA_IMAGES`、`READ_MEDIA_VIDEO`（低版本 `READ_EXTERNAL_STORAGE` maxSdk 32）、`ACCESS_WIFI_STATE`、`CHANGE_WIFI_MULTICAST_STATE`，及 Cast 框架合并的 `INTERNET`、`ACCESS_NETWORK_STATE`、`FOREGROUND_SERVICE` 与 `com.dannycom888.mypictures.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。

## 测试
- 单元测试 **19 个，失败+错误 0**（与 v1.0.1 相同的一套：分组/排序/隐藏/收藏 12 个 + ScanFilter 7 个；本版未改任何功能代码）。
- 构建：`testDebugUnitTest` + `assembleRelease` 均成功。

## 真机待验点
- 桌面实际观感：A 版细黑线 M 在方形/圆形遮罩下的辨识度（48px 渲染图已可辨，真机再确认一眼即可）。
