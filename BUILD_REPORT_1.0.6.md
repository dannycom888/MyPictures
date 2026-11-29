# My Pictures v1.0.6 构建报告

- 版本：versionName 1.0.6 / versionCode 7（v1.0.5 为 6）
- APK：`MyPictures-1.0.6.apk`，5,619,006 字节，SHA-256 `99afa1c5078692bb215108c55a5ab9de169388a4a830ca372b9f116428c585c7`
- 签名：共享 keystore，证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`（apksigner 通过）
- 权限：aapt 与 v1.0.5 逐项 diff 无差异，零变化；AndroidManifest 零改动
- 测试：25 个单元测试，0 失败 0 错误（旧 22 + 新增 EffectiveDateTest 3 个）

## 本版三项改动（用户对照 QuickPic 截图提出）

### 1. 相册行显示日期+时间，且每个相册都有日期
- 根因：部分相册照片在 MediaStore 中 DATE_TAKEN = 0（复制/下载来的照片），
  相册 latestDate 为 0，行副行只剩「N 张 ·」。
- `MediaLoader.queryCollection` 查询加取 DATE_MODIFIED（秒→毫秒换算在调用处）；
  条目日期 = `Library.effectiveDateMillis(taken, modified)`：taken>0 用 taken，
  否则用 modified，都为 0 得 0。兜底后的值仍写入 `dateTakenMillis` 字段，
  相册 latestDate、封面选取、相册内排序等下游口径自动统一。SAF 条目本就用
  lastModified，未动。
- 相册行副行改为「N 张 · 日期 时间」，`Format.dateTimeShort` 用
  `DateFormat.getDateTimeInstance(MEDIUM, SHORT)` 本地化输出（已实测）：
  中文「2026年8月23日 下午7:12」、英文 "Aug 23, 2026, 7:12 PM"。
  日期为 0 的极端情况改走新增字符串 `album_meta_count_only`（「%d 张」/
  "%d items"），不再留悬空的「·」。

### 2. 相册行之间加分隔线
- 首页列表模式加 `DividerItemDecoration`，drawable 为新增
  `res/drawable/divider_hairline.xml`（1dp、#DDDDDD 浅灰，QuickPic 式 hairline，
  满宽）；网格模式不加（切到网格时移除、切回列表时恢复，`applyHomeMode` 管理）。

### 3. 图标花瓣颜色更鲜艳
- 管线：`icon/make_icon_v9_vivid.py`（在 A4 管线 v8 基础上只改花瓣基础色）。
  8 片花瓣基础色做 HSV 饱和度提升：S' = S + (1−S)×0.6、上限 0.96，色相与
  明度不变；花瓣透明度/重叠、M 的一切（7 条彩条、1.35px 细黑线、5.5px 白线
  栅格、A2 加强发光）全部未动。
- 饱和度改前 → 改后（HSV S）：橙 0.87→0.95、黄 0.88→0.95、绿 0.86→0.95、
  青 0.89→0.96、蓝 0.67→0.86、紫 0.46→0.79、粉 0.51→0.81、红 0.67→0.87。
  原先最淡的紫/粉/蓝提升最大，整体向原图浓而正的彩虹靠拢，未到荧光感。
- 新 master：`icon/mypictures-icon-1024.png`（md5 `bec8fd10e9eb4c5e6118196be9b01e36`，
  副本存 `mypictures-icon-A5-vivid.png`）；`icon/icon-render-check.png` 已更新并目检；
  对比图 `icon/icon-compare9.png`（原图 QuickPic / 旧 A4 / 新版）。
- 入包核对：从最终 APK 解出的 xxxhdpi legacy 图标与新 master 生成资源逐像素
  一致（maxdiff 0）；round 图标与自适应前景仅 aapt 重编码级微差
  （mean 0.005 / 0.014，与历史版本同级），确认装入的是新版鲜艳花瓣。

## 与 v1.0.5 的 diff 概要
MediaLoader.kt（+DATE_MODIFIED 与兜底）、Library.kt（+effectiveDateMillis）、
Format.kt（+dateTimeShort）、MainActivity.kt（相册行日期时间 + 列表分隔线）、
strings.xml / values-en（+album_meta_count_only）、新增 divider_hairline.xml、
图标资源全套（master + 五档 legacy/round + 自适应前景）、版本号。
其余功能、扫描/去重/分段加载、中英切换均未动。

## 真机待验
- 餐馆/青葱岁月/油漆等相册行出现日期+时间（取文件修改时间），其余相册显示
  拍摄日期+时间；英文界面下为 "Aug 23, 2026, 10:32 PM" 形式。
- 列表模式行间有浅灰分隔线，网格模式无线。
- 桌面图标花瓣比 v1.0.5 浓艳。
