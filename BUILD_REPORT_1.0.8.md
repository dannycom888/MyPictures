# My Pictures v1.0.8 构建报告

- 版本：versionName 1.0.8 / versionCode 9（v1.0.7 为 8）
- APK：`MyPictures-1.0.8.apk`，5,622,319 字节，SHA-256 `bf924eeaffab50c6577dd822cfae6557b8b20f09855557ef99addf151f092a98`
- 签名：共享 keystore，证书 SHA-256 `1336ee0aefc229c3f0e6c025060ec0267825dbfc83f8799c3981dd74ea2befcc`（apksigner 通过）
- 权限：aapt 与 v1.0.7 逐项 diff 无差异，零变化；AndroidManifest 零改动
- 测试：47 个单元测试，0 失败 0 错误（旧 34 + 新增 EdgeSwipeAccumulatorTest 13 个）

## 本版只修 v1.0.7 真机验收未全过的两个残留

### 残留 1：能滑到下一张，但回不到上一张 → 翻页机制整体更换

v1.0.7 的「到边后 `requestDisallowInterceptTouchEvent(false)`、等
ViewPager2 中途拦截」在真机上只对去下一张方向生效、回上一张不可靠。
本版不再依赖中途拦截，改为**控件自己累计、回调驱动翻页**：

- 新增 model 层纯逻辑 `EdgeSwipeAccumulator`（无 Android 依赖，JUnit
  直测）：变换状态下单指 MOVE 逐个喂入——参数为本次 dx 与「该方向是
  否已到边」（平移前包围盒判定：左推看 PanEdge.atRightEdge、右推看
  atLeftEdge，两方向严格镜像）。同方向顶边行程累加；换向或未到边即
  清零；零 dx 忽略。累加达阈值返回一次触发并锁定（fired），本手势内
  不再触发；reset() 在 DOWN / UP / CANCEL 时调用。
- `ZoomImageView`：
  - 新增回调 `var onPageTurn: ((next: Boolean) -> Unit)? = null`；
    阈值 40dp（按 displayMetrics.density 换算 px）触发时
    `onPageTurn?.invoke(dx < 0)`，同时置 `pageTurnLocked`——本手势
    余下部分只消费不平移、不再触发。
  - 删除 v1.0.7 的中途交还路径与 `handedOff` 粘性标志（单一机制，
    杜绝双翻页）；applyMatrix 的拦截设置恢复为无条件
    `requestDisallowInterceptTouchEvent(isTransformed())`，变换状态
    下翻页容器全程不插手。fit 状态的正常翻页（容器拦截）完全未动。
  - 平移仍走 PanEdge 钳制；顶边累加的 MOVE 在该轴钳制量为 0，
    累加期间图片不被推动。
  - 类头 Gesture conflict rule 注释已同步新机制。
- `ViewerActivity` 接线：PagerAdapter 新增共享 `onPageTurn` lambda，
  PhotoVH bind 时赋给 `holder.zoom.onPageTurn`；Activity 的
  `turnPage(next)` 做 `pager.setCurrentItem(currentItem ± 1, true)`，
  越界不处理。

### 残留 2：回拨后被旋转的那张不自动还原 → 离开即复位

根因：`pager.offscreenPageLimit = 2`，相邻页不重新 bind，而
`resetZoom()` 只在 onBindViewHolder 里跑，离开一页再回来它还留着
旋转矩阵。

- 仿现有 videoViews 注册表，新增 `photoViews: MutableMap<Int,
  ZoomImageView>`：PhotoVH bind 时登记、onViewRecycled 时注销
  （按 view identity 清除，不依赖 holder 的 adapter position；
  登记时先清同一 view 的旧 position 条目，保证 1:1）。
- onPageSelected 里记 `lastSelectedPosition`（初值 -1）：选中新页
  时先对上一页（≠新页）`photoViews[prev]?.resetZoom()`——离开一页
  就把那页复位，回来必然是正图。首次回调 prev=-1 跳过，无害。

### 验收对照（代码级走查；本机无 adb/模拟器，未做真机手势回放）
- 旋转任意角度 → 向左顶边推：包围盒小于视口时每步 MOVE 都判到边，
  累加 40dp → 回调 next=true → setCurrentItem(+1) 翻页；onPageSelected
  对被离开的旧页 resetZoom()。
- 旋转 → 向右顶边推：镜像路径，atLeftEdge 判定、回调 next=false →
  setCurrentItem(-1) 回上一张（v1.0.7 失效的正是这条）。
- 放大后平移：未到边 MOVE 报告 not-at-edge、累加清零、照常钳制平移；
  平移到边后继续同向推 → 累加达阈值翻页。
- 行程不足（<40dp）或中途换向/离边：累加被清零，不翻页、只平移。
- A→B→A 回程：离开 A 时 A 已在 onPageSelected 被复位，回到 A 是正图；
  bind 时的 resetZoom 仍在，作为第二重保险。

## 与 v1.0.7 的 diff 概要
新增 model/EdgeSwipeAccumulator.kt、新增 EdgeSwipeAccumulatorTest.kt
（13 个：左右镜像成对——顶边累积达阈值触发、恰达阈值单步触发、未达
阈值不触发、换向清零、未到边清零、触发后同手势不重复触发+reset 后
可再触发、零 dx 惰性）、ZoomImageView.kt（+onPageTurn/累计器/锁定，
−handedOff 与中途交还，注释同步）、ViewerActivity.kt（photoViews
注册表 + turnPage 接线 + onPageSelected 离开复位）、版本号。其余
功能、图标、中英切换、扫描/去重均未动。

## 真机待验
- 双指把照片转一个角度：单指左滑切下一张、右滑回上一张（两个方向
  都要试），且回到被转过的那张时它已自动还原成正图。
- 放大照片、平移到边后继续同向推 40dp 左右，能翻页；未到边或推
  不够长时只平移不误翻页。
- 普通（未变换）状态左右滑翻页、双指旋转/缩放、双击、单击出栏照旧。
