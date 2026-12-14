#!/usr/bin/env bash
# Copyright (c) 2026 litejokee
#
# 轮换门禁审计 —— 防「关了总开关壁纸还在换」再次回归。
#
# 背景（v1.2.7）：把「轮换」总开关关掉后壁纸仍在换，必须连「更换桌面/锁屏壁纸」
# 一起关才停。原因是四个自动触发路径各写各的检查，其中两条漏了总开关。
#
# 这个脚本**静态**检查「每条自动触发路径都受总开关约束」，
# 配合 `./gradlew.bat testDebugUnitTest`（判断逻辑真值表）使用。
#
# 用法：bash tools/audit-rotate-gates.sh

set -u
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/app/src/main/java/com/litejokee/wallrotator"
fail=0

ok()   { echo "  PASS  $1"; }
bad()  { echo "  FAIL  $1"; fail=$((fail + 1)); }

has() { grep -q -- "$2" "$1" 2>/dev/null; }

echo "1. 引擎层门禁（最后防线）"
if has "$SRC/work/RotateEngine.kt" "RotateGate.check"; then
  ok "RotateEngine 调用 RotateGate.check"
else
  bad "RotateEngine 没有调用 RotateGate.check —— 所有自动触发会绕过总开关"
fi

echo "2. 门禁本身覆盖总开关"
if has "$SRC/data/RotateGate.kt" "enabled != true"; then
  ok "RotateGate 判 enabled != true（含字段缺失）"
else
  bad "RotateGate 未判 enabled"
fi

echo "3. 四条自动触发路径"
# 3.1 定时 / 旧触发式的 Worker
if grep -q "if (!Prefs0.enabled(applicationContext))" "$SRC/work/RotateWorker.kt"; then
  ok "RotateWorker 无条件检查总开关"
else
  bad "RotateWorker 未无条件检查总开关（旧代码对 trigger != null 放行）"
fi
# 3.2 解锁 / 亮屏（前台服务）
if has "$SRC/work/ScreenMonitorService.kt" "轮换总开关已关闭"; then
  ok "ScreenMonitorService.handleTrigger 检查总开关"
else
  bad "ScreenMonitorService.handleTrigger 未检查总开关"
fi
# 3.3 补偿：回桌面 / 亮屏后补
if has "$SRC/work/ScreenMonitorService.kt" "清掉待补标记"; then
  ok "补偿路径（resumeWatcher / resumePending）检查总开关并清 pending"
else
  bad "补偿路径未检查总开关"
fi
# 3.4 静态 receiver（开机恢复 / 旧解锁链）
if has "$SRC/work/UnlockReceiver.kt" "!enabled || !unlockOn"; then
  ok "UnlockReceiver.handleUnlock 检查总开关"
else
  bad "UnlockReceiver.handleUnlock 只检查 unlockTrigger，没看总开关"
fi

echo "4. 服务生命周期跟随总开关"
if grep -q "prefs.getEnabledOnce() && (" "$SRC/ui/MainViewModel.kt"; then
  ok "syncTriggerService 的 need 含总开关"
else
  bad "syncTriggerService 不看总开关 —— 关掉后前台服务仍常驻并响应广播"
fi
if has "$SRC/ui/MainViewModel.kt" "syncTriggerService()"; then
  ok "setEnabled 会重算服务是否需要存活"
else
  bad "setEnabled 没有调用 syncTriggerService"
fi

echo "5. 手动路径保持独立（不应被总开关拦）"
count=$(grep -rn "setter.setWallpaper" "$SRC" --include=*.kt | wc -l | tr -d ' ')
if [ "$count" -eq 2 ]; then
  ok "只有 2 处写壁纸：引擎（自动）+ ViewModel（手动）"
else
  bad "写壁纸调用点为 $count 处（期望 2），请确认没有新增绕过门禁的路径"
fi
if has "$SRC/ui/MainViewModel.kt" "fun switchNow()"; then
  ok "手动「立即换一张」仍可直接执行"
else
  bad "找不到 switchNow()"
fi

echo
if [ "$fail" -eq 0 ]; then
  echo "审计通过：所有自动触发路径都受总开关约束。"
  exit 0
else
  echo "审计失败：$fail 项不符合。修复后再交付。"
  exit 1
fi
