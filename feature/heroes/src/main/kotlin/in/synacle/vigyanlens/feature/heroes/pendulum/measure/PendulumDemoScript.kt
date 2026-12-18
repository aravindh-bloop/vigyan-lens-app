package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import `in`.synacle.vigyanlens.domain.experiments.api.StudentAction

/**
 * Demo-mode script for phys-pendulum: the student actions of a full run with pauses (ms), for a
 * stage demo or an unattended end-to-end check. With [DemoPendulumSensors] the swings follow the
 * typed lengths (1.00 m, then 0.25 m).
 */
object PendulumDemoScript {
  val steps: List<Pair<Long, StudentAction>> =
    listOf(
      3_000L to StudentAction.Next, // hook -> predict
      1_000L to StudentAction.Predict(1),
      1_000L to StudentAction.Next, // -> setup
      1_000L to StudentAction.SetInput("length", 1.0),
      1_000L to StudentAction.Next, // -> measure (trial 1)
      15_000L to StudentAction.Next, // -> visualize
      4_000L to StudentAction.Next, // -> analyze
      12_000L to StudentAction.Next, // -> compare
      12_000L to StudentAction.Next, // -> apply (trial 2)
      1_000L to StudentAction.SetInput("length", 0.25),
      12_000L to StudentAction.Next, // -> quiz_record
      1_000L to StudentAction.AnswerQuiz(0, 1),
      500L to StudentAction.AnswerQuiz(1, 0),
      500L to StudentAction.AnswerQuiz(2, 1),
      500L to StudentAction.AnswerQuiz(3, 1),
      1_000L to StudentAction.Next, // finish -> lab record
    )
}
