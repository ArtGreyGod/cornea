# Testing Cornea on Windows

Thanks for helping! Cornea was made on a Mac, and nobody has played it on Windows yet. This takes about 40 minutes. If
something doesn't work, that's useful: write it down and go on with the next step.

You need Windows 10 or 11, a Minecraft Java account, and a graphics card from about the last ten years.

## 1. Install

1. Update your graphics driver (NVIDIA, AMD or Intel).
2. Install [Prism Launcher](https://prismlauncher.org/download/windows/) and sign in. It keeps this test away from your
   normal Minecraft.
3. Click **Add Instance**, choose version **1.16.1**, and on the right choose **Fabric**. Click **OK**. If Prism offers to
   download Java, say yes.
4. Download `cornea-….jar` and `cornea-feature-test.zip` from the [releases page](https://github.com/ArtGreyGod/cornea/releases).
5. Select the instance and click **Edit**. Under **Mods**, click **Add File** and choose the jar. Don't add other mods: Sodium,
   Iris and OptiFine don't work together with it, and Fabric API isn't needed.
6. Click **Folder** to open the instance. Put the shader packs into `minecraft\shaderpacks` (create it if it isn't there), as
   ZIP files:
   - `cornea-feature-test.zip`
   - [BSL](https://modrinth.com/shader/bsl-shaders)
   - [Complementary Reimagined](https://modrinth.com/shader/complementary-reimagined)
   - [MakeUp Ultra Fast](https://modrinth.com/shader/makeup-ultra-fast-shaders)
   - [Mellow](https://modrinth.com/shader/mellow)
   - [Solas](https://modrinth.com/shader/solas-shader)

## 2. Test

Take screenshots with **F2**. For each line, write down **OK**, or what went wrong.

**Without shaders**

- [ ] The game starts, and the title screen looks normal.
- [ ] Create a new Creative world. Blocks, water, clouds, your hand and the inventory look normal.
- [ ] Press **F3** and take a screenshot. It shows your graphics card and the FPS.
- [ ] Fly around for two minutes. No holes in the world, no flickering, no crash.
- [ ] **Options → Video Settings**: click through all four tabs on the left. Switch fullscreen on and off.
- [ ] Summon a few mobs and make them glow: `/summon cow`, `/summon villager`, then `/effect give @e glowing 60`. Each has a white
      outline that also shows through walls. It goes away with `/effect clear @e`.
- [ ] Make the window smaller and bigger. The picture always fills all of it, without old parts or black areas.

**The test picture.** This shows with colored squares which shader features work. Each square needs something to look at, so build
this small scene first:

1. Create a second Creative world. Under **More World Options**, choose **World Type: Superflat**.
2. Stand on the ground, don't fly. Copy these commands into the chat, one at a time:

   ```
   /gamerule doMobSpawning false
   /time set 3500
   /tp @s ~ ~ ~ 0 8
   /setblock ~3 ~ ~5 chest
   /setblock ~2 ~ ~2 torch
   /setblock ~-4 ~1 ~5 oak_leaves[persistent=true]
   /summon cow ~-2 ~ ~5 {NoAI:1b}
   /summon sheep ~ ~ ~5 {NoAI:1b}
   /summon armor_stand ~1.5 ~ ~5 {ArmorItems:[{id:iron_boots,Count:1b},{id:iron_leggings,Count:1b},{id:diamond_chestplate,Count:1b},{id:golden_helmet,Count:1b}]}
   /summon item ~3 ~ ~4 {Item:{id:diamond,Count:1b},Age:-32768,PickupDelay:32767}
   ```

- [ ] **Video Settings → Shader Packs**: select "cornea feature test", then **Done**. Without moving, take a screenshot. All squares at
      the top should be green. Red means that this feature is broken, or that something from the list above isn't in view.

**Shader packs.** For each of the other five packs:

- [ ] Select it and click **Done**. Take one screenshot during the day, and one at night next to a torch (`/time set day`,
      `/time set midnight`).
- [ ] Look at water, and go through a Nether portal and back.
- [ ] Select the pack, click **Settings**, change something, and click **Apply**.

**Only possible on Windows.** Macs can't do these, so they have never been tried at all:

- [ ] Mellow: **Settings → Terrain & Lighting → Colored Lights → Voxelised**. Place torches and other lights at night.
- [ ] BSL: **Settings → Lighting → Multi-Colored Blocklight → On**. The same.
- [ ] If a pop-up says that a setting isn't supported, take a screenshot of it.

**Pupil without Cornea.** Pupil makes the game faster, and also works on its own:

- [ ] Close the game. In Prism, under **Mods**, turn off Cornea and add `pupil-….jar` from the
      [releases page](https://github.com/ArtGreyGod/pupil/releases).
- [ ] The game starts. **Options → Video Settings** shows "Pupil" at the top left, and three tabs.
- [ ] Fly around in the world from before for two minutes, and press **F3** for a screenshot. No holes, no flickering.
- [ ] If something is wrong: **Performance → Use Chunk Multi-Draw** off. Write down whether that fixes it.

## 3. Send back

1. Your notes, and the name of your graphics card.
2. The screenshots, from the `minecraft\screenshots` folder.
3. The file `minecraft\logs\latest.log`. If the game crashed, also the newest file in `minecraft\crash-reports`.

Send them to the person who asked you, or open an [issue](https://github.com/ArtGreyGod/cornea/issues). The log can contain your
Windows user name and your Minecraft name. Issues are public, so remove them first if you mind.

**If the game doesn't start:** in Prism, click **Launch** again, and copy everything from the log window that opens. That is the most
important thing to send.
