# Offline proof: the Pendulum flow in airplane mode

**Claim to prove (D-019, on-device first):** the whole Pendulum lab works with no network at all: pre-written
lines, the on-device Gemma tutor (personalised lines and a follow-up question), speech, and the lab-record PDF.
The router must never choose the cloud, and nothing may leave the phone.

Run it on the Redmi Note 12 (MID reference). Results go in `docs/PERF.md` and the "Last run" section below.

## Before you start

1. A debug build is installed and **Gemma 4 E2B is on the phone** (`tools/models/sideload.sh gemma-4-e2b-it`, then open the app once so it moves into app storage).
   Check: `adb shell run-as in.synacle.vigyanlens.debug ls files/sideload | grep gemma-4`.
2. The phone is awake, unlocked, USB debugging authorised, battery above 30 %.
3. **Stop the PC server** (`./gradlew :server:run` window / task) and remove the USB tunnel, so even a stray call could not reach it:
   ```
   adb reverse --remove-all
   ```
4. Clear old evidence: `adb logcat -c`.

## Go offline

```
adb shell cmd connectivity airplane-mode enable     # Android 11+; if refused, switch it on in Quick Settings by hand
adb shell svc wifi disable
adb shell svc data disable
adb shell settings get global airplane_mode_on      # must print 1
adb shell dumpsys connectivity | grep -c VALIDATED  # must print 0 (no validated network)
```

USB debugging keeps working in airplane mode.

## Run

```
adb shell am start -S -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.MainActivity \
  --es lab_debug phys-pendulum --ez lab_demo true \
  --ez lab_autoplay true --ez lab_wait_ai true --ez lab_ask true
```

`lab_demo` plays a simulated swing, because the gyro pipeline is already proven by the unit tests and a real
swing is not repeatable by script. Everything else is real: the real controller, runtime, router, on-device
model, speech engine and PDF writer. `lab_wait_ai` makes the script wait for each on-device personalised line;
`lab_ask` asks the tutor a question. The run takes about 4 to 6 minutes because the on-device lines take 15 to 25 s each.

Watch (or read afterwards):

```
adb logcat -d -s VL_DebugLab VL_ROUTER VL_TutorEngine VL_Speech VL_Runtime VL_Pendulum VL_Cloud AndroidRuntime:E
```

## Pass criteria (all must hold)

| # | Check | Evidence |
|---|---|---|
| 1 | The phone really was offline | `airplane_mode_on` = 1, no `VALIDATED` network, server stopped |
| 2 | The run finished | `VL_DebugLab`: `finished=true`, quiz score, a `record=…pdf` path |
| 3 | Every phase showed its pre-written line at once | `phase N … [prewritten] …` for all 9 phases |
| 4 | The on-device model produced personalised lines | `line=[DEVICE]` in the analyze/compare/apply phases (at least one) |
| 5 | The follow-up question was answered on the device | `ask answered=true source=DEVICE` |
| 6 | The router never chose the cloud | `VL_ROUTER`: no `-> CLOUD`; every `report … used=DEVICE` or `PREWRITTEN` |
| 7 | No network request was made | no `VL_Cloud` lines, no `UnknownHost` / `ConnectException` |
| 8 | Speech worked offline | `VL_Speech`: `TTS ready … voice=en-in-…-local`, `queue vl-N`, `spoken vl-N` for each phase (the log never contains the spoken text) |
| 9 | The PDF exists | `adb shell run-as in.synacle.vigyanlens.debug ls -l files/records` shows a non-empty `.pdf` and `.json` |
| 10 | The app did not crash | no `AndroidRuntime` lines, process still alive |

Pull the PDF to look at it:

```
adb exec-out run-as in.synacle.vigyanlens.debug cat files/records/<name>.pdf > lab-record.pdf
```

## Go back online

```
adb shell cmd connectivity airplane-mode disable
adb shell svc wifi enable
adb shell svc data enable
adb reverse tcp:8080 tcp:8080      # only if you want the PC server again
```

## Last run

**2026-12-18, Redmi Note 12 (Android 15), debug build, Gemma 4 E2B on CPU, airplane mode on (`airplane_mode_on=1`, `Active default network: none`), PC server stopped, `adb reverse` removed.** Simulated swing (`lab_demo`); everything else real.

| # | Criterion | Result |
|---|---|---|
| 1 | Really offline | PASS |
| 2 | Run finished | PASS: `finished=true quiz=4`, PDF written (54 KB, plus a JSON) in both runs |
| 3 | Pre-written line at once in all phases | PASS |
| 4 | Personalised lines from the device | **Run 1 FAIL, run 2 PASS.** Run 1: ANALYZE/COMPARE/APPLY stayed pre-written, because the prefetch ran while Gemma was still loading, skipped the device and cached "none". Fixed (`TutorLines` now waits for a loading model, D-051). Run 2: all three arrived as `[DEVICE]`, 17 to 24 s each |
| 5 | Follow-up answered on the device | **Run 1 PASS** (19.5 s, 31 tokens). **Run 2 FAIL**: it timed out at 30 s with an empty answer, so the UI would show "can't answer". Cause not found (the follow-up started while a prefetch generation was running). **Mitigated, not verified on device:** `TutorLines` now cancels and retries once when no token arrives for 15 s (D-056). Rerun this test to confirm |
| 6 | Router never chose CLOUD | PASS: every `report` is `used=DEVICE` |
| 7 | No network request from the app | PASS: no `VL_Cloud` line. The only `UnknownHost` lines are Google Play Services (other processes) |
| 8 | Speech offline | PASS: `voice=en-in-x-enc-local`, every queued line spoken |
| 9 | PDF exists | PASS |
| 10 | No crash | PASS |

Verdict: **offline works end to end, with one open defect** (the follow-up question can time out when it collides with a background personalised line). The fallback is safe (the pre-written line stays), but it is not yet reliable.
