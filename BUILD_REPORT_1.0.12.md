# My Pictures v1.0.12 构建报告

- 版本：versionName 1.0.12 / versionCode 13（v1.0.11 为 12）
- APK：`MyPictures-1.0.12.apk`，5,632,761 字节，SHA-256 `05193dffe02d0e650963c20b7a9c4921f33c414290162bbcca07e29fb577d16d`
- 签名：共享 keystore，证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`（apksigner 通过，与 v1.0.11 同一证书）
- 权限：aapt 与 v1.0.11 逐项 diff 无差异，零新增；AndroidManifest 零改动
- 测试：54 个单元测试，0 失败 0 错误（`ReflectionTest.alphaFadesLinearlyToZero` 按新渐变曲线更新了断言，见下）
- Release：https://github.com/dannycom888/MyPictures/releases/tag/v1.0.12

## 本版内容（定稿样图 design/mock-reflection-inner.png，脚本 make_mock16.py）

改动文件：`model/Reflection.kt`、`ui/ReflectionBitmap.kt`（倒影渐变）、
`ui/GlassAlbumTextView.kt`（GlassText 配方：向内描 + 名字去金墙）、
`ui/CrystalAlbumCellView.kt`（网格名字调用口径）、
`app/build.gradle.kts`（版本号）、`ReflectionTest.kt`（渐变断言更新）。

### 改动一：倒影改 C 方案（全部倒影统一）
实现方式（一句话）：`Reflection` 新增 `FADE_END_FRACTION = 2/3`，共享的
`makeReflectionBitmapFor` 把 DST_IN 渐变的终点从 bandH 改为 bandH×2/3（CLAMP
使超出部分恒为 0），`Reflection.alphaAt` 同步同口径；带高比例（列表 0.55 /
网格与相册页 0.38）与起始 alpha（130/125/105）全部不变，列表文字倒影走同一
函数自动跟随。

### 改动二：相册名描边改向内细描（列表 + 首页网格）
实现方式（一句话）：删掉 v1.0.11 的居中 STROKE 遍，改为在渐变面+高光画完后
用 saveLayer 隔离一层——填字形掩膜、四方向各偏移 ringW 作 DST_OUT 腐蚀
（掩膜−腐蚀掩膜 = 内环），再以近黑 (22,22,26) 重绘字形，只有内环受色；
外轮廓与无描边时完全一致、不外扩。

**最终环宽实际取值**：`NAME_OUTLINE_FRACTION = GRID_OUTLINE_FRACTION = 0.01`
（约字号 1%，列表/网格同口径，按用户「黑线再细」的硬要求取最细一档）；
drawLine 内 `ringW = max(1% × textSize, 1px)`——列表名 20sp、网格名约 13sp
在常见密度下 1%×字号均不足 1px，实际腐蚀量即 1 设备像素的发丝线。

### 紧急修正一：名字去金边（已执行）
用户原话「不要金边，只要淡阴影」：相册名的金色挤出墙（GOLD_WALL）在列表与
首页网格两处全部去掉（drawLine 传 NO_WALL 时挤出深度为 0、阴影贴回字面）。
名字现为：玫红水晶玻璃面（渐变+顶部亮边+高光保留）+ 向内细黑环（上）+
**淡阴影，实际参数与副行同档：alpha 45、setShadowLayer 偏移 = 0.6dp
（shadowLiftDp）+ 0（无墙深）、模糊半径 3×density、阴影色 (40,30,40)**。

### 紧急修正二：黑线再细（已执行）
用户原话「黑线再细」：内环由初稿的列表 2% / 网格 1.5% 再降一档到两边同为
约 1%（见上「最终环宽实际取值」），宁细勿粗。

### 不动的部分
副行（路径、张数·日期）维持 v1.0.11 口径：烟灰玻璃面 + 灰侧面挤出 + 淡阴影
（alpha 45、上浮 0.6dp）、无描边；玻璃信息条、封面/照片水晶面、布局、设置页、
看图页一律未动。

## 已知与样图的偏差（如实记录）
- 内环腐蚀：样图是 PIL MinFilter(3) 对掩膜作 1px 各向同性腐蚀；实现是
  Canvas 层内四方向（上下左右）各偏移 1px 的 DST_OUT，斜向角落的环宽略
  小于样图（对角方向腐蚀不到满 1px），环呈极细发丝状——方向与用户
  「宁细勿粗」一致。
- 倒影 C 方案：样图 reflect2 按像素行逐行取 alpha（以 bandH−1 归一），
  实现是 LinearGradient 到 bandH×2/3（以 bandH 归一），渐变中段个别像素行
  与样图可差约 1 个 alpha 步进，肉眼不可辨。
- 玻璃字阴影：沿用 Paint.setShadowLayer 近似样图的高斯模糊阴影拷贝，
  边缘略硬（与历版一致）。

## 真机验收提示
倒影下 1/3 是否如样图般全透明、名字内环发丝线粗细、去金边后名字的
立体感观感，均以用户真机眼睛为准。
