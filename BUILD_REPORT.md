# My Pictures v1.0.0 构建报告

构建日期：2026-11-29（America/New_York）

## 产物
- APK：`MyPictures-1.0.0.apk`（项目根目录）
- 大小：5,544,802 字节（约 5.3 MB）
- SHA-256：`169a4c21fea1a9a317effd4ffe24bc00adeefac236dc8dc51e6bd4cb5f7deceb`
- 包名 / 版本：`com.dannycom888.mypictures`，versionName 1.0.0 / versionCode 1
- minSdk 26 / targetSdk 36 / compileSdk 36；AGP 9.4.0、Kotlin 2.2.20、Gradle 9.6.0（与 My Notepad 同工具链）
- 签名：共享 keystore（与 MyLRC Auto / MySing / My Notepad 同一把），证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`，apksigner 验证通过

## 权限清单（aapt 实测最终 APK）
App 自身声明：
- `READ_MEDIA_IMAGES`、`READ_MEDIA_VIDEO`（低版本 `READ_EXTERNAL_STORAGE` maxSdk 32）— 唯一的媒体读取权限
- `ACCESS_WIFI_STATE`、`CHANGE_WIFI_MULTICAST_STATE` — 局域网投屏用

**库合并进来的权限（须向用户交代）**：Google Cast 框架（play-services-cast-framework / mediarouter）通过 manifest 合并带入 `INTERNET`、`ACCESS_NETWORK_STATE`、`FOREGROUND_SERVICE`。说明：Cast 协议本身要求 INTERNET 权限声明（设备发现与接收端通信走局域网），App 自身代码不做任何外网访问——不请求任何 http/https 外网地址，唯一的网络通信是与同一 WiFi 下电视的局域网投屏（本地 HTTP 服务只绑局域网、只供当前查看的那一个文件）。无法在不放弃 Cast 的前提下去掉这三个合并权限（强行用 tools:node="remove" 会破坏 Cast 发现/会话）。

## 测试
- 单元测试 12 个，失败+错误 0（`LibraryTest`：分组含视频计数、按名称/日期排序升降序、手动隐藏过滤、.nomedia 默认隐藏、收藏标记增删与不可变性、收藏过滤）
- 构建：`testDebugUnitTest` + `assembleRelease` 均成功；lintVitalRelease 通过

## 硬规矩自证（grep 源码 app/src/main）
- 删除：`grep -rn "contentResolver.delete | .delete() | ACTION_DELETE | MediaStore 删除"` → **无命中**。App 内没有任何删除入口和代码路径；唯一的“清”是设置→缓存里清 Glide 缩略图缓存（仅 app cache 目录）。
- 编辑：`grep -rn "ACTION_EDIT"` → **无命中**。看图页底部只有 收藏/分享/更多，无编辑按钮、不调外部编辑器。
- 不改原图：收藏、隐藏均为 SharedPreferences 内部标记（按 uri / 文件夹 key），不写、不改名、不移动任何文件。旋转/缩放只是 ZoomImageView 的矩阵姿态，不落盘。

## 功能实现说明
- **相册页**：MediaStore 图片+视频各一次索引查询后合并（不逐文件扫），按文件夹分组；每行封面（最新一张）+名称+张数（视频计入）+路径+最近日期；首页支持列表/网格模式切换；长按相册隐藏/取消隐藏；右上角菜单：模式、排序、添加（SAF 选根目录，持久化读权限，递归纳入该目录下文件夹，覆盖 SD 卡 Picture 目录场景）、显示隐藏项、设置；顶部固定「收藏」入口。
- **视频纳入方式**：查询 `MediaStore.Video` 集合，`PhotoItem.isVideo` 标记并带 `DURATION`；网格缩略图用 Glide 取视频帧，右下角「▶ 时长」角标（SAF 来源无时长元数据时显示「▶ 视频」）；相册计数与封面都计入视频。
- **看图页**：ViewPager2 左右滑；照片页 = 自研 ZoomImageView（ScaleGestureDetector 捏合缩放 1–5x + 双指旋转 + 双击放大/复位）；视频页 = VideoView + MediaController（播放/暂停/进度/全屏按钮），切页自动暂停其他页、当前页自动播放；视频页不做旋转手势。顶部文件名+第几/共几张+Cast 按钮，底部 收藏（心形切换）/分享（系统分享）/更多。
- **双指旋转实现与复位规则**：两指触点连线角度增量（处理 ±180° 跨界）绕双指中心点 `postRotate` 到手势矩阵，并跟随中心点平移；旋转与缩放同属手势矩阵。冲突处理：`scale>1` 或 `|旋转角|>0.5°` 时 `requestDisallowInterceptTouchEvent(true)`，ViewPager2 不抢手势、拖动为平移查看；回到未放大未旋转状态才允许手势翻页。复位规则：双击（已变换状态下）调 `resetZoom()` 同时清缩放与旋转角；翻页后新页绑定时 `resetZoom()`；退出看图页即销毁，无状态保留。旋转绝不写回文件。
- **打印实现**：看图页「更多 → 打印」（仅照片，视频不显示此项），走系统 PrintManager + 自定义 PrintDocumentAdapter（参考 My Notepad v1.0.7 的 PrintManager 路线）：Glide 后台加载原图位图，写入 PDF 页时按 fit 等比缩放居中，整图在一页内、绝不裁切截断；可
...[truncated 2085 chars]