# My Pictures v1.0.5 构建报告

构建日期：2026-11-29（America/New_York）

## 产物
- APK：`MyPictures-1.0.5.apk`（项目根目录）
- 大小：5,614,505 字节（约 5.4 MB）
- SHA-256：`e595c573e0137241ab991d1e706d9918ddb7baee873bf20243633a14a60d426e`
- 包名 / 版本：`com.dannycom888.mypictures`，versionName 1.0.5 / versionCode 6
- minSdk 26 / targetSdk 36 / compileSdk 36（与 v1.0.4 相同）
- 签名：共享 keystore（与 v1.0.0–v1.0.4 同一把），证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`，apksigner 验证通过
- 权限清单（aapt 实测）：与 v1.0.4 **逐项完全一致、零变化**（diff 无差异）

## 本版内容：中英切换（只做这一件事）

### 入口与机制
- 首页右上 ⋮ 菜单新增一项「语言 / Language」（`menuLanguage`，位于「包含文件夹」与「显示隐藏项」之间），点开单选对话框：**中文 / English**，当前语言预勾选。
- 切换走 Android 标准 per-app locale：`AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("zh" / "en"))`，选完整个 App 立即重建界面生效。
- 持久化：AppCompat 自带存储；AndroidManifest 按官方要求加了 `AppLocalesMetadataHolderService`（`autoStoreLocales=true`、`enabled=false`、`exported=false`），保证 Android 13 以下也持久化、重启不重置。
- 默认中文：从未选过语言时（application locales 为空），MainActivity 首次启动即设定为中文，保证默认就是中文而不是跟随系统。

### 字符串抽取范围（全量，一处不漏）
- 新增/扩充 `res/values/strings.xml`（中文默认）与 `res/values-en/strings.xml`（英文），两边键集逐一对齐：**101 个键**（含 2 个 string-array：排序选项、添加文件夹选项）。
- 覆盖：首页（引导卡、加载字、空提示、SAF 补扫提示、相册张数格式、隐藏/取消隐藏菜单、排序对话框）、相册页（标题+计数、列数对话框、照片排序、视频角标）、看图页（分享/更多、详情/设为壁纸/打印/从此张开始幻灯片、详情弹窗六项标签、投屏三条 Toast、壁纸失败提示）、幻灯片（经相册页菜单进入，无独立文案）、文件夹清单页（包含/排除标题与说明、添加/移除按钮与确认弹窗、全部 Toast、选择对话框）、设置页（七个分组标题与全部条目/说明/对话框/Toast：常规、浏览、查看、安全、幻灯片、缓存、关于含微信行）、两份菜单 XML（main_menu / album_menu）、打印失败回调文案。
- 布局 XML 的 `android:text` 与菜单 `android:title` 硬编码全部改走 `@string`；Kotlin 里原先靠比较中文标题分发的看图页「更多」弹窗改成按 item id 分发（标题本地化后不再靠文字匹配）。
- `Format.dateTime` 的「未知」改为由调用方传入本地化文案；日期格式化改用当前默认 Locale（数字格式两语一致）。
- grep 自证：`app/src/main` 下除 `values/`、`values-en/` 的 strings.xml 外，Kotlin 与布局/菜单 XML 中已无界面中文残留——剩余中文仅出现在注释（KDoc/XML 注释，按约定不算）与示例路径注释中。

### 不翻译的内容
- 文件夹名、照片/视频文件名、路径为用户内容，保持原样；App 名 "My Pictures" 不变。

### 未动的部分
- 功能逻辑、扫描/去重/分段加载、收藏（v1.0.4 已撤除，未恢复）、权限：全部与 v1.0.4 一致；`app/build.gradle.kts` 仅 versionCode 5→6、versionName 1.0.4→1.0.5。

## 测试
- 单元测试：**22 个，0 失败，0 错误**（testDebugUnitTest 结果 XML 汇总，与 v1.0.4 同一套，本版无增删）。
- 构建：`testDebugUnitTest` + `assembleRelease` 均成功。
- 入包核对：aapt badging 显示 APK 含 `en` 系 locale；`aapt dump --values resources` 可检出英文译文（如 "Slideshow from here"、"Casting to TV: %1$s"），确认 values-en 已编译入包。

## 真机待验
- ⋮ 菜单 →「语言 / Language」→ English：全 App 立即变英文；杀掉重开仍是英文；切回中文同理。
- 首次安装（从未选过语言）默认显示中文。
