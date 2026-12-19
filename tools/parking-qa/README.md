# Opt-in native parking and placement QA

Run with Java 21 and a working GL display (software Mesa/Xvfb is supported):

```
./gradlew -I tools/parking-qa/parking.gradle runClient --max-workers=1 -Dorg.gradle.parallel=false
./gradlew -I tools/parking-qa/parking.gradle runClient -PqaParkingReopen=true --max-workers=1 -Dorg.gradle.parallel=false
```

The first run creates a disposable flat world, uses actual Hammer/parking review/confirmation and Roller widgets, commits through the integrated server, checks live lane targeting/ghost cancel, edits a lot and undoes that edit, then saves. The second run opens that world and checks persistence and dimension isolation/resynchronization. They create status receipts and native screenshots in output; require both PASSED status and successful process exit. Screenshot captures are actual Minecraft frames, not concept art. *ClientQA classes are excluded from production JARs by the existing Gradle rule.

Other retained native suites: tools/gallery-qa/gallery.gradle and tools/paint-qa/pavement.gradle. No shader pack or physical OS IME is installed by this test.
