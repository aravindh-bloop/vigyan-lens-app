package `in`.synacle.vigyanlens.feature.lab.impl

import `in`.synacle.vigyanlens.platform.ar.api.ManipulationCommand
import `in`.synacle.vigyanlens.platform.ar.api.PinchPhase
import kotlin.math.abs

/** Open-hand rearming, single-tool ownership and stale-result safety. */
internal class LimeHandControl {
  var tool = LimeTool.NONE; private set
  var x = 0f; private set
  var y = 0f; private set
  var visible = false; private set
  var tilt = 0f; private set
  var prepare = false; private set
  var gas = false; private set
  private var armed = false
  private var last = -1L
  private var px = 0f
  private var py = 0f
  private var initialRoll = 0f
  private var gasHeld = false

  fun cancel() {
    tool = LimeTool.NONE; visible = false; tilt = 0f; armed = false
    prepare = false; gas = false; gasHeld = false; last = -1L
  }

  fun update(command: ManipulationCommand?, tracking: Boolean, nowMs: Long, touch: LimeTouchState, bench: LimeBenchState): LimeTouchState {
    prepare = false; gas = false
    val invalid = command != null && (command.timestampMs > nowMs ||
      !command.x.isFinite() || !command.y.isFinite() || command.x !in 0f..1f ||
      command.y !in 0f..1f || !command.roll.isFinite())
    if (invalid || !tracking || command == null || command.phase == PinchPhase.CANCEL ||
      nowMs - command.timestampMs !in 0L..300L) {
      // Fingers can briefly occlude one another while carrying an accessory. Freeze
      // it during a short gap; never pour, place, or add gas from a missing frame.
      if (!invalid && (tool == LimeTool.CARD || tool == LimeTool.TUBE) && nowMs - last in 0L..600L) {
        visible = false; tilt = 0f
        return touch.copy(held = tool)
      }
      cancel()
      return touch.copy(held = LimeTool.NONE)
    }
    if (command.timestampMs <= last) return touch
    last = command.timestampMs
    x = command.x; y = command.y; visible = true
    val pinched = command.phase == PinchPhase.START || command.phase == PinchPhase.HOLD
    if (!pinched) {
      // The latest-frame mailbox can overwrite RELEASE with OPEN before this loop
      // sees it. Either confirms that an owned tool has been released.
      if (command.phase == PinchPhase.RELEASE || command.phase == PinchPhase.OPEN) {
        prepare = ((tool == LimeTool.TUBE && bench.step == LimeBenchStep.TUBE) ||
          (tool == LimeTool.CARD && bench.step == LimeBenchStep.CARD)) &&
          (touch.snapsInto(tool, x, y, bench) || touch.acceptsDrop(x, y))
        gas = gasHeld && x in 0.04f..0.25f && y in 0.88f..0.99f
      }
      tool = LimeTool.NONE; tilt = 0f; gasHeld = false; armed = true
      px = x; py = y
      return touch.copy(held = LimeTool.NONE)
    }
    if (tool == LimeTool.NONE && !gasHeld && armed) {
      armed = false
      tool = touch.hit(x, y, bench)
      gasHeld = tool == LimeTool.NONE && x in 0.04f..0.25f && y in 0.88f..0.99f
      initialRoll = command.roll
      px = x; py = y
    }
    val moved = touch.copy(held = tool).move(x - px, y - py)
    px = x; py = y
    if (moved.snapsInto(tool, x, y, bench)) {
      // Placed while still pinching. The hand must open before it can grab anything else.
      prepare = true; tool = LimeTool.NONE; tilt = 0f
      return moved.copy(held = LimeTool.NONE)
    }
    val delta = ((command.roll - initialRoll + 540f) % 360f) - 180f
    tilt = if (tool == LimeTool.FLASK) abs(delta).coerceAtMost(80f) else 0f
    return moved
  }
}
