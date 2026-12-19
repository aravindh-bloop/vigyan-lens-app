package `in`.synacle.vigyanlens.platform.ar.impl
import `in`.synacle.vigyanlens.platform.ar.api.*
import `in`.synacle.vigyanlens.domain.laboratory.api.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class LabScene {
 var allowHoverSelection=true
 val simulation=LaboratorySimulation()
 val controllers=listOf(ObjectController(LabAssets.beaker),ObjectController(LabAssets.testTube),ObjectController(LabAssets.flask),ObjectController(LabAssets.gasTube))
 private val mutable=MutableStateFlow(0)
 val selected=mutable.asStateFlow()
 val active get()=controllers[mutable.value]
 fun select(index: Int) { if(index in controllers.indices) mutable.value=index }
 fun sync() {
  controllers.forEachIndexed { i,c ->
   if(i>=3) return@forEachIndexed
   val obj=c.objects.value.objectState
   if(obj==null) {
    if(i.toString() in simulation.state.value.vessels) simulation.dispatch(LabCommand.RemoveVessel(i.toString()))
    return@forEachIndexed
   }
   val id=i.toString()
   if(id !in simulation.state.value.vessels) simulation.dispatch(LabCommand.AddVessel(id,LaboratoryKit.vessels[i]))
   simulation.dispatch(LabCommand.Pose(id,LabPoint(obj.position.x.toDouble(),obj.position.y.toDouble(),obj.position.z.toDouble()),obj.rotation.x.toDouble(),obj.lifecycle==ObjectLifecycle.ACTIVE))
  }
 }
 fun reset() { simulation.dispatch(LabCommand.Reset);controllers.forEach { it.dispatch(ObjectAction.Reset) } }
}
