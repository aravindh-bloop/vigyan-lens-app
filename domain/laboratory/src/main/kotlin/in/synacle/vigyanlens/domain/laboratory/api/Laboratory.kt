package `in`.synacle.vigyanlens.domain.laboratory.api

import kotlin.math.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LabPoint(val x: Double=0.0,val y: Double=0.0,val z: Double=0.0) {
 fun finite()=x.isFinite() && y.isFinite() && z.isFinite()
}
data class VesselSpec(val id: String,val capacityMl: Double,val radiusM: Double,val heightM: Double,
 val openingRadiusM: Double=radiusM,val floorM: Double=.003) {
 init { require(id.isNotBlank() && listOf(capacityMl,radiusM,heightM,openingRadiusM).all { it.isFinite() && it>0 } && openingRadiusM<=radiusM && floorM>=0 && floorM<heightM) }
 val opening get()=LabPoint(0.0,heightM,0.0)
 val pouringPoint get()=LabPoint(0.0,heightM,-openingRadiusM)
 val interactions=setOf("grab","move","tilt","fill","pour","gas")
}
object LaboratoryKit {
 val beaker=VesselSpec("beaker",250.0,.032,.09)
 val testTube=VesselSpec("test-tube",20.0,.008,.15)
 val flask=VesselSpec("flask",250.0,.043,.14,.012)
 val vessels=listOf(beaker,testTube,flask)
}
/** Millimoles in a homogeneous, instantaneously mixed virtual liquid. */
data class LiquidState(val volumeMl: Double=0.0,val hydroxideMmol: Double=0.0,
 val carbonateMmol: Double=0.0,val bicarbonateMmol: Double=0.0) {
 val turbidity get()=if(volumeMl<=0) 0.0 else (carbonateMmol/(volumeMl*.01)).coerceIn(0.0,1.0)
 val opacity get()=.22+.65*turbidity
 val substance get()=if(hydroxideMmol+carbonateMmol+bicarbonateMmol>0) "lime-water-mixture" else "water"
 val colour get()=if(turbidity>.01) 0xFFF4F4EA else 0xFF7DD9EB
 fun fraction(f: Double)=LiquidState(volumeMl*f,hydroxideMmol*f,carbonateMmol*f,bicarbonateMmol*f)
 operator fun plus(b: LiquidState)=LiquidState(volumeMl+b.volumeMl,hydroxideMmol+b.hydroxideMmol,carbonateMmol+b.carbonateMmol,bicarbonateMmol+b.bicarbonateMmol)
}
data class VesselState(val id: String,val spec: VesselSpec,val position: LabPoint=LabPoint(),
 val tiltDegrees: Double=0.0,val liquid: LiquidState=LiquidState(),val tracked: Boolean=true)
data class LabState(val vessels: Map<String,VesselState> = emptyMap(),val spilled: LiquidState=LiquidState(),
 val addedMl: Double=0.0,val gasMmol: Double=0.0,val gasTarget: String?=null)
sealed interface LabCommand {
 data class AddVessel(val id: String,val spec: VesselSpec): LabCommand
 data class Pose(val id: String,val position: LabPoint,val tiltDegrees: Double,val tracked: Boolean=true): LabCommand
 data class Fill(val id: String,val ml: Double,val limeWater: Boolean=true): LabCommand
 data class Gas(val id: String,val mmol: Double): LabCommand
 data class Transfer(val source: String,val destination: String?,val ml: Double): LabCommand
 data class RemoveVessel(val id: String): LabCommand
 data object Reset: LabCommand
}
data class LabEvent(val accepted: Boolean,val reason: String?=null)
object ReactionRegistry {
 val equations=listOf("Ca(OH)2 + CO2 -> CaCO3 + H2O","CaCO3 + CO2 + H2O -> Ca(HCO3)2")
 fun introduce(liquid: LiquidState, mmol: Double): LiquidState {
  val first=min(liquid.hydroxideMmol,mmol)
  val precipitate=liquid.carbonateMmol+first
  val second=min(precipitate,mmol-first)
  return liquid.copy(hydroxideMmol=liquid.hydroxideMmol-first,
   carbonateMmol=precipitate-second,bicarbonateMmol=liquid.bicarbonateMmol+second)
 }
}
class LaboratorySimulation {
 private val mutable=MutableStateFlow(LabState())
 val state=mutable.asStateFlow()
 fun dispatch(command: LabCommand): LabEvent {
  val old=mutable.value
  fun rejected(reason: String)=LabEvent(false,reason)
  fun positive(v: Double)=v.isFinite() && v>0 && v<=10000
  when(command) {
   is LabCommand.AddVessel -> {
    if(command.id.isBlank() || command.id in old.vessels || old.vessels.size>=6) return rejected("Invalid or duplicate vessel")
    mutable.value=old.copy(vessels=old.vessels+(command.id to VesselState(command.id,command.spec)))
   }
   is LabCommand.Pose -> {
    val v=old.vessels[command.id] ?: return rejected("Unknown vessel")
    if(!command.position.finite() || !command.tiltDegrees.isFinite() || command.tiltDegrees !in -120.0..120.0) return rejected("Invalid transform")
    mutable.value=old.copy(vessels=old.vessels+(v.id to v.copy(position=command.position,tiltDegrees=command.tiltDegrees,tracked=command.tracked)))
   }
   is LabCommand.Fill -> {
    val v=old.vessels[command.id] ?: return rejected("Unknown vessel")
    if(!positive(command.ml)) return rejected("Invalid fill")
    val incoming=LiquidState(command.ml,if(command.limeWater) command.ml*.01 else 0.0)
    val accepted=min(command.ml,v.spec.capacityMl-v.liquid.volumeMl)
    mutable.value=old.copy(vessels=old.vessels+(v.id to v.copy(liquid=v.liquid+incoming.fraction(accepted/command.ml))),
     spilled=old.spilled+incoming.fraction(1-accepted/command.ml),addedMl=old.addedMl+command.ml)
   }
   is LabCommand.Gas -> {
    val v=old.vessels[command.id] ?: return rejected("Unknown vessel")
    if(!positive(command.mmol) || v.liquid.volumeMl<=0) return rejected("Invalid gas dose")
    mutable.value=old.copy(vessels=old.vessels+(v.id to v.copy(liquid=ReactionRegistry.introduce(v.liquid,command.mmol))),gasMmol=old.gasMmol+command.mmol,gasTarget=v.id)
   }
   is LabCommand.Transfer -> {
    val source=old.vessels[command.source] ?: return rejected("Unknown source")
    if(!positive(command.ml) || command.destination==source.id || (command.destination!=null && command.destination !in old.vessels)) return rejected("Invalid transfer")
    val amount=min(command.ml,source.liquid.volumeMl)
    if(amount<=0) return rejected("Empty source")
    val parcel=source.liquid.fraction(amount/source.liquid.volumeMl)
    val dest=old.vessels[command.destination]
    val accepted=if(dest==null) 0.0 else min(amount,dest.spec.capacityMl-dest.liquid.volumeMl)
    var vessels=old.vessels+(source.id to source.copy(liquid=source.liquid.fraction(1-amount/source.liquid.volumeMl)))
    if(dest!=null) vessels=vessels+(dest.id to dest.copy(liquid=dest.liquid+parcel.fraction(accepted/amount)))
    mutable.value=old.copy(vessels=vessels,spilled=old.spilled+parcel.fraction(1-accepted/amount))
   }
   is LabCommand.RemoveVessel -> {
    val v=old.vessels[command.id] ?: return rejected("Unknown vessel")
    mutable.value=old.copy(vessels=old.vessels-command.id,spilled=old.spilled+v.liquid)
   }
   LabCommand.Reset -> mutable.value=LabState()
  }
  return LabEvent(true)
 }
 /** Proxy spill threshold from freeboard; not calibrated fluid dynamics. */
 fun pourRate(v: VesselState): Double {
  if(!v.tracked || v.liquid.volumeMl<=0) return 0.0
  val angle=abs(v.tiltDegrees)*PI/180
  val fill=v.liquid.volumeMl/v.spec.capacityMl
  val threshold=atan2(v.spec.heightM*(1-fill),v.spec.openingRadiusM)
  return if(angle<=threshold) 0.0 else min(40.0,40*(angle-threshold))
 }
}
