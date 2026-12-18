# 0.2.0: speed, and Pupil without Cornea

Measured on 2026-12-18 on a MacBook Pro (M4, 10-core GPU, 16 GB, macOS 27.0.1, on power) at 2560x1440 pixels. Java 8, 3 GB, Fancy
graphics, 12 chunks, V-Sync off, shaders off. Every setup loads the same saved world. Two runs each, in turns; they differ by 6% at
most. Average FPS, and in brackets the average of the slowest 1% of the frames. **Windows has not been measured.**

| | Minecraft | Cornea 0.1.0 | Cornea 0.2.0 | Pupil 0.2.0 alone |
| --- | --- | --- | --- | --- |
| Standing | 255 (103) | 270 (138) | 522 (180) | 525 (199) |
| Turning around | 256 (96) | 278 (110) | 485 (151) | 485 (147) |
| Flying | 282 (92) | 294 (95) | 593 (157) | 598 (155) |
| 240 mobs | 124 (68) | 239 (78) | 527 (184) | 535 (198) |
| 240 chests, signs, banners, ... | 225 (118) | 338 (126) | 636 (212) | 640 (218) |
| Campfires and particles | 296 (124) | 338 (107) | 653 (210) | 642 (142) |

With shader packs there is much less to gain, because the graphics card is busy with the pack: skipping the outlines made BSL 10.1.3
3.5% faster. 0.1.0 and 0.2.0 have not been compared with packs in this benchmark.

## What made the difference

Each change was measured by running the versions in turns, and only kept if it helped.

| Change | Gain |
| --- | --- |
| Chunks: one draw call for all visible sections in an area of 8x4x8 | 13 to 32%, one run each, with the benchmark from before 2026-12-18 |
| cornea-glcore: small shaders instead of one that can do everything | 8 to 25% |
| No full-screen picture for glowing outlines if nothing glows | 27 to 31% |
| Copy the picture to the window, and don't clear the window first. Not with shader packs, because some frames then took twice as long | about 20% on top |
| Batched entity rendering, also without Cornea | mobs in Pupil alone: 212 to 441 FPS |
| Faster sort, cached render types, direct writer for enchanted models, light of particles once per tick | 3 to 9% each in their scene |
| Matrices and vertex writers are used again | 60% less garbage with mobs, less than half the time in pauses |

Tried and dropped, because they didn't help: flat arrays for model boxes, marking sprites once per item, fewer but larger terrain parts,
cached wrappers and entity lists in Cornea.

## Speedrun F3

Makes the numbers and the pie chart of the F3 screen like in Minecraft without mods, off by default. Same world and places, near a
stronghold, a fortress and a bastion, and a spawner with six chests behind a wall:

| | Minecraft | Off | On |
| --- | --- | --- | --- |
| `E:`, bastion behind walls | 34 | 1 | 33 |
| `E:`, stronghold behind walls | 10 to 23 | 0 to 3 | 10 to 23 |
| `C:`, fortress | 583 to 730 | 177 to 227 | 583 to 833 |
| Pie chart: block entities, with the spawner | 73% | 56% | 71% |
| Pie chart: block entities, without | 7 to 11% | 15 to 23% | 8 to 12% |

Average FPS, two runs each:

| | Standing, off / on | Flying, off / on | 240 mobs, off / on |
| --- | --- | --- | --- |
| F3 closed | 485 / 511 (one run was disturbed) | 589 / 589 | 497 / 512 |
| F3 open | 469 / 387 | 523 / 485 | 443 / 431 |
| Pie chart open | 438 / 380 | 511 / 469 | 396 / 186 |

## Checks

- `all-packs.jpg`: all five packs and shaders off, as the packaged jar with Loader 0.20.1. 0 GL errors, 32 of 32 feature tests, also with
  Pupil turned off. Compared with 0.1.0 in the same world: only rain, water, clouds and flames differ.
- What the window shows is exactly what the game drew (0 of 11 million values differ).
- Flying 2400 blocks: the terrain memory goes up and down between 43 and 119 MB.
- `pupil-alone-settings.jpg`: Pupil without Cornea.
- Fixed: far chunks stayed invisible after thick fog went away, for example after leaving the End, until the player moved. 0.1.0 and
  Sodium 0.2.0 have this too.

`json/` has the raw results. The benchmark before 2026-12-18 ran in Peaceful, where a third of the mobs disappeared, so its "mobs"
and "blocks" numbers can't be compared with these.
