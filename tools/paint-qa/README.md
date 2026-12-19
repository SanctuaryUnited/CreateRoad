# Native paint workflow QA

Java 21 and a working OpenGL display are required. This opt-in code is excluded from the distributable JAR.

Run `./gradlew -I tools/paint-qa/pavement.gradle runClient`, then repeat with `-PqaReopen=true`. Require successful process exits plus tools/paint-qa/output/pavement.status and reopen.status starting PASSED.

The base road is seeded into the integrated server. The harness uses actual native screens/widgets and queued edits for a lane section, new arrow, Japanese text, independent edge, preset I/O, crosswalk, Cancel, UI Undo/Redo and a sloped Hammer taper. It saves/reopens the world and checks a Nether round trip. It waits for required GPU buffers before final world captures. Text is set programmatically through EditBox; no OS IME or real-user mouse playtest is claimed. Screenshots use vanilla rendering. Prior failed harness runs were corrected; current results are in docs/paint-update-validation.

Dev3 adds two seeded eight-lane arrow boards, one forward and one reverse, for all eight symbols. These are visual fixtures, not proof of UI construction of the boards. The normal queued paint/transition workflow and reopen/dimension assertions still run.
