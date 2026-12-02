# My Pictures v1.0.14 构建报告（新增「保存到网盘」：单张 + 整册导出）

- 版本：versionName 1.0.14 / versionCode 15（v1.0.13 为 14）
- APK：`MyPictures-1.0.14.apk`，5,644,451 字节，SHA-256 `437910f90a0ef5c4f4bccf0f93495b13592d23453d51f39d47cd82a4a5893236`
- 签名：共享 keystore，证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`（apksigner 通过，与 v1.0.13 同一证书）
- 权限：aapt 与 v1.0.13 逐项 diff 无差异，**零新增**（SAF intent 本来就不需要权限；未申请 INTERNET，App 内不做任何账号登录）
- 测试：62 个单元测试，0 失败 0 错误（既有 54 个全过 + 新增 `ExportLogicTest` 8 个）
- Release：https://github.com/dannycom888/MyPictures/releases/tag/v1.0.14

## 功能一：看图页存当前一张

- 入口：看图页「更多」菜单新增「保存到网盘」，紧挨「打印」之后（照片、视频都有此项；打印仍为照片专属，位置不变）。
- 实现路径（`ViewerActivity.launchCloudSave` / `saveToCloud`）：点菜单 → 以文件真实 MIME + 原文件名发 `ACTION_CREATE_DOCUMENT` → 用户在系统选择器里选保存位置（Google Drive 等网盘或本地目录）→ 后台线程经 ContentResolver 开流，把源文件字节原样复制到目标 Uri（源 id 走既有的 MediaStore content uri / SAF document uri 解析，无需任何转换）。原图只读、不动。
- 完成 Toast「已保存到网盘」，失败 Toast「保存失败」；用户在选择器里取消则静默无动作。

## 功能二：整册导出

- 入口两处、同一 routine（`AlbumExportHelper` + `AlbumExporter`）：①相册页 ⋮ 菜单「导出到网盘」；②首页相册长按菜单「导出到网盘」（与「隐藏/取消隐藏」并列）。
- 实现路径：点入口 → `ACTION_OPEN_DOCUMENT_TREE` 选目标文件夹 → 在其中建与相册同名的子文件夹（已存在则复用；同名的是普通文件则整册计失败）→ 后台线程按显示顺序逐个复制全册（含视频），原文件名不变。
- 同名跳过：目标子文件夹里已有同名文件 → **跳过不覆盖**（判定为纯逻辑 `ExportLogic.decide`，精确匹配）；每成功复制一个，其文件名即加入既有集合，本册内重名的后续项也会被跳过，不会覆盖刚复制好的那份。
- 进度与取消：进度对话框显示「已完成数 / 总数」+ 进度条，可取消（按钮或返回键）；取消在文件之间立即停、单个大文件在分块复制中也会中止，已完整复制的保留；被中止/失败留下的半成品文件会被删掉，下次导出会重试而不是误判为已存在。
- 结束汇总：完成后（正常结束或取消后）弹汇总对话框「成功 X 个，跳过 Y 个，失败 Z 个」。
- 生命周期：Activity 销毁时经 `AlbumExportHelper.onDestroy()` 取消复制并撤掉对话框，后台线程不会再碰已销毁的界面。

## 代码结构

- `model/ExportLogic.kt`（新）：纯逻辑——同名判定 `decide()` + 计数 `Tally`，无 Android 依赖，单测覆盖（`ExportLogicTest` 8 个：缺名复制、空目标复制、同名跳过、精确匹配（大小写/尾随空格视为不同文件）、计数归零/累加/done 求和）。
- `export/AlbumExporter.kt`（新）：`ByteCopy` 分块流复制（单张保存与整册导出共用）+ `AlbumExporter` 导出引擎（DocumentFile 建夹/查同名/逐个复制/协作式取消）。
- `ui/AlbumExportHelper.kt`（新）：每 Activity 一份的胶水——暂存待导出相册、接树选择结果、进度/汇总对话框、销毁收尾。两个入口的 Activity 只负责注册各自的树选择 launcher 并转发结果。
- 改动既有文件：`ViewerActivity.kt`（菜单项 + CREATE_DOCUMENT 启动 + 后台复制 + Toast）、`AlbumActivity.kt`（菜单处理 + launcher + onDestroy 收尾）、`MainActivity.kt`（长按菜单加项并按 id 分发 + launcher + onDestroy 收尾）、`res/menu/album_menu.xml`（加一项）、`res/values/strings.xml` 与 `res/values-en/strings.xml`（各加 7 个键，键集合 diff 对齐）、`app/build.gradle.kts`（版本号）。
- 外观面（玻璃条、水晶封面/文字、倒影）一行未动；AndroidManifest 零改动。

## 已知偏差（如实记录）

- 同名判定是**精确匹配**：目标文件夹里若已有仅大小写不同的文件（如 `img_1.jpg` vs `IMG_1.jpg`），会被当作不同文件复制过去；在大小写不敏感的目标（如某些 FAT/exFAT 网盘映射）上，系统可能自动改名或报错，报错的会计入「失败」。
- 整册导出中途被系统杀掉后台线程（如极端省电策略）时没有断点续传：已复制的保留，下次重新导出时靠同名跳过接着补齐。
- 目标子文件夹里已有的同名文件即使内容其实不同（同名不同图）也会被跳过——这是「不覆盖」口径的应有之义，汇总里计入「跳过」供用户核对。
- 云盘自身的上传/同步速度取决于网盘 App 与网络，复制完成只代表字节已交给目标文档提供方。
- 真机验收点（需用户装机确认）：看图页「更多」里「保存到网盘」的位置与存到 Google Drive 的实际结果；两个整册入口的进度/取消/汇总表现；切 English 后新文案显示。
