# M5: settings redesign

The owner chose option A of `docs/design/m5/` on 2026-12-16: tabs on the left, one color per tab, no donation button, and
animated switches and sliders. These pictures are from the packaged jar (Loader 0.20.1, macOS, 0 GL errors).

- `general`, `quality`, `performance`, `shader-packs`: the four tabs. `pack-settings*`: the settings of a pack.
- `small-window`: 640x480 (320x240 GUI pixels), the smallest size that Minecraft's menus are made for.
- `title-screen`: without a world. `message`: the pop-up for settings that don't work.
- `animation-frames`: a switch and a slider in three frames after a click.

Take new ones with `runM3ProductionCapture -Pm3TestSettings=true "-Pm3Packs=Mellow v3.5.1.zip" -Pm3ApplyOptions=SMAA=true`.
The vanilla fallback (Pupil turned off) was checked too; it only has the Shader Packs tab.
