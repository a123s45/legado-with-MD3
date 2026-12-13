
### 翻页卡顿 = GC 阻塞（第三十四轮实测，2026-12-13 下午）
**先说结论：跟封面无关。** magic（BVL-AN00 / Android 17 / 1264x2800@560dpi）干净装 r33，
covers 目录 0 文件、封面显示关闭、书库 127 本 txt，翻页照样 ANR。

硬证据（全部来自设备，可复现）：
- dumpsys dropbox --list：data_app_anr 每 1~3 分钟一条，14:19~14:30 期间持续刷。
  Subject 全是 `Input dispatching timed out ... Waited 5002ms for MotionEvent`。
- 主线程状态一律 `WaitingForGcToComplete`（即"不是算得慢，是在等 GC"）。
- logcat 抓到：
  - `WaitForGcToComplete blocked Alloc on Background for 11.440s in DefaultDispatch`
  - 同一时刻 9 个线程一起 `Waiting for a blocking GC Alloc`（含 main 30787）
  - 单次 GC：`total 12.506s, cpu time 12.298s`，GC 前 220MB/258MB 仅 14% 空闲，GC 后 62MB/254MB
  - `WaitForGcToComplete blocked ProfileSaver on Background for 7.651s`（debug 包的 ProfileSaver 也在抢 GC）
- 内存画像：Dalvik Heap size 255MB / alloc 稳定 ~58MB；进程 TOTAL PSS 577→900MB、RSS 1.1GB；
  native 129MB、EGL 57MB、Unknown 195MB。
- atrace（14s、25 次翻页）：只有 214 帧（约 15fps），主线程 slice 合计仅 ~1s，GPU p99 7ms
  → **不是 CPU/GPU 算不动，是帧产不出来**，耗在 GC 与等待。
- 逐页采堆：每翻一页 alloc 不增长（58MB 稳定）→ 不是逐页泄漏，是高频垃圾把 GC 拖到异常长。
- 帧率基线：书架滑动 2.95%、阅读页快速拖拽 6.8%、点击翻页 11~14%、
  大书(1149 章)设备内循环翻页 13.86%（p99 61ms）——平均不难看，但周期性整段冻结。

已定位的三个可疑源（按可信度）：
1. TextFile.getChapterList() 结尾 `System.gc() + System.runFinalization()`：每次解析目录
   强制一整轮全堆 GC + 跑完所有 finalizer。导入 N 本书 = 排队 N 次停顿。
2. 阅读页翻页动画窗口**每帧**重建 `Brush.horizontalGradient/verticalGradient`（5 处）。
   Compose 的 Brush 每次 draw 都新建 Skia Shader；ANR 栈里主线程正好停在
   `AndroidShader.ActualLinearGradientShader` / `GradientColorLongVerifier`。
3. 「仿真」翻页 PageSnapshotBitmapPool：每页 `GraphicsLayer.toImageBitmap()` 新建全屏
   ARGB 位图，1264x2800 约 14MB/张，池留 3 张 = 42MB 常驻、逐页 14MB 分配。

排除了的：
- debug 包解释器开销：`cmd package compile -m speed/-m everything -f` 返回 Success 但
  dumpsys package 仍是 `status=verify`，AOT 没生效，无法据此归因（但 ANR 栈确实跑在解释器里）。
- 封面图集/默认封面/封面渲染：`BookCover.load()` 里 `getRandomDefaultDrawable()` 确实在
  `useDefaultCover` 判断之前无条件执行（该修），但本次设备 covers 为空，排除为主因。

已写好的补丁（**本轮未上机验证**，源码已上传 NAS，原文件备份在 /tmp/*.r33bak）：
- TextFile.kt：删掉 `System.gc()/runFinalization()`。
- ReaderCanvasSurface.kt：新增 `ReaderShadowGradient`（把渐变预渲染成 1px ARGB 位图并缓存）
  + `drawShadowGradient()`（drawImage blit，位置/尺寸取整、alpha 走参数），
  替换全部 5 处逐帧渐变 → 逐帧零分配。

设备侧备注：magic 上 debug_app=null、wait_for_debugger 原为 1 已置 0
（用户开了"等待调试器"导致 App 卡在 Waiting For Debugger 起不来，系统按
`subreason=1 (WAIT FOR DEBUGGER)` 杀掉）。无线调试会随页面退出而关闭，重连走
`adb mdns services` 取端口再 `adb connect`，配对码只需一次。
