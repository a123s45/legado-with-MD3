package io.legado.app.help

import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import io.legado.app.constant.AppLog
import java.io.File
import kotlin.concurrent.thread

/**
 * 主线程卡顿哨兵。
 *
 * 书库变大后偶发「未响应」，现场又难复现，只能靠日志反推卡在哪。
 *
 * 第二十八轮改造（取证版）：前二十七轮都在「看栈 → 猜热点 → 改热点」，但 r27 的日志暴露了
 * 这套方法的根本缺陷：
 *
 * - 02:34:50 采样 #1 之后，采样线程整整 32 秒一条都没记，直到 02:35:22 才出采样 #2。
 *   采样周期是 250ms，32 秒本该有 128 次采样。唯一能阻塞采样线程的就是
 *   `mainThread.stackTrace`——它要挂起主线程到 safepoint，主线程走不到 safepoint 时
 *   采样线程跟着一起卡死。**主线程 32 秒走不到 safepoint 本身就是结论**，
 *   而这段最长的卡顿，日志里只有 1 条栈、还是卡顿结束之后才取到的（落点在
 *   `StateFlowImpl.getValue` 这种绝不可能等 32 秒的地方）——栈对这段卡顿毫无诊断价值。
 * - 更糟的是「取栈耗时过长 = native 阻塞」这条本该记下 32 秒的通道，被自己的冷却判定
 *   吞掉了：步骤 3（持续忙碌）刚把 `lastReportAt` 刷新，步骤 4 的
 *   `sampleCost > NATIVE_BLOCK_HINT_MS` 就永远进不去。**最关键的信号被看门狗自己吃了。**
 * - 同一次卡顿里掉帧汇总说主线程「S(等待)100%」，栈却落在 CPU 计算的代码上——
 *   主线程在「等」，但等什么完全没有记录。可能在等锁、等 binder，也可能是**等 CPU**
 *   （被别的线程抢光）。只看主线程一个线程的看门狗永远看不到全局。
 *
 * 所以这一轮不再猜热点，只补取证能力：
 * 1. 冷却通道按用途拆开，「取栈耗时」用独立冷却，不再被「持续忙碌」挡死；
 * 2. 卡顿期间额外抓**全进程线程快照**（/proc/self/task/<tid>/stat）：每个线程的名字、状态、
 *    累计 CPU 时间，以及两次快照之间的 CPU 增量——直接看出是谁在抢 CPU；
 * 3. 抓主线程的内核等待点 `wchan`（futex_wait / ep_poll / binder 等），
 *    S 状态时能看出在等什么；
 * 4. 主线程持续忙碌超过 [SIGQUIT_THRESHOLD_MS] 时发 SIGQUIT，让 ART 自己 dump
 *    全部线程栈（含 native 阻塞点）。这条**不依赖 safepoint**，是主线程卡在 native 里
 *    唯一能拿到真栈的手段。
 */
object MainThreadWatchdog {

    /** 帧间隔超过这个值就算掉帧 */
    private const val FRAME_GAP_MS = 800L

    /** 采样周期 */
    private const val SAMPLE_INTERVAL_MS = 250L

    /** 主线程连续非空闲超过这个时长，且栈基本没变，才算卡顿 */
    private const val BUSY_THRESHOLD_MS = 700L

    /** 一次取栈超过这个时长，认为主线程在 native 里挂不起来 */
    private const val NATIVE_BLOCK_HINT_MS = 500L

    /** 不同卡顿之间日志最短间隔，避免抖动刷屏 */
    private const val REPORT_COOLDOWN_MS = 5_000L

    /** 「取栈耗时」通道的独立冷却：不能与 [REPORT_COOLDOWN_MS] 共用，否则会被步骤 3 挡死 */
    private const val STACK_COST_COOLDOWN_MS = 3_000L

    /** 主线程持续忙碌超过这个时长就发 SIGQUIT 取全线程 native 栈 */
    private const val SIGQUIT_THRESHOLD_MS = 4_000L

    /** 同一段卡顿内 SIGQUIT 的最短间隔：ART dump 全线程很贵，不能每 250ms 发一次 */
    private const val SIGQUIT_COOLDOWN_MS = 20_000L

    /** 线程快照里最多列出多少个线程（按 CPU 增量降序，其余只给汇总） */
    private const val THREAD_SNAPSHOT_TOP = 12

    /** 同一次卡顿期间最多记几条采样（签名变化各记一条） */
    private const val MAX_SAMPLES_PER_EPISODE = 8

    /** 96 帧：LazyGrid 排版链 + Compose 重组层 + 业务 Composable 都能装下 */
    private const val MAX_FRAMES = 96

    /** procfs 状态时间线，掉帧恢复时按窗口汇总 */
    private val stateTimeline = arrayListOf<Pair<Long, Char>>()
    private const val TIMELINE_MAX = 128

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        startFrameMonitor()
        startProcfsSampler()
        startStackSampler()
    }

    /** 只量时长 + 汇总掉帧窗口内的主线程状态分布 */
    private fun startFrameMonitor() {
        val choreographer = Choreographer.getInstance()
        choreographer.postFrameCallback(object : Choreographer.FrameCallback {
            private var lastFrameMs = 0L
            override fun doFrame(frameTimeNanos: Long) {
                val now = SystemClock.uptimeMillis()
                val gap = if (lastFrameMs == 0L) 0L else now - lastFrameMs
                lastFrameMs = now
                if (gap > FRAME_GAP_MS) {
                    record(gap, now)
                }
                choreographer.postFrameCallback(this)
            }
        })
    }

    private fun record(gapMs: Long, now: Long) {
        runCatching {
            val summary = summarizeTimeline(now - gapMs, now)
            AppLog.put(
                "主线程掉帧 ${gapMs}ms$summary\n" +
                    "(R=执行Java代码 D=磁盘IO S=等待/空闲 ?=未知)"
            )
        }
    }

    /** 统计掉帧窗口内主线程各状态的占比 */
    private fun summarizeTimeline(from: Long, to: Long): String {
        val counts = linkedMapOf<Char, Int>()
        synchronized(stateTimeline) {
            stateTimeline.removeAll { it.first < from - 1_000 }
            stateTimeline.forEach { (t, s) ->
                if (t in from..to) counts.merge(s, 1, Int::plus)
            }
        }
        if (counts.isEmpty()) return ""
        val total = counts.values.sum()
        val detail = counts.entries.joinToString(" ") { (s, c) ->
            val pct = c * 100 / total
            val label = when (s) {
                'R' -> "CPU计算"
                'D' -> "磁盘IO"
                'S' -> "等待"
                else -> "未知"
            }
            "$s($label)$pct%"
        }
        return " [$detail]"
    }

    /**
     * procfs 采样线程：**永不阻塞、不挂起主线程**。
     *
     * 与取栈线程物理分离是这一轮的关键改造。r27 的 32 秒卡顿里，原先那个"procfs + 取栈"
     * 合一的线程被 `mainThread.stackTrace` 挂住了 32 秒——而取栈需要主线程走到 safepoint，
     * 主线程走不到时，**连"主线程现在是什么状态"都没人记了**。32 秒里本该有 128 次
     * procfs 采样，实际 0 次。现在这条线程只做文件读，250ms 一拍，雷打不动。
     */
    private fun startProcfsSampler() {
        thread(name = "main-thread-procfs", isDaemon = true) {
            val mainTid = Process.myPid() // 主线程 tid == 进程 pid
            var procBusySince = 0L
            var lastBusyReportAt = 0L
            var lastSigquitAt = 0L
            // 卡顿起点时的线程 CPU 快照：增量 = 现在 − 起点，直接看出这几十秒里谁在吃 CPU
            var episodeBaseline: Map<Int, Long>? = null

            while (true) {
                Thread.sleep(SAMPLE_INTERVAL_MS)

                val procState = readProcState(mainTid)
                val procNow = SystemClock.uptimeMillis()
                if (procState != null) {
                    synchronized(stateTimeline) {
                        stateTimeline.add(procNow to procState)
                        if (stateTimeline.size > TIMELINE_MAX) {
                            stateTimeline.removeAt(0)
                        }
                    }
                }

                // R（CPU 计算）或 D（不可中断磁盘 IO）都算在干活
                val procBusy = procState == 'R' || procState == 'D'
                if (procBusy) {
                    if (procBusySince == 0L) {
                        procBusySince = procNow
                        episodeBaseline = readThreadCpuTicks()
                    }
                } else {
                    procBusySince = 0L
                    episodeBaseline = null
                }
                val procBusyMs = if (procBusySince == 0L) 0L else procNow - procBusySince

                if (procBusyMs < BUSY_THRESHOLD_MS) continue

                // 1. 线程快照 + wchan：回答「主线程在等什么、谁在抢 CPU」
                if (procNow - lastBusyReportAt >= STACK_COST_COOLDOWN_MS) {
                    lastBusyReportAt = procNow
                    val wchan = readWchan(mainTid)
                    val snapshot = formatThreadSnapshot(episodeBaseline)
                    AppLog.put(
                        "主线程持续忙碌 ${procBusyMs}ms（procfs，状态:$procState）" +
                            "\n主线程内核等待点 wchan: ${wchan ?: "读取失败"}" +
                            "\n进程线程快照（CPU增量降序，起点至今 ${procBusyMs}ms）：\n$snapshot"
                    )
                }

                // 2. SIGQUIT：让 ART 自己 dump 全线程栈（含 native 阻塞点）。
                //    这条不依赖 safepoint——主线程卡在 native 里时唯一能拿到真栈的手段。
                if (procBusyMs >= SIGQUIT_THRESHOLD_MS &&
                    procNow - lastSigquitAt >= SIGQUIT_COOLDOWN_MS
                ) {
                    lastSigquitAt = procNow
                    triggerSigquitDump(procBusyMs, procState)
                }
            }
        }
    }

    /**
     * 取栈线程：会挂起主线程、可能阻塞很久，所以单独一条线程，绝不能拖垮 procfs 采样。
     */
    private fun startStackSampler() {
        thread(name = "main-thread-sampler", isDaemon = true) {
            val mainThread = Looper.getMainLooper().thread
            var busySince = 0L
            var lastSignature: String? = null
            var sameCount = 0
            var reportedThisEpisode = false
            var lastReportAt = 0L
            var episodeSamples = 0
            val episodeSignatures = hashSetOf<String>()
            // 独立冷却：与 procfs 侧的 lastBusyReportAt 互不干扰，
            // 否则「取栈耗时 32 秒」这条最关键的信号会被自己的冷却吞掉（r27 的教训）
            var lastStackCostReportAt = 0L

            while (true) {
                Thread.sleep(SAMPLE_INTERVAL_MS)

                val sampleStart = SystemClock.uptimeMillis()
                val stack = runCatching { mainThread.stackTrace }.getOrNull()
                val sampleCost = SystemClock.uptimeMillis() - sampleStart
                val procState = readProcState(Process.myPid())

                if (sampleCost > NATIVE_BLOCK_HINT_MS) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastStackCostReportAt >= STACK_COST_COOLDOWN_MS) {
                        lastStackCostReportAt = now
                        AppLog.put(
                            "主线程取栈耗时 ${sampleCost}ms —— 主线程走不到 safepoint，" +
                                "疑似阻塞在 native（SQLite/文件IO/排版），当前状态: $procState"
                        )
                    }
                }

                if (stack.isNullOrEmpty() || isIdle(stack)) {
                    if (busySince != 0L) {
                        val totalMs = SystemClock.uptimeMillis() - busySince
                        if (totalMs >= BUSY_THRESHOLD_MS && reportedThisEpisode) {
                            AppLog.put(
                                "主线程忙碌结束 总计${totalMs}ms（采样$episodeSamples 条、" +
                                    "签名${episodeSignatures.size} 种）"
                            )
                        }
                    }
                    busySince = 0L
                    lastSignature = null
                    sameCount = 0
                    reportedThisEpisode = false
                    episodeSamples = 0
                    episodeSignatures.clear()
                    continue
                }
                val now = SystemClock.uptimeMillis()
                if (busySince == 0L) {
                    busySince = now
                    episodeSamples = 0
                    episodeSignatures.clear()
                }
                val signature = signatureOf(stack)
                if (signature == lastSignature) {
                    sameCount++
                } else {
                    lastSignature = signature
                    sameCount = 1
                }
                val busyMs = now - busySince
                // 首条：busyMs≥阈值本身就意味着连续 3 个采样都非空闲，直接记，
                // 不再要求「签名连续两次相同」——布局循环的栈顶每圈都在轮转，
                // 旧门槛永远凑不齐，23 秒风暴一条都记不出来的教训就在这。
                // 后续：签名一变就补记，把循环轮转的几个点都抓全。
                val shouldReport = busyMs >= BUSY_THRESHOLD_MS &&
                    episodeSamples < MAX_SAMPLES_PER_EPISODE &&
                    episodeSignatures.add(signature)
                if (shouldReport && now - lastReportAt >= 400L) {
                    if (episodeSamples == 0) reportedThisEpisode = true
                    episodeSamples++
                    lastReportAt = now
                    val idx = episodeSamples
                    AppLog.put(
                        "主线程卡顿采样 #$idx ${busyMs}ms " +
                            "状态:$procState\n${format(stack)}"
                    )
                }
            }
        }
    }

    /**
     * 发 SIGQUIT 让 ART dump 全线程栈。
     *
     * SIGQUIT 是 Android 上 ANR 取证的标准手段：ART 的信号处理器会把**所有线程**的
     * Java 栈 + native 栈写到 /data/anr/traces.txt 并打到 logcat，且**不依赖 safepoint**
     * ——主线程卡在 native 里时，Thread.stackTrace 永远等不到，SIGQUIT 能拿到真栈。
     * 进程不会被杀掉（这正是 Java 线程 dump 的语义）。
     */
    private fun triggerSigquitDump(busyMs: Long, state: Char?) {
        runCatching {
            val pid = Process.myPid()
            android.os.Process.sendSignal(pid, 3 /* SIGQUIT */)
            AppLog.put(
                "已发 SIGQUIT 取全线程 native 栈（主线程已忙碌 ${busyMs}ms，状态:$state）。" +
                    "完整 dump 在 logcat 的 art/Thread 标签与 /data/anr/traces.txt；" +
                    "若应用未崩溃，native 阻塞点即为上面 wchan 指向的位置。"
            )
        }.onFailure { e ->
            AppLog.put("SIGQUIT 发送失败：${e.message}")
        }
    }

    /**
     * 读 /proc/self/task/<tid>/stat 的主线程状态。
     * R=运行中（Java/Kotlin 代码在跑） D=不可中断的磁盘IO S=可中断等待。
     * comm 可能带空格，从最后一个 ')' 之后切分。
     */
    private fun readProcState(tid: Int): Char? = runCatching {
        val stat = File("/proc/self/task/$tid/stat").readText()
        val afterComm = stat.substringAfterLast(") ")
        val fields = afterComm.split(' ')
        fields.getOrNull(0)?.firstOrNull()
    }.getOrNull()

    /** 主线程当前卡在内核的哪个等待点上（futex_wait=等锁，ep_poll=等消息，binder=等跨进程） */
    private fun readWchan(tid: Int): String? = runCatching {
        File("/proc/self/task/$tid/wchan").readText().trim().takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** 读取全部线程的累计 CPU tick（utime+stime），key=tid */
    private fun readThreadCpuTicks(): Map<Int, Long> = runCatching {
        val result = hashMapOf<Int, Long>()
        File("/proc/self/task").listFiles()?.forEach { dir ->
            val tid = dir.name.toIntOrNull() ?: return@forEach
            val stat = runCatching { File(dir, "stat").readText() }.getOrNull() ?: return@forEach
            val fields = stat.substringAfterLast(") ").split(' ')
            // stat 第 14/15 项是 utime/stime；去掉 pid 和 comm 后下标为 11/12
            val utime = fields.getOrNull(11)?.toLongOrNull() ?: 0L
            val stime = fields.getOrNull(12)?.toLongOrNull() ?: 0L
            result[tid] = utime + stime
        }
        result
    }.getOrElse { emptyMap() }

    private fun readThreadName(tid: Int): String = runCatching {
        File("/proc/self/task/$tid/comm").readText().trim()
    }.getOrElse { "?" }

    /**
     * 全进程线程快照：按 CPU 增量降序列出最忙的线程。
     * 主线程状态 S 而某个后台线程 R 且增量巨大 → CPU 被抢光，这是「等」的真实原因。
     */
    private fun formatThreadSnapshot(baseline: Map<Int, Long>?): String {
        val current = readThreadCpuTicks()
        if (current.isEmpty()) return "    （读取 /proc/self/task 失败）"
        val rows = current.map { (tid, ticks) ->
            val delta = ticks - (baseline?.get(tid) ?: ticks)
            Triple(tid, delta, readThreadName(tid))
        }.sortedByDescending { it.second }
        val totalDelta = rows.sumOf { it.second }
        // 100 tick/秒 是 Linux USER_HZ 的常见取值，用于把 tick 换算成便于阅读的毫秒
        val totalMs = totalDelta * 10
        val header = "    共 ${rows.size} 线程，合计 CPU 增量 ${totalDelta} tick ≈ ${totalMs}ms"
        val detail = rows.take(THREAD_SNAPSHOT_TOP).joinToString("\n") { (tid, delta, name) ->
            val state = readProcState(tid)
            val isMain = tid == Process.myPid()
            "    ${if (isMain) "[主线程]" else "        "} tid=$tid $name " +
                "状态:$state CPU+${delta}tick≈${delta * 10}ms"
        }
        return "$header\n$detail"
    }

    /** 主线程停在消息队列上等下一个消息，说明这会儿是空闲的 */
    private fun isIdle(stack: Array<StackTraceElement>): Boolean =
        stack.any { it.className == "android.os.MessageQueue" && it.methodName == "nativePollOnce" }

    /**
     * 用「第一处业务帧」当指纹：栈顶在系统帧之间浮动时，同一段卡住的业务代码
     * 仍然能得到同一个签名。没有业务帧（卡在 GC、SQLite 原生层）就退回用栈顶几帧。
     */
    private fun signatureOf(stack: Array<StackTraceElement>): String {
        val appFrame = stack.firstOrNull { it.className.startsWith("io.legado.app") }
        if (appFrame != null) return appFrame.toString()
        return stack.take(3).joinToString("|") { it.toString() }
    }

    private fun format(stack: Array<StackTraceElement>): String {
        // 全栈按业务帧对齐：业务帧之前的系统帧保留最近 60 帧（排版链），
        // 业务帧之后再带 40 帧调用方，保证首帧业务代码一定在日志里。
        val appIndex = stack.indexOfFirst { it.className.startsWith("io.legado.app") }
        val frames = if (appIndex >= 0) {
            val headStart = maxOf(0, appIndex + 1 - 60)
            stack.drop(headStart).take(appIndex + 1 - headStart + 40)
        } else {
            stack.take(MAX_FRAMES)
        }
        return frames.joinToString("\n") { "    at $it" }
    }
}
