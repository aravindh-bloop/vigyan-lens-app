package `in`.synacle.vigyanlens.domain.laboratory
import `in`.synacle.vigyanlens.domain.laboratory.api.*
import org.junit.Assert.*
import org.junit.Test
class LaboratoryTest {
 private fun lab(): LaboratorySimulation=LaboratorySimulation().apply {
  dispatch(LabCommand.AddVessel("a",LaboratoryKit.beaker));dispatch(LabCommand.AddVessel("b",LaboratoryKit.testTube))
 }
 @Test fun volumeAndCalciumConservedWithOverflow() {
  val l=lab();l.dispatch(LabCommand.Fill("a",100.0));l.dispatch(LabCommand.Transfer("a","b",70.0))
  val s=l.state.value
  assertEquals(100.0,s.vessels.values.sumOf { it.liquid.volumeMl }+s.spilled.volumeMl,1e-9)
  assertEquals(50.0,s.spilled.volumeMl,1e-9)
  assertEquals(1.0,s.vessels.values.sumOf { it.liquid.hydroxideMmol }+s.spilled.hydroxideMmol,1e-9)
 }
 @Test fun clearMilkyClearAgain() {
  val l=lab();l.dispatch(LabCommand.Fill("a",100.0));l.dispatch(LabCommand.Gas("a",1.0))
  assertEquals(1.0,l.state.value.vessels.getValue("a").liquid.carbonateMmol,1e-9)
  l.dispatch(LabCommand.Gas("a",1.0));val v=l.state.value.vessels.getValue("a").liquid
  assertEquals(0.0,v.turbidity,1e-9);assertEquals(1.0,v.bicarbonateMmol,1e-9)
 }
 @Test fun invalidCommandsAndReset() {
  val l=lab();val initial=l.state.value
  assertFalse(l.dispatch(LabCommand.Fill("a",Double.NaN)).accepted)
  assertFalse(l.dispatch(LabCommand.Gas("missing",1.0)).accepted)
  assertFalse(l.dispatch(LabCommand.Transfer("a","a",1.0)).accepted)
  assertEquals(initial,l.state.value)
  l.dispatch(LabCommand.Reset);assertEquals(LabState(),l.state.value)
 }
 @Test fun pouringThresholdAndTrackingLoss() {
  val l=lab();l.dispatch(LabCommand.Fill("a",100.0))
  val v=l.state.value.vessels.getValue("a")
  assertEquals(0.0,l.pourRate(v),0.0)
  assertTrue(l.pourRate(v.copy(tiltDegrees=75.0))>0)
  assertEquals(0.0,l.pourRate(v.copy(tiltDegrees=75.0,tracked=false)),0.0)
  assertEquals(0.0,l.pourRate(v.copy(liquid=LiquidState(),tiltDegrees=75.0)),0.0)
 }
 @Test fun tiltedSurfacePreservesApproximateVolume() {
  for(spec in LaboratoryKit.vessels) {
   val mesh=LiquidSurface(spec)
   val upright=mesh.update(.4,0.0)
   for(angle in listOf(-85.0,-45.0,20.0,60.0,85.0)) {
    assertEquals(upright,mesh.update(.4,angle),1e-8)
    assertTrue(mesh.y.indices.all { mesh.y[it]>=spec.floorM && mesh.y[it]<=mesh.ceiling[it] })
   }
  }
 }
 @Test fun registeredEquationsBalanceAtoms() {
  fun atoms(formula: String): Map<String,Int> {
   val tokens=Regex("[A-Z][a-z]?|[()]|[0-9]+").findAll(formula).map { it.value }.toList()
   val stack=java.util.ArrayDeque<MutableMap<String,Int>>()
   stack.addLast(mutableMapOf())
   var i=0
   fun multiplier(): Int = if(i<tokens.size && tokens[i].first().isDigit()) tokens[i++].toInt() else 1
   while(i<tokens.size) {
    when(val t=tokens[i++]) {
     "(" -> stack.addLast(mutableMapOf())
     ")" -> { val group=stack.removeLast();val n=multiplier();group.forEach { (k,v) -> stack.last[k]=(stack.last[k] ?: 0)+v*n } }
     else -> { val n=multiplier();stack.last[t]=(stack.last[t] ?: 0)+n }
    }
   }
   return stack.single()
  }
  fun side(text: String): Map<String,Int> {
   val sum=mutableMapOf<String,Int>()
   text.split(" + ").forEach { formula -> atoms(formula).forEach { (k,v) -> sum[k]=(sum[k] ?: 0)+v } }
   return sum
  }
  ReactionRegistry.equations.forEach { val parts=it.split(" -> ");assertEquals(side(parts[0]),side(parts[1])) }
 }
}
