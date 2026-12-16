# M6: speed

Measured on 2026-12-16 with `tools/benchmark.py` on a MacBook Pro (M4, 10-core GPU, 16 GB, macOS 27.0.1, on power). Java 8, 3 GB,
Fancy graphics, 12 chunks render distance, V-Sync off. Every setup loads the same saved world. "Minecraft" is unmodified 1.16.1
except for the benchmark itself. "Pupil off" is Cornea with the chunk rendering of vanilla.

Average FPS. In brackets, the average of the slowest 1% of the frames.

## Shaders off

| 2560x1440 pixels, 2 runs | Minecraft | Cornea | Cornea, Pupil off |
| --- | --- | --- | --- |
| Standing | 239 (102) | 246 (122) | 141 (68) |
| Turning around | 241 (94) | 259 (113) | 158 (68) |
| Flying | 253 (91) | 280 (94) | 154 (64) |
| Rebuilding everything in view | 0.7 s | 0.1 s | 0.5 s |

| 1280x720 pixels, 1 run | Minecraft | Cornea | Cornea, Pupil off |
| --- | --- | --- | --- |
| Standing | 337 (141) | 428 (166) | 172 (92) |
| Turning around | 371 (134) | 457 (179) | 193 (88) |
| Flying | 351 (119) | 464 (131) | 187 (69) |

- At full size, the GPU is the limit, so Pupil only gains 3 to 11%. With fewer pixels it gains 23 to 32%.
- The claim that Sodium is slower than vanilla on Apple chips (`spec.md`) is not true for this setup.
- With Pupil off, Cornea is slower than Minecraft: every chunk section is a separate draw call through the fixed-function
  emulation. It is only meant for finding bugs.

## With shader packs

2560x1440 pixels, default settings, 2 runs. Minecraft can't run them.

| | Cornea | Cornea, Pupil off |
| --- | --- | --- |
| MakeUp Ultra Fast 9.3h | 72 to 76 | 62 to 69 |
| BSL 10.1.3 | 43 to 49 | 40 to 46 |
| Complementary Reimagined r5.6.1 | 33 to 37 | 32 to 35 |

The "build" times in the JSON files are not usable with shader packs, because moving clouds and leaves change the picture.

## What this found

- **Fog was wrong with Pupil off**, and slightly wrong for clouds and entities with it: it used the depth instead of the distance
  (`view-pupil-off-before-fog-fix.jpg`). Fixed in cornea-glcore.
- cornea-glcore uploaded all uniforms again for each draw. Now only the ones that changed, which made "Pupil off" 12 to 22% faster.

`release-0.1.0.jpg` shows the last build before 0.1.0 in all scenes: shaders off, MakeUp, BSL, Complementary, Solas, Mellow. 0 GL errors, and
all 32 feature tests pass. After it, only a crash at startup (if the last used pack was deleted) was fixed. Not measured yet: Windows.
