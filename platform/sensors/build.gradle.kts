// Gyro, accelerometer, magnetometer, rotation vector, microphone levels, DSP helpers.
// Owner: BRAIN. See docs/CONTRACTS.md and CLAUDE.md.
plugins {
  alias(libs.plugins.vigyan.android.library)
  alias(libs.plugins.vigyan.android.hilt)
}

android { namespace = "in.synacle.vigyanlens.platform.sensors" }

dependencies {
  api(project(":core:common"))
}

dependencies { testImplementation(project(":core:testing")) }

// DspAllocationTest: C1 only (no escape analysis), so hidden boxing shows up locally exactly
// as it does on a cold CI runner.
tasks.withType<Test>().configureEach { jvmArgs("-XX:TieredStopAtLevel=1") }
