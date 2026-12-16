# Cornea

Shader packs for **Minecraft 1.16.1** on Fabric, on both macOS (Apple Silicon) and Windows. Cornea is an unofficial port of
[Iris](https://github.com/IrisShaders/Iris) 1.4.5, with the shader pack features of Iris 1.5 to 1.7.6 added.

![Mellow in the Shader Packs tab](docs/evidence/m5/shader-packs.jpg)

> Cornea is **not affiliated with or endorsed by IrisShaders or CaffeineMC**. Please don't report problems with it to them.

## Status

A personal project in development. There are no downloads, only the source code.

- **macOS (M4):** Complementary Reimagined, BSL, MakeUp, Solas and Mellow work.
- **Windows:** not tested yet.
- **Not possible on macOS:** compute shaders, shader storage buffers and custom images, because its OpenGL stops at 4.1. If a
  setting of a pack needs them, Cornea leaves it out and says so.

## Parts

| Repository | What it does |
| --- | --- |
| **cornea** | Loads and runs shader packs |
| [pupil](https://github.com/ArtGreyGod/pupil) | Faster chunk rendering and the settings menu, a backport of Sodium 0.2.0 |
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

[LGPL-3.0-only](LICENSE). See [NOTICE](NOTICE) for credits.
