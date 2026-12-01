# My Pictures v1.0.9 构建报告

- 版本：versionName 1.0.9 / versionCode 10（v1.0.8 为 9）
- APK：`MyPictures-1.0.9.apk`，5,632,652 字节，SHA-256 `8107d488e765962a14b9d113a830148507643b72e0ff73566dd1bbada89aa710`
- 签名：共享 keystore，证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`（apksigner 通过，与 v1.0.8 同一证书）
- 权限：aapt 与 v1.0.8 逐项 diff 无差异，零新增；AndroidManifest 零改动
- 测试：54 个单元测试，0 失败 0 错误（旧 47 + 新增 ReflectionTest 7 个）
- Release：https://github.com/dannycom888/MyPictures/releases/tag/v1.0.9

## 本版内容：纯视觉改造（用户定稿样图 design/mock-crystal-v7.png + mock-crystal-v5-grid.png），无新功能、无行为逻辑变化

实现路线：自定义 View + Canvas 绘制。水晶照片与倒影、玻璃字块都在 bitmap/文本变更时
渲染一次并缓存，滚动时只 drawBitmap，不在滚动中重算大位图。

### 玻璃信息条（MainActivity + AlbumActivity，代码逐页安装，不动主题，设置页原样）
- `GlassBar` + `GlassBarDrawable`：条身纵向渐变 (104,122,134)→(66,86,100)→(44,60,72)
  alpha 246；上层白色高光 alpha 85 在顶部 55% 内淡出；下沿 2px 白色亮边 alpha 170；
  ActionBar elevation 6dp 出条下阴影。
- 标题换 `GlassTextView`（AppCompat 自定义 View）：白色玻璃字——渐变面
  (255,255,255)→(216,230,238)→(165,186,199)、侧面 (58,74,86) 向下挤出、顶部白 rim、
  高光 sheen、柔和阴影；多遍重绘 TextView 自身 Layout，省略号行为不变。
  首页标题仍 app_name，相册页仍「相册名（张数）」，改标题处同步写该 View。
- 相册页返回箭头换矢量白色 chevron `ic_glass_back.xml`；⋮ 溢出按钮与菜单不变。

### 相册列表行（item_album_list）
- 封面 `CrystalPhotoView`（84dp）：圆角 6dp、水晶高光（白 alpha 105，62% 内淡出）、
  白色亮边 alpha 220、底部约 3dp 灰蓝 (158,168,178) 厚度边、柔和投影（shadowLayer）。
  倒影：正下方间隔 6dp，翻转镜像，带高 = 封面 55%，alpha 130→0 线性淡出。
- 文字 `GlassAlbumTextView`：与封面同高（84dp）的玻璃字块——名在顶、路径在 40%、
  张数·日期在底；名字玫红玻璃（面 (255,205,228)→(244,110,165)→(199,32,96)，
  **侧面金色 (178,124,24) alpha 150**，用户 5 色对比点定），路径/日期烟灰玻璃
  （面 (214,220,226)→(146,154,163)→(104,112,121)，侧面 (110,118,126)）。
  文字倒影与封面倒影同一起始线、同带高，alpha 105→0。
- 行间分隔线沿用原 DividerItemDecoration（落在倒影带下方）；页面背景换样图的
  纵向浅渐变 (255,255,255)→(237,241,247)（首页与相册页 RecyclerView）。
- 适配器改 Glide `asBitmap()` + CustomTarget(300×300) 喂 CrystalPhotoView，
  onViewRecycled 时 clear；点击/长按隐藏行为不变。

### 首页网格模式（item_album_grid，用户追加「网格模式也一样」）
- 新 `CrystalAlbumCellView`：封面（110dp，水晶面同配方）+ 玫红玻璃名（金侧面）+
  烟灰玻璃张数行渲染成一整块内容位图，再把**整格（封面+文字）作一个整体**翻转
  镜像、淡出（带高 = 内容高 38%，alpha 125→0）放在格子正下方——文字与封面倒影
  天然同一地面线。View 自测高度（内容 + 3dp 间隔 + 倒影带）。点击/长按不变。
- 格子文字字号沿用原网格的 13sp（名）/ 11sp（张数行），玻璃配方与列表一致。

### 相册内网格页（item_photo / AlbumActivity）
- 每格 `CrystalPhotoView`（照片 120dp）：水晶面同配方，倒影带高 38%、alpha 125→0、
  间隔 3dp。视频时长角标仍在照片本体右下角（marginBottom 49dp 避开间隔+倒影），
  倒影里不重复角标。列数设置、排序、点开看图行为不变。

### 纯逻辑抽出与测试
- `model/Reflection.kt`：倒影带高（fraction 圆整/钳制）、alpha 线性衰减、总高计算，
  无 Android 依赖；新增 ReflectionTest 7 个（带高取整、alpha 起点/中点/终点/单调、
  空带、总高求和）。

## 已知与样图的偏差（如实记录）
- 玻璃字阴影：样图是高斯模糊的独立阴影拷贝；实现用 Paint.setShadowLayer 近似，
  观感接近但边缘略硬。
- 列表行三行间距：样图路径行在块高 40%、日期行底边距底约 7%；实现路径 40%、
  日期行底边贴底（留 2dp），对齐以「与封面底齐」为准。
- 相册名在列表里单行省略号截断（原实现可换行）——固定几何下必须如此，属视觉取舍。
- 玻璃条 ⋮ 按钮沿用系统样式（白色圆点），未做样图里的玻璃圆点造型（功能不变）。
- 首页网格格子文字沿用原字号（13/11sp），玻璃挤出厚度按字号比例缩放，小字下较细。
- 加载中占位：原系统相册图标占位改为浅灰水晶板（带高光与亮边、无倒影），
  Glide 失败时同此占位。
