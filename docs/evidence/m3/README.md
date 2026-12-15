# M3 evidence

Taken with the packaged release jar (`./gradlew runM3ProductionCapture -PproductionLoaderVersion=0.20.1`) on an Apple M4,
OpenGL 4.1 Metal, Java 8, at 2560x1440, and scaled down to 1280x720. `pupil/` uses the Pupil chunk renderer,
`vanilla-fallback/` has `usePupilRenderer=false` in `config/cornea.properties`. `report.json` records the active pipeline
per scene: `DeferredWorldRenderingPipeline` means that the shader pack was really in use.

The fps values come from an automated run with v-sync on and GL error checking enabled. They are not a benchmark.
