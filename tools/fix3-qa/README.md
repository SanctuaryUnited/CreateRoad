# Phase 1 Fix 3 regression evidence

Run `./gradlew test --tests '*MarkingSurfaceRegressionTest'` with Java 21.

The 16 cases cover default white-edge intrusion at six angles, explicit outer-edge styles at six patterns, sliver-triangle interpolation and sloped draping at three world offsets. Baseline XML files in evidence retain the actual failing outputs before their respective corrections. Passing results for the current source are under docs/phase1-fix3-validation/unit after packaging.

Native fixture sources are in tools/native-qa; exact Youer QA instructions are in tools/youer-qa. They are opt-in tools, excluded from the production JAR. These tests do not prove that the exact uploaded world or Complementary shaders work. Short steep ramp seams remain documented in docs/PHASE1_FIX3_TEST_RESULTS.md.
