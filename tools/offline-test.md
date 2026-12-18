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

_Filled in after each run; see below._
