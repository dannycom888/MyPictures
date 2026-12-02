# My Pictures v1.0.13 构建报告（紧急修复：相册名变黑）

- 版本：versionName 1.0.13 / versionCode 14（v1.0.12 为 13）
- APK：`MyPictures-1.0.13.apk`，5,633,321 字节，SHA-256 `36ec77d81dbeec56917065112e82752cf4d8cbcad72076871f339be4eb020bdc`
- 签名：共享 keystore，证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`（apksigner 通过，与 v1.0.12 同一证书）
- 权限：aapt 与 v1.0.12 逐项 diff 无差异，零新增；AndroidManifest 零改动
- 测试：54 个单元测试，0 失败 0 错误
- Release：https://github.com/dannycom888/MyPictures/releases/tag/v1.0.13
- 改动范围（git diff vs v1.0.12 commit efa661e）：仅 `ui/GlassAlbumTextView.kt`（描边实现）+ `app/build.gradle.kts`（版本号）+ 本报告，别无他文件。

## 缺陷与根因

v1.0.12 真机截图实证：列表与网格的相册名（餐馆、青葱岁月等）渲染成全黑，
玫红水晶面完全不见。根因在 `GlassText.drawLine` 的内描边段（v1.0.12 实现）：
saveLayer 里先画白色字形、四向 DST_OUT 腐蚀出内环 alpha 后，最后一步用默认
SRC_OVER 以 OUTLINE_COLOR 普通 drawText 重绘整段文字——图层里已有的 alpha
图案不会给一次普通 drawText 当蒙版，于是整字被黑色填满，盖住了先前画好的
渐变面。（同一截图确认 v1.0.12 其余改动——倒影 2/3 归零、去金边淡阴影、副行
无描边——真机表现正常，本版一律不动。）

## 修法（一句话）

改用裁剪描边：`paint.getTextPath` 取字形路径 → `canvas.clipPath(路径)` →
以 STROKE 样式、线宽 2×ringW、OUTLINE_COLOR 重绘同一段文字 → restore；
描边的外半被裁掉、只剩字形内侧 ringW 宽的内半环。环宽口径不变
（`NAME_OUTLINE_FRACTION = GRID_OUTLINE_FRACTION = 0.01`，约字号 1%，
下限 1px 的发丝线）。列表（GlassAlbumTextView）与首页网格
（CrystalAlbumCellView 第 162/169 行）共用 `GlassText.drawLine` 且均在
位图软件画布上渲染，一处修复两处生效。

## 代码走读自证（渐变面不会再被整字覆盖）

修复段位于渐变面+高光画完之后（`GlassAlbumTextView.kt`）：

- 第 286 行 `paint.getTextPath(...)` 取得字形的**填充轮廓路径** glyphPath；
- 第 296 行 `canvas.clipPath(glyphPath)` 把此后所有绘制与字形内部求交——
  字形轮廓之外的像素不可能被涂到（外轮廓不扩的保证）；
- 第 292–293 行 STROKE 样式 + `strokeWidth = 2f * ringW`：描边以字形
  边缘为中心线，只覆盖边缘两侧各 ringW 的带，外侧一半正落在 clip 之外
  被丢弃；
- 因此能被 OUTLINE_COLOR 涂到的像素集合 = 「在字形内」∩「距边缘 ≤ ringW」
  的内环；字形内部距边缘 > ringW 的主体区域既在 clip 内、又在描边带外，
  这次 drawText 在那里不落任何像素，先前画好的玫红渐变面原样保留。

## 已知偏差（如实记录）

- clipPath 的边缘抗锯齿与样图（PIL 掩膜算术）的环边缘平滑度可能略有
  出入，环宽约 1px 时肉眼难辨；以用户真机眼睛为准。
- STROKE 的 ROUND 连接使内环在字形尖角内侧略圆，与样图同方向（历版
  口径一致）。

## 真机验收提示

装后看列表与网格的相册名：应恢复玫红水晶面、内侧带一圈发丝黑线；
若仍发黑或黑线不见，请回截图，不要当已修好。
