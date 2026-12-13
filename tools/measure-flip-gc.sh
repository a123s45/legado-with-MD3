#!/usr/bin/env bash
# 翻页期间 GC / 掉帧 A/B 测量脚本
#
# 背景：r34 现场主线程卡在 WaitingForGcToComplete，单次 GC 12.5s；
# 另一台设备的记录里 4 个协程线程同时停在 cnCompare（每次比较新建 Collator）。
# 这个脚本把「翻页时的 GC 次数、最长 GC 停顿、掉帧率、堆占用」打到同一张表，
# 用来对比安装前后两个版本。
#
# 用法：
#   ./measure-flip-gc.sh <adb序列号> <标签>
# 例：
#   ./measure-flip-gc.sh 192.168.50.227:39221 before
#   ./measure-flip-gc.sh 192.168.50.227:39221 after
#
# 前置条件：应用已打开到阅读页（正文可见），否则测的是别的东西。
# 可选环境变量：
#   PKG=io.legato.kazusa.debug   包名
#   TAPS=40                      翻页次数
#   FLIP_MS=180                  每次翻页间隔（毫秒）

set -u

ADB=${ADB:-adb}
SERIAL=${1:?用法: $0 <adb序列号> <标签>}
LABEL=${2:-run}
PKG=${PKG:-io.legato.kazusa.debug}
TAPS=${TAPS:-40}
FLIP_MS=${FLIP_MS:-180}

D=(-s "$SERIAL")
say() { printf '%s\n' "$*"; }

PID=$("${ADB[@]}" shell pidof "$PKG" 2>/dev/null | tr -d '\r')
if [ -z "$PID" ]; then
  say "找不到 $PKG 的进程，先启动应用并进入阅读页"
  exit 1
fi

# 屏幕尺寸 → 点击右侧边缘的坐标
SIZE=$("${ADB[@]}" shell wm size 2>/dev/null | tr -d '\r' | awk -F'[: x]+' '{print $(NF-1)" "$NF}')
read -r W H <<<"$SIZE"
TAP_X=$(( W * 92 / 100 ))
TAP_Y=$(( H * 55 / 100 ))

say "== [$LABEL] pid=$PID 屏幕=${W}x${H} 点击=($TAP_X,$TAP_Y) 翻页=$TAPS 次 =="

"${ADB[@]}" logcat -c >/dev/null 2>&1
"${ADB[@]}" shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1

# 设备内循环，避免每次 adb 往返带来的额外抖动
"${ADB[@]}" shell "for i in \$(seq 1 $TAPS); do input tap $TAP_X $TAP_Y; sleep $(awk "BEGIN{printf \"%.3f\", $FLIP_MS/1000}"); done" >/dev/null 2>&1
sleep 2

LOG=$("${ADB[@]}" logcat -d -v brief 2>/dev/null)

gc_total=$(printf '%s\n' "$LOG" | grep -c "concurrent copying GC" || true)
# 单次 GC 的 CPU 时间（毫秒/秒），取最长
gc_max=$(printf '%s\n' "$LOG" | grep "concurrent copying GC" \
  | sed -n 's/.*total \([0-9.]*\)s.*/\1/p' | sort -gr | head -1)
# 等 GC 的最长阻塞
wait_max=$(printf '%s\n' "$LOG" | sed -n 's/.*WaitForGcToComplete blocked [^ ]* on [^ ]* for \([0-9.]*\)s.*/\1/p' \
  | sort -gr | head -1)
# 堆：GC 前的占用比
heap=$(printf '%s\n' "$LOG" | sed -n 's/.*GC(.*) .* \([0-9]*\)% free.*, \([0-9]*\)MB\/\([0-9]*\)MB.*/\2\/\3MB \1%free/p' | tail -1)

GFX=$("${ADB[@]}" shell dumpsys gfxinfo "$PKG" 2>/dev/null)
frames=$(printf '%s\n' "$GFX" | sed -n 's/.*Total frames rendered: \([0-9]*\).*/\1/p' | head -1)
janky=$(printf '%s\n' "$GFX" | sed -n 's/.*Janky frames: \([0-9]*\) (\([0-9.]*\)%).*/\1 \2/p' | head -1)
p99=$(printf '%s\n' "$GFX" | sed -n 's/.*99th percentile: \([0-9]*\)ms.*/\1/p' | head -1)
slowui=$(printf '%s\n' "$GFX" | sed -n 's/.*Number Slow UI thread: \([0-9]*\).*/\1/p' | head -1)

PSS=$("${ADB[@]}" shell dumpsys meminfo "$PKG" 2>/dev/null \
  | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/\1/p' | head -1)
if [ -z "${PSS:-}" ]; then
  PSS=$("${ADB[@]}" shell dumpsys meminfo "$PKG" 2>/dev/null \
    | awk '/^\s*TOTAL/{print $2; exit}')
fi

say ""
say "---------------- [$LABEL] ----------------"
say "GC 次数            : ${gc_total:-0}"
say "最长单次 GC        : ${gc_max:-n/a} s"
say "最长等 GC 阻塞     : ${wait_max:-n/a} s"
say "GC 前堆占用示例    : ${heap:-n/a}"
say "渲染帧数           : ${frames:-n/a}"
say "掉帧               : ${janky:-n/a}"
say "p99 帧耗时         : ${p99:-n/a} ms"
say "Slow UI thread     : ${slowui:-n/a}"
say "TOTAL PSS          : ${PSS:-n/a} KB"
say "-----------------------------------------"
