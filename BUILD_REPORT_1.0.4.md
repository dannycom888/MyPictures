# My Pictures v1.0.4 构建报告

构建日期：2026-11-29（America/New_York）

## 产物
- APK：`MyPictures-1.0.4.apk`（项目根目录）
- 大小：5,567,790 字节（约 5.3 MB）
- SHA-256：`15dd636c205024bd5db825951e7db5cf0bc62d50b9f75be825d5b47171ff35a0`
- 包名 / 版本：`com.dannycom888.mypictures`，versionName 1.0.4 / versionCode 5
- minSdk 26 / targetSdk 36 / compileSdk 36（与 v1.0.3 相同）
- 签名：共享 keystore（与 v1.0.0–v1.0.3 同一把），证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`，apksigner 验证通过
- 权限清单（aapt 实测）：与 v1.0.3 **逐项完全一致、零变化**；AndroidManifest 本版零改动

## 本版修的两个真机缺陷（+ 一项用户追加）

### 缺陷 1：相册大部分重复两份
**根因**：`PhotoCache.ensureLoaded` 合并 MediaStore 与 SAF 两个来源时按 id 去重，但两边 id 形式永不相等（MediaStore content uri vs SAF document uri），且 SAF 的 folderKey 带 `"saf:"` 前缀、与 MediaStore 的 `RELATIVE_PATH` 口径不同——同一文件夹成两册、同一文件算两遍。两册「最近日期略差」是因为日期来源不同（MediaStore 是 DATE_TAKEN，SAF 只有文件修改时间）。

**改法**：
- SAF 条目的 folderKey/folderPath 统一为纯卷相对路径（去掉 `"saf:"` 前缀，与 MediaStore RELATIVE_PATH 同口径，如 `Picture/26年费城`）。
- 合并去重抽成 model 层纯函数 `Library.mergeSources(ms, saf)`（+ `Library.sameFileKey`）：同一文件判定 = 归一化 folderPath + 文件名 + sizeBytes 三者相等（**日期不参与判定**）；重复时保留 MediaStore 条目（日期/尺寸/时长元数据全），SAF 独有文件保留，重叠选取的 SAF 树之间也互相去重。

### 缺陷 2：打开一直转圈数分钟
**根因**：首页等全量扫描（MediaStore + DocumentFile 递归走 SAF 树）全部完成才显示；DocumentFile 逐文件 IPC 在大 SD 卡上要数分钟，且 PhotoCache 只有内存缓存、每次冷启重走。

**改法**：
- **分段加载**：`ensureLoaded` 先只查 MediaStore（秒级）即置 `loaded` 并让首页显示（同时合并上次的 SAF 落盘缓存，秒补齐）；SAF 随后在后台线程重扫，扫完经 `mergeSources` 合并，数据有变化时通过 `PhotoCache.onSafMerged` 回调让 MainActivity 自动 refresh 一次。扫描代际号（generation）防过期扫描覆盖新范围；FolderListActivity 改作用域后调 `PhotoCache.invalidate()` 触发重扫，其 `ensureLoaded` 调用兼容分段（先拿到 MediaStore 数据可用）。
- **SAF 提速**：遍历弃 DocumentFile，改用 `DocumentsContract.buildChildDocumentsUriUsingTree` + `ContentResolver.query` 按目录批量枚举子文档（只取 documentId/显示名/mime/size/lastModified），递归按目录 mime 判定。
- **落盘缓存**：SAF 扫描结果按 tree uri 哈希存入 App 私有目录 `files/saf_cache/`（JSON，仅元数据）；冷启先用缓存秒补齐、后台再重扫校验，有变化才更新界面。
- **进度字**：首页 loading 改为带字「正在加载相册…」；SAF 补扫阶段不挡界面，只在列表底部小字显示「正在扫描所选文件夹…」。

### 追加：去掉收藏功能（用户 2026-11-29 定：「将上方那个收藏去掉」）
- 首页上方「❤️ 收藏」行撤除，首页从上到下直接是相册列表。
- 收藏的唯一查看入口就是该行，入口去掉后连带撤除：看图页底部「收藏」按钮与标记动作、AlbumActivity 的收藏相册模式（EXTRA_FAVORITES）、`Prefs.favorites`、`Library.toggleFavorite/favoritePhotos`；README 同步更新。
- 旧 SharedPreferences 里的 `favorites` 键就此无人读取（无害残留，不做清理写入）。

## 测试
- 单元测试：**22 个，0 失败，0 错误**。
- 构成变化说明：v1.0.3 的 19 个中删去 3 个收藏测试（toggleFavorite×2、favoritePhotos×1，随功能撤除）；新增 `MergeSourcesTest` 6 个去重测试（双来源同文件只剩 MediaStore 那条且日期不同也判同、SAF 独有保留、同名同夹不同大小两条都在、合并后 groupAlbums 同夹只出一册、重叠 SAF 树不重复、folderPath 尾斜杠仍去重）。其余 16 个旧测试原样保留。

## 与 v1.0.3 的 diff 概要
- `data/MediaLoader.kt`：SAF 枚举重写（DocumentsContract）、新增 `SafDiskCache`、`PhotoCache` 分段加载（MediaStore 先行 + SAF 后台补扫/回调/代际防过期）。
- `model/Library.kt`：新增 `mergeSources/sameFileKey`；删除收藏两函数。
- `data/Prefs.kt`：删除 `favorites`。
- `ui/MainActivity.kt`：删收藏行逻辑；SAF 合并回调刷新 + 底部补扫提示联动。
- `ui/AlbumActivity.kt`：删收藏模式。`ui/ViewerActivity.kt`：删收藏按钮逻辑（该页 Prefs 仅供收藏，一并清理）。
- `ui/FolderListActivity.kt`：改用 `PhotoCache.invalidate()`（一行）。
- 布局：`activity_main.xml` 删收藏行、loading 带字、新增底部 safHint；`activity_viewer.xml` 删收藏按钮。
- `app/build.gradle.kts`：versionCode 4→5、versionName 1.0.3→1.0.4。`.gitignore` 补 `.kotlin/`。AndroidManifest 零改动，权限零变化。

## 只读约束自证
- 全源码 grep：无 `contentResolver.delete` / `ACTION_DELETE` / `ACTION_EDIT` / MediaStore 删除请求等任何用户媒体删除/编辑路径；唯一的 `.delete()` 是 SafDiskCache 写缓存时对 App 私有目录内自家临时文件的清理，与用户照片无关。本版唯一的磁盘写入是 App 沙箱内的扫描结果缓存（元数据 JSON），不写任何用户文件。

## 注意事项（收藏 id 对齐）
- 收藏/隐藏的 key 口径：隐藏相册的 key 是 folderKey，本版 SAF 相册的 folderKey 已由 `"saf:Picture/X"` 统一为 `"Picture/X"`，此前若隐藏过 SAF 来源的相册，该隐藏标记会对不上、相册会重新出现（重新长按隐藏一次即可）。收藏功能已整项撤除，其 id 对齐问题随之消失；且经确认用户当前收藏数为 0，无数据迁移负担。

## 发布
- GitHub Release v1.0.4：https://github.com/dannycom888/MyPictures/releases/tag/v1.0.4 （附 MyPictures-1.0.4.apk，资产大小与 digest 发布后核对与本地一致）
