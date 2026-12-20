# Show & Learn: point at a fan, ask, and learn in AR (plan)

Status: **plan, being implemented** (2026-12-20). Same approach as the chemistry and pendulum AR: CameraX picture behind, a Compose Canvas overlay on top, gyro anchoring (`GyroAnchor`), touch and optional MediaPipe hands (`HandsPort`). No ARCore. First object: **the fan** (content pack `content/showlearn/ceiling-fan.json`). Universal Show & Learn is out of scope for now.

## 1. What the student does

1. **Scan.** Home → "Show & Learn". The camera opens with almost nothing on screen: a small hint ("Point at a fan") and a live "looking" ring. The phone watches the picture a few times a second.
2. **Spotted.** When the phone is sure it sees a fan (several frames in a row agree), the ring turns green, it says "Fan spotted", and it keeps a still of that moment. A small input bar slides up: a text box, a **mic** button and a send button, plus three quick questions ("How does it work?", "Why does it make wind?", "What is inside the motor?").
3. **Ask.** The student types or speaks a question (speech turns into text; it can be edited before sending). Sending is allowed with an empty box too (it then teaches "how it works").
4. **Teach.** The input bar and every other card go away. The AR lesson builds itself over the real fan, anchored where the fan was when the question was sent:
   - a scanning pulse, then **labels for each part** (blades, motor housing, blade holders, downrod, canopy) pop in one by one with leader lines;
   - **ghost blades** spin over the real fan and **air particles** stream downward to show the push;
   - an **X-ray of the motor** slides in beside it: copper coils that stay still, the outer rotor that spins, bearings, the fixed shaft and the capacitor;
   - a **caption strip** walks through the five "how it works" steps, each one highlighting its part and read aloud;
   - the **answer card** shows the student's own question and the tutor's answer as it streams, with its source badge ("AI on your phone", or "From the fan lesson" when no AI is available);
   - a **quick check** of 3 questions at the end.
5. The student can turn the phone (the lesson stays on the fan), drag the lesson to line it up with the real fan, pinch to resize, tap a label to read its fact, or pinch a label with their hand. "Ask again" brings the input bar back; "Scan again" returns to step 1.

If no fan is recognised after 8 seconds, a chip appears: "This is a fan, teach me", plus the honest note that only fans are taught for now. The flow never dead-ends.

## 2. How each part works

| Part | How | Where |
|---|---|---|
| Fan detection | MediaPipe **ImageClassifier**, EfficientNet-Lite0 (ImageNet; class "electric fan"), on copied camera frames, about 4 times a second, CPU | `ai/vision` `ObjectSpotter` + `MediaPipeObjectSpotter` |
| "Sure it is a fan" | Pure, tested vote over the last 6 results: 3 must have "electric fan" in the top 3 with a score of at least 0.10 | `ai/vision` `SpotVoter` |
| Frames to two consumers | One camera binding; frames go to the spotter while scanning and to hand tracking while teaching | `platform/ar` `RoutedFrames` |
| Still of the moment | The preview's current picture, kept in memory for the session only, never saved or sent | AR screen |
| Voice question | Android on-device speech recognition through `platform/speech` `SpeechInput`; partial words fill the box | ViewModel |
| Answer | Same on-device-first tutor as the chapters: router (`FollowUpQuestion`), Gemma loads itself if needed, cloud if configured, grounded in the fan pack; a number check rejects numbers that are not in the pack; when no AI answers, the best matching pack passage is shown, labelled | `domain/showlearn` `ObjectTutor` |
| Lesson content | The full pack: parts with roles and boxes, X-ray parts with motion, steps, links, quiz | `domain/showlearn` `ObjectLesson` (parsed and validated) |
| AR drawing | Callouts, ghost rotor, airflow particles (pre-allocated), X-ray cutaway, step highlight | `platform/ar` `FanArt.kt`, `FanArScreen.kt` |
| Anchoring | Game rotation vector; the lesson centre is stored as a world direction at the moment of asking | `GyroAnchor` (reused) |
| Hands | Optional pinch on a label (forgiving radius, as D-067) | `HandsPort` (reused) |
| Read aloud | Steps and the answer through `Speaker` | ViewModel |

## 3. Honest limits

- The classifier was trained on ImageNet "electric fan" pictures (mostly table and pedestal fans). Ceiling fans seen from below may score lower; the vote threshold is a design value to tune on real fans, and the manual chip covers misses.
- The classifier does not give a box, so the lesson is anchored at the centre of the screen where the student pointed, then can be dragged to line up.
- The answer is grounded in the fan pack, not computed from the photo. The still is used to confirm the object and is shown as a thumbnail; it is not sent anywhere (a cloud server could take it later, through the existing `/vision/showlearn` path).
- The model file is provisioned separately (like the hand model), checked by SHA-256, and not in the APK or git. Licence review is pending before release.

## 4. Build steps

1. Pack model and parser (`ObjectLesson`, `ObjectLessons.find(label)`), tests.
2. `ObjectSpotter` API, MediaPipe implementation, `SpotVoter` with tests; app adapter `VisionSpotPort`.
3. `RoutedFrames` frame switch.
4. `ObjectTutor` (device, cloud, pack passage), tests.
5. `ShowLearnViewModel` (scan → ask → teach, voice, read aloud, steps, quiz), tests.
6. `FanArt` and `FanArScreen` (camera + overlay + input bar + teach timeline + hands).
7. Navigation: Home "Show & Learn" opens the new screen; the old ARCore stage stays under Settings tools.
8. Provision the model on the phone, run on the OnePlus, log the decision.
