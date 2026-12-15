# M4 evidence: Iris 1.5 to 1.7.6

Taken on an Apple M4 (OpenGL 4.1 Metal, macOS 27), seed 424242, 2560x1440.

- `pupil/`: the packaged jar on Fabric Loader 0.20.1 (`runM3ProductionCapture`).
- `vanilla-fallback/`: the same scenes without Pupil (`runM3VanillaFallbackCapture`).
- `overview.jpg`: one row per pack (Complementary Reimagined r5.6.1, Solas V3.1c, Mellow v3.5.1, MakeUp Ultra Fast 9.3h,
  BSL 10.1.3, shaders off), one column per scene (day, sunset, night, rain, entities, underwater, nether, end).
- `feature-test.jpg`: the tiles of `src/testpack/cornea-feature-test`, all 32 pass. `report.json` has the results by name.
- `1.5/`: the state after the 1.5 features alone.

0 OpenGL errors in both runs. Not tested here: compute shaders, SSBOs and custom images (they need OpenGL 4.2 or 4.3, which
macOS doesn't have), and Windows.
