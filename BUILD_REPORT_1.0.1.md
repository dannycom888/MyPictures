# My Pictures v1.0.1 构建报告

构建日期：2026-11-29（America/New_York）

## 产物
- APK：`MyPictures-1.0.1.apk`（项目根目录）
- 大小：5,557,316 字节（约 5.3 MB；v1.0.0 为 5,544,802 字节）
- SHA-256：`74c6fc3e3bf6d92722a783e95bb90e560b618c04384368dcb72af028854209c3`
- 包名 / 版本：`com.dannycom888.mypictures`，versionName 1.0.1 / versionCode 2
- minSdk 26 / targetSdk 36 / compileSdk 36（与 v1.0.0 相同）
- 签名：共享 keystore（与 v1.0.0 同一把），证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`，apksigner 验证通过

## 权限清单（aapt 实测最终 APK）与 v1.0.0 对比
**无任何变化，无新增权限。** 两版完全一致：
- App 自身：`READ_MEDIA_IMAGES`、`READ_MEDIA_VIDEO`（低版本 `READ_EXTERNAL_STORAGE` maxSdk 32）、`ACCESS_WIFI_STATE`、`CHANGE_WIFI_MULTICAST_STATE`
- Cast 框架合并（v1.0.0 已交代）：`INTERNET`、`ACCESS_NETWORK_STATE`、`FOREGROUND_SERVICE`，及 `com.dannycom888.mypictures.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`
- 本版的包含/排除文件夹、SAF 选择器、引导卡都复用已有机制（MediaStore 查询 + SAF 持久化读授权），不需要新权限。

## 本版改动 1：换图标（栅格彩条 M）
- 启动图标换成新版 master `icon/mypictures-icon-1024.png`：白圆角 + 花瓣风车 + 中心横条彩虹栅格 M（彩条 → 黑细线 → 白色发光晕，M 的角已圆润化，即图标 v4 版）。
- 生成方式与 v1.0.0 相同（脚本 `icon/make_launcher_icons.py`，打包时刻现读 master 文件生成）：自适应图标 = 白底 + 前景（master 缩至约 78%）居中防裁切；legacy 五档密度（48/72/96/144/192）+ round 版齐备。
- 打包时 master 的 md5 为 `2f4890a96127c7600c16ad897e2ab47f`（104,514 字节，2026-11-29 15:26 UTC 落盘的 v4 圆角版），构建期间未再变更。
- 渲染核查图：`icon/icon-render-check.png`（与 v1.0.0 同版式：方形遮罩 / 圆形遮罩 / 96px / 48px 四种渲染）——已目检：圆形遮罩下花瓣与 M 完整不被切，M 居中，96px、48px 下仍可辨认。
- **待定事项**：M 线条还有两个候选（A 黑线减细 / B 线条换深藏青）在等用户挑定，本版装入的是 **v4 圆角版**图标；用户挑定后另发换图标小版即可，不影响功能。

## 本版改动 2：包含文件夹 / 排除文件夹（照 QuickPic「浏览」设置）
- 入口：设置 → 浏览 分组最上方两项，文案照 QuickPic——「包含文件夹 / 指定需要扫描的文件夹，否则扫描整个存储设备」「排除文件夹 / 指定不需要扫描的文件夹以加快速度」。首页右上角菜单原「添加」项也改为直达包含文件夹清单页（标题「包含文件夹（选择扫描范围）」），全 App 只有一套逻辑。
- 清单页（新增 `FolderListActivity`）：可添加多个文件夹、逐条移除（移除前有确认框，写明只是改 App 扫描设置、不动文件）。添加有两条路：
  1. 从已扫描的相册中选择（列出全机已扫描到的文件夹路径，取自未过滤快照，范围外的也能选）；
  2. 用系统文件夹选择器选择（SAF，持久化读授权）——SD 卡场景走这条：选 `1DAF-71C4/Picture` 即只扫该目录。
- 扫描逻辑（`PhotoCache.ensureLoaded` + 纯逻辑 `ScanFilter`）：MediaStore 索引与包含清单中 SAF 目录树的扫描结果先合并去重（按媒体 id），再按文件夹路径过滤——包含清单非空时只保留所选文件夹及其子文件夹内的媒体；排除清单（及其子文件夹）在任何情况下都跳过，排除优先于包含。包含清单为空 = 维持 v1.0.0 的全机扫描。v1.0.0 的单个 SAF 根目录会自动迁移进包含清单。
- **先选择文件夹**：首次启动且包含清单为空时，相册页顶部出引导卡「先选择要扫描的文件夹」，按钮直达包含文件夹清单页；在清单页选完返回即按新范围重扫。引导卡可关（「关闭（扫描全部）」），关掉后按全机扫描且不再反复弹（持久化标记）。

## 测试
- 单元测试 **19 个，失败+错误 0**：原 12 个（分组/排序/隐藏/收藏）+ 新增 7 个 `ScanFilter` 测试（路径归一化、isUnder 精确匹配与子路径、兄弟前缀与父路径的误判防护、包含为空=全机、包含限制范围、排除跳过文件夹及子文件夹、排除优先于包含）。
- 构建：`testDebugUnitTest` + `assembleRelease` 均成功。

## 硬规矩自证（grep 源码 app/src/main）
- 删除：`contentResolver.delete | .delete() | ACTION_DELETE` → **无命中**。清单页的「移除」只改 SharedPreferences 配置，不删任何文件；全 App 唯一的“清”仍是设置里清 Glide 缩略图缓存（仅 app cache）。
- 编辑：`ACTION_EDIT` → **无命中**，与 v1.0.0 一致。
- 不改原图：包含/排除清单、引导卡标记均为 App 内部配置（SharedPreferences），不写、不改名、不移动任何照片文件。

## 真机待验点
- 首次启动引导卡出现 → 选 SD 卡 Picture 文件夹 → 只剩该目录相册、成册速度；
- 设置 → 浏览 → 排除一个文件夹后该相册消失，移除排除条目后恢复；
- v1.0.0 已装机升级到 1.0.1 后，原单个 SAF 根目录迁移为包含清单、相册范围符合预期；
- 新图标在桌面（方形/圆形遮罩）下的实际观感。
