# Performance rules

The separate full budget sheet referenced in the master document was unavailable in this checkout. The requirements in [MASTER_BUILD.md](MASTER_BUILD.md) still apply. Obtain the team budget sheet before declaring compliance. Record missing limits for frame time, memory, thermal behavior, power, startup and subsystem latency as pending.

Apply the master limits and targets for APK size, tier-specific update rates, scene complexity and UI response in their stated contexts. Run only visible workloads, limit depth and effects to scenes that need them, use latest-frame processing and reusable buffers, and reduce workload under memory or thermal pressure. Label unmeasured results ?untested on device? and log actual data in PERF.md.
