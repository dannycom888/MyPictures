# My Pictures v1.0.7 构建报告

- 版本：versionName 1.0.7 / versionCode 8（v1.0.6 为 7）
- APK：`MyPictures-1.0.7.apk`，5,621,351 字节，SHA-256 `6649ce4c21524288ee7119994c991a7b9180686e5315fd2487ceac23935bb395`
- 签名：共享 keystore，证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`（apksigner 通过）
- 权限：aapt 与 v1.0.6 逐项 diff 无差异，零变化；AndroidManifest 零改动
- 测试：34 个单元测试，0 失败 0 错误（旧 25 + 新增 PanEdgeTest 9 个）

## 本版唯一改动：修「旋转/放大后左右滑翻不了页」

### 根因
`ZoomImageView.applyMatrix()` 无条件执行
`parent?.requestDisallowInterceptTouchEvent(isTransformed())`：照片一旦被
双指旋转（rotationDeg≠0）或放大，`isTransformed()` 恒为 true，且
`onTouchEvent` 的单指 MOVE 把拖动全部当平移消费并 return true——
ViewPager2 永远拦不到事件，翻不了页，只能双击复位后才能翻。

### 改法：「到边交还」
- 新增 model 层纯逻辑 `PanEdge.clamp()`（无 Android 依赖，JUnit 直测）：
  输入当前显示矩阵下 drawable 的轴对齐包围盒（旋转后的包围盒）、视口
  宽高、本次拖动 dx/dy，输出钳制后的 dx/dy 与四边到边标志。
  - 包围盒大于视口的轴：拖动钳制到恰好到边为止（不拖出边留白、不拖飞），
    且钳制永不翻转拖动方向（盒已在合法平移范围外时——只有未钳制的双指
    平移能到达——朝外拖动直接归零，不跳变）。
  - 包围盒小于等于视口的轴（如旋转后包围盒比屏幕小）：无平移余地，
    增量归零且两边都判到边，横滑直接具备翻页资格。
  - 到边判定带 1px 容差。
- `ZoomImageView` 单指 MOVE 改走 PanEdge：
  - 按下时（ACTION_DOWN）仍按原状管理拦截标志，新增 `handedOff` 复位；
  - MOVE 先以平移前包围盒判定：向左拖（dx<0，看下一张）且右缘已到
    （rect.right ≤ 视口宽 + 1px），或向右拖且左缘已到 → 不再消费，
    `requestDisallowInterceptTouchEvent(false)` 把手势余下部分交还
    ViewPager2；ViewPager2 拦截后续 MOVE 后本 View 收到 ACTION_CANCEL
    按原状复位。交还后本手势内不再抢回（`handedOff` 粘性标志，
    applyMatrix 的拦截设置也受其守卫）；
  - 未到边则按钳制量平移（横、纵都钳制），到边状态必然在滑动中可达，
    下一 MOVE 即触发交还。
  - 双指旋转/缩放、双击复位/放大、单击出栏等既有手势路径未动；
    翻页后新页 bind 时 resetZoom() 复位缩放与角度（原有规矩）。
- 类头注释的 Gesture conflict rule 已同步为新规矩。

### 复现 → 修复对照（代码级走查；本机无 adb/模拟器，未做真机手势回放）
- 复现（旧逻辑）：旋转任意角度 → isTransformed() 恒 true → applyMatrix
  恒 disallowIntercept(true) 且单指 MOVE 全被平移消费 → ViewPager2 无从
  拦截 → 左右滑切不到下一张，与用户实报一致。
- 修复后：旋转任意角度 → 单指横滑：包围盒小于视口时横向直接判到边、
  首个有效 MOVE 即交还；包围盒大于视口时先钳制平移、恰好到边后下一
  MOVE 交还 → ViewPager2 拦截并翻页 → 新页自动复位角度与缩放。
- 放大后：平移被钳制、图不会被拖出边留白；平移到边后继续同向横滑
  → 交还翻页。
- 未到边横滑：钳制量非零、照常平移，不翻页。
- 纵滑：只钳制不交还（翻页只认横向），与原行为一致。

## 与 v1.0.6 的 diff 概要
ZoomImageView.kt（到边交还 + displayRect() + handedOff 守卫 + 注释）、
新增 model/PanEdge.kt、新增 PanEdgeTest.kt（9 个：未到边原样平移、
超量钳制到边、四边已到边归零+标志、包围盒小于视口直接判到边、
双轴独立、容差内判到边、零增量只报位置、钳制不翻转方向）、版本号。
其余功能、图标、中英切换、扫描/去重均未动。

## 真机待验
- 双指把照片转一个角度，单指左右滑能切到下一/上一张，切过去后新页
  角度、缩放已复位。
- 放大照片、平移到边后继续同向滑，能翻页；平移途中图片不被拖出
  屏幕留白。
- 未到边时横滑仍是平移图片、不误翻页；双指旋转/缩放、双击、单击
  出栏照旧。
