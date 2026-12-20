package `in`.synacle.vigyanlens.platform.ar.api

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class InteractionPhase { IDLE, HOVERING, GRABBED, MANIPULATING, RELEASED, CANCELLED }
enum class InteractionMode { MOVE, ROTATE }
enum class PinchPhase { OPEN, START, HOLD, RELEASE, CANCEL }
data class ManipulationCommand(
  val timestampMs: Long,
  val phase: PinchPhase,
  val x: Float = 0f,
  val y: Float = 0f,
  val roll: Float = 0f,
  val tilt: Float = 0f,
  val isStirring: Boolean = false,
  val stirAngleRad: Float = 0f,
)
data class ManipulationEvent(val phase: InteractionPhase=InteractionPhase.IDLE,
  val objectId: String?=null, val gesture: PinchPhase=PinchPhase.CANCEL)
/** Latest command mailbox; renderer consumes once, never queues inference frames. */
class HandInteraction {
  private val mutable = MutableStateFlow(ManipulationEvent())
  val state = mutable.asStateFlow()
  var mode: InteractionMode = InteractionMode.MOVE
  @Volatile var command: ManipulationCommand? = null; private set
  fun submit(value: ManipulationCommand) {
    if (value.x.isFinite() && value.y.isFinite() && value.roll.isFinite() && value.tilt.isFinite() &&
      value.x in 0f..1f && value.y in 0f..1f) command=value else cancel()
  }
  fun cancel() { command=ManipulationCommand(0,PinchPhase.CANCEL) }
  fun report(event: ManipulationEvent) { mutable.value=event }
}

/** Pure transition guard usable by deterministic clients. */
class InteractionMachine {
  var phase = InteractionPhase.IDLE; private set
  fun update(input: PinchPhase, hit: Boolean): InteractionPhase {
    phase = when(input) {
      PinchPhase.CANCEL -> InteractionPhase.CANCELLED
      PinchPhase.RELEASE -> if (phase in setOf(InteractionPhase.GRABBED,InteractionPhase.MANIPULATING)) InteractionPhase.RELEASED else InteractionPhase.IDLE
      PinchPhase.START -> if(hit && phase==InteractionPhase.HOVERING) InteractionPhase.GRABBED else InteractionPhase.IDLE
      PinchPhase.HOLD -> if(phase in setOf(InteractionPhase.GRABBED,InteractionPhase.MANIPULATING)) InteractionPhase.MANIPULATING else InteractionPhase.IDLE
      PinchPhase.OPEN -> if(hit) InteractionPhase.HOVERING else InteractionPhase.IDLE
    }
    return phase
  }
}
