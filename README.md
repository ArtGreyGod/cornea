# Cornea

Shader packs for **Minecraft 1.16.1** on Fabric, on both macOS (Apple Silicon) and Windows. Cornea is an unofficial port of
[Iris](https://github.com/IrisShaders/Iris) 1.4.5, with the shader pack features of Iris 1.5 to 1.7.6 added.

![Mellow in the Shader Packs tab](docs/evidence/m5/shader-packs.jpg)

> Cornea is **not affiliated with or endorsed by IrisShaders or CaffeineMC**. Please don't report problems with it to them.

## Status

This is a beta.

- **Same download for macOS and Windows:** there is only one Cornea jar (`cornea-glcore` is always built in and used on both systems). It requires a GPU supporting **OpenGL 4.1 or newer** — macOS gets OpenGL 4.1 Core, while Windows and Linux automatically get the highest core profile the driver supports (up to OpenGL 4.6).
- **macOS (M4):** Complementary Reimagined, BSL, MakeUp, Solas and Mellow work.
- **Windows:** it builds, but nobody has played it yet. [You can help to test it](docs/windows-test.md).
- **Not possible on macOS:** compute shaders, shader storage buffers and custom images, because macOS OpenGL stops at 4.1. If a
  setting of a pack needs them, Cornea leaves it out and says so. On Windows/Linux GPUs with OpenGL 4.3+, those features are available with the same jar.

## Installing

1. Make an instance with Minecraft **1.16.1** and **Fabric**, for example in [Prism Launcher](https://prismlauncher.org).
2. Put the jar from the [releases page](https://github.com/ArtGreyGod/cornea/releases) into its `mods` folder. Nothing else is
   needed. It doesn't work together with Sodium, Iris or OptiFine.
3. Put shader packs into `shaderpacks`, and choose one in **Options → Video Settings → Shader Packs**.

**Macs with Apple Silicon:** in Prism, change the version of LWJGL 3 to **3.3.1** (Edit → Version), and use a Java 8 for ARM, such as
[Azul Zulu](https://www.azul.com/downloads/?version=java-8-lts&os=macos&architecture=arm-64-bit&package=jdk).

**Avoid chunk-generation stutters (Java garbage collection):** if you use **Java 8** in a launcher that leaves Java arguments empty (such as Prism Launcher), Java 8 defaults to its older Parallel garbage collector, which can cause noticeable 250–500 ms pauses while generating new chunks. You can fix this in either of two ways:

- **Add G1GC flags** in your launcher's Java arguments (in Prism: **Edit → Settings → Java → Java arguments**):
  ```text
  -XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=32M
  ```
- **Or use a newer Java version** (Java 11 or newer, such as Java 17; in Prism, enable **Skip Java compatibility checks** under **Settings → Java** if prompted). Newer Java versions use G1GC by default and have significantly better garbage collection out of the box without needing custom flags.

## Speed

Without shaders, on an M4 at 2560x1440 pixels, it has about twice the frame rate of Minecraft without mods, and four times with 240
mobs in view (124 and 527 FPS). Pupil also eliminates lighting and chunk-rebuild stalls when loading new chunks, cutting worst-frame
spikes by two thirds and raising 1% low FPS by over 50% at render distance 16. Not measured on Windows yet.
[All measurements](docs/evidence/0.2.0/README.md).

## Parts

| Repository | What it does |
| --- | --- |
| **cornea** | Loads and runs shader packs |
| [pupil](https://github.com/ArtGreyGod/pupil) | Makes the game faster, and the settings menu. Based on Sodium 0.2.0, and also works alone |
| [cornea-glcore](https://github.com/ArtGreyGod/cornea-glcore) | Runs Minecraft 1.16.1 on an OpenGL 4.1 core context |

## Building

You need a Java 21 JDK to run Gradle and a Java 8 JDK to compile. Put all three repositories next to each other:

```sh
git clone https://github.com/ArtGreyGod/cornea-glcore
git clone https://github.com/ArtGreyGod/pupil
git clone https://github.com/ArtGreyGod/cornea
cd cornea
./gradlew build
```

The mod is `build/libs/cornea-<version>.jar`. It contains the other two.

How it was tested is in [docs/evidence](docs/evidence).

## Credits

Most of this code was written by the Iris contributors (coderbot, IMS212, Justsnoopy30, FoundationGames and others). The first
Iris commit in the history is an unchanged import of Iris 1.4.5, so `git diff` shows everything that is different.

## License

[LGPL-3.0-only](LICENSE). See [NOTICE](NOTICE) for credits, and [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) for the
libraries inside the jar.
