/*
 * Part of Cornea. Licensed under the GNU Lesser General Public License v3.0.
 */
package dev.cornea.benchmark;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.AmbientOcclusionStatus;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.FrameTimer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11C;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;

/**
 * Flies through the same world with each shader pack and writes the frame times. This must not use any classes of Cornea
 * directly, because it also runs without it.
 */
public class BenchmarkMod implements ClientModInitializer {
    private static final Logger LOGGER = LogManager.getLogger("cornea-benchmark");
    private static final String WORLD = "benchmark";
    private static final int RENDER_DISTANCE = Integer.getInteger("cornea.benchmark.distance", 12);

    private static final String F3 = System.getProperty("cornea.benchmark.f3", "");

    private static final double X = 0.5, Y = 112, Z = 0.5;
    /** In blocks per tick. Sprinting while flying in creative mode is about 1. */
    private static final double SPEED = 0.75;

    private enum Scene {
        /** Settles down, not measured. */
        WARMUP(200),
        /** Rebuilds all chunks that are in view. */
        BUILD(120),
        STAND(200),
        TURN(240),
        FLY(360),
        /** Moves to a platform in the sky and waits until everything is there. */
        MOBS_WARMUP(140),
        MOBS(200),
        BLOCKS_WARMUP(140),
        /** Chests, signs, banners, item frames and the like. */
        BLOCKS(200),
        PARTICLES_WARMUP(140),
        PARTICLES(200),
        /** Moves through ungenerated chunks while modifying nearby blocks, to catch chunk-generation stalls. */
        CHUNKGEN(400);

        private final int ticks;

        Scene(int ticks) {
            this.ticks = ticks;
        }
    }

    private final String setup = System.getProperty("cornea.benchmark.setup", "");
    /** For example STAND,MOBS. Empty for all. */
    private final List<String> onlyScenes = Arrays.asList(System.getProperty("cornea.benchmark.scenes", "").split(","));
    private final String output = System.getProperty("cornea.benchmark.output", "");
    private final String[] packs = System.getProperty("cornea.benchmark.packs", "off").split(",");
    /** Without an output file, it only creates the world and all chunks that will be needed. */
    private final boolean prepareOnly = output.isEmpty();

    private final List<Long> frames = new ArrayList<>();
    private final List<String> results = new ArrayList<>();
    private int lastLogEnd = -1;

    /** How long the render thread waited for the graphics card. */
    public static long waitNanos;
    private static volatile long lastFrameEndNs;
    private static volatile Thread renderThread;
    private static volatile boolean watchStalls;
    private static volatile long lastDumpNs;
    private long waitStart, allocatedStart, gcStart, gcTimeStart;

    public static void onFrameEnd(long nowNs, long swapNs) {
        long prev = lastFrameEndNs;
        lastFrameEndNs = nowNs;
        if (watchStalls && prev > 0 && (nowNs - prev) >= 35_000_000L) {
            LOGGER.info("FRAME_END total={}ms swap={}ms",
                    String.format(Locale.ROOT, "%.1f", (nowNs - prev) / 1e6),
                    String.format(Locale.ROOT, "%.1f", swapNs / 1e6));
        }
    }

    private static void startWatchdog() {
        renderThread = Thread.currentThread();
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(15);
                } catch (InterruptedException e) {
                    return;
                }
                if (!watchStalls) continue;
                long now = System.nanoTime();
                long start = lastFrameEndNs;
                if (start > 0 && (now - start) >= 30_000_000L && (now - lastDumpNs) >= 80_000_000L) {
                    lastDumpNs = now;
                    StackTraceElement[] st = renderThread.getStackTrace();
                    StringBuilder sb = new StringBuilder();
                    sb.append("WATCHDOG_STALL elapsed=").append(String.format(Locale.ROOT, "%.1f", (now - start) / 1e6)).append("ms\n");
                    for (int i = 0; i < Math.min(18, st.length); i++) {
                        sb.append("  at ").append(st[i]).append('\n');
                    }
                    LOGGER.info(sb.toString());
                }
            }
        }, "StallWatchdog");
        t.setDaemon(true);
        t.start();
    }
    /** If set, the picture that the player really sees in the window is compared with the one that the game drew. */
    public static boolean checkWindow;

    private boolean worldRequested;
    private boolean done;
    private int joinTicks;
    private int pack = -1;
    private Scene scene = Scene.WARMUP;
    private int tick;
    private long buildStart;
    private final List<byte[]> pictures = new ArrayList<>();
    private final List<Long> pictureTimes = new ArrayList<>();
    private final List<Double> serverLatenciesMs = new ArrayList<>();
    private double maxServerTickMs;
    private double sumServerAvgMspt;
    private int serverSamples;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try {
                if (!done) {
                    tick(mc);
                }
            } catch (Throwable t) {
                LOGGER.error("Benchmark failed", t);
                done = true;
                mc.stop();
            }
        });
    }

    private void tick(Minecraft mc) throws Exception {
        if (!worldRequested) {
            if (mc.screen instanceof TitleScreen && mc.getOverlay() == null && ++joinTicks > 40) {
                worldRequested = true;
                joinTicks = 0;
                setOptions(mc);
                setSpeedrunF3();
                openWorld(mc);
            }
            return;
        }

        IntegratedServer server = mc.getSingleplayerServer();

        if (mc.level == null || mc.player == null || server == null) {
            return;
        }

        if (++joinTicks < 60) {
            if (joinTicks == 20) {
                setUpWorld(server);
            }
            return;
        }

        mc.getToasts().clear();

        // -Dcornea.benchmark.f3=numbers or pie
        if (!F3.isEmpty()) {
            mc.options.hideGui = false;
            mc.options.renderDebug = true;
            mc.options.renderDebugCharts = F3.equals("pie");
        }

        if (pack < 0) {
            if (mc.screen != null) {
                mc.setScreen(null);
            }
            nextPack(mc);
        }

        if (prepareOnly) {
            prepare(mc);
        } else {
            measure(mc);
        }
    }

    /** By reflection, because Pupil might not be there, or older. */
    private static void setSpeedrunF3() throws Exception {
        if (Boolean.getBoolean("cornea.benchmark.speedrunF3")) {
            Object options = Class.forName("dev.cornea.pupil.client.SodiumClientMod").getMethod("options").invoke(null);
            Object advanced = options.getClass().getField("advanced").get(options);
            advanced.getClass().getField("speedrunF3").setBoolean(advanced, true);
        }
    }

    private void setOptions(Minecraft mc) {
        mc.options.pauseOnLostFocus = false;
        mc.options.tutorialStep = TutorialSteps.NONE;
        mc.options.renderDistance = RENDER_DISTANCE;
        mc.options.entityDistanceScaling = 1.0F;
        mc.options.graphicsMode = GraphicsStatus.FANCY;
        mc.options.ambientOcclusion = AmbientOcclusionStatus.MAX;
        mc.options.renderClouds = CloudStatus.FANCY;
        mc.options.particles = ParticleStatus.ALL;
        mc.options.biomeBlendRadius = 2;
        mc.options.mipmapLevels = 4;
        mc.options.gamma = 0.5;
        mc.options.fov = 70;
        mc.options.bobView = false;
        mc.options.hideGui = true;
        mc.options.enableVsync = false;
        mc.options.framerateLimit = 260;
        mc.getWindow().updateVsync(false);
        mc.getWindow().setFramerateLimit(260);
    }

    private void openWorld(Minecraft mc) {
        if (new File(mc.gameDirectory, "saves/" + WORLD).isDirectory()) {
            mc.loadLevel(WORLD);
            return;
        }

        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), DataPackConfig.DEFAULT);
        mc.createLevel(WORLD, settings, RegistryAccess.builtin(), WorldGenSettings.makeDefault().withSeed(false, OptionalLong.of(424242L)));
    }

    private static void run(IntegratedServer server, List<String> commands) {
        server.execute(() -> commands.forEach(command ->
                server.getCommands().performCommand(server.createCommandSourceStack().withSuppressedOutput(), command)));
    }

    /** Everything is in front of the player, who looks south from the middle of the north side. */
    private static List<String> buildPlatform(Scene scene) {
        List<String> commands = new ArrayList<>();
        commands.add("kill @e[type=!player]");
        commands.add("fill -24 199 -400 24 199 -360 smooth_stone");
        commands.add("fill -24 200 -400 24 206 -360 air");

        String[] mobs = {"cow", "sheep", "pig", "chicken", "husk", "witch", "creeper", "villager", "horse", "armor_stand"};
        String[] blocks = {"chest[facing=north]", "ender_chest[facing=north]", "oak_sign[rotation=8]{Text1:'\"Pupil\"',Text2:'\"Benchmark\"'}",
                "white_banner[rotation=8]{Patterns:[{Pattern:\"cre\",Color:1},{Pattern:\"bo\",Color:4}]}", "red_shulker_box", "skeleton_skull[rotation=8]",
                "enchanting_table", "white_bed[facing=north]", "bell", "conduit[waterlogged=false]"};

        for (int row = 0; row < 12; row++) {
            for (int column = 0; column < 20; column++) {
                int x = (column - 10) * 2, z = -390 + row * 2, index = row * 20 + column;
                switch (scene) {
                    case MOBS_WARMUP:
                        String mob = mobs[index % mobs.length];
                        String armor = mob.equals("husk") || mob.equals("armor_stand")
                                ? ",ArmorItems:[{id:iron_boots,Count:1b},{id:iron_leggings,Count:1b},{id:diamond_chestplate,Count:1b,tag:{Enchantments:[{id:protection,lvl:1}]}},{id:golden_helmet,Count:1b}]" : "";
                        commands.add("summon " + mob + " " + (x + 0.5) + " 200 " + z + " {NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[180f,0f]" + armor + "}");
                        break;
                    case BLOCKS_WARMUP:
                        commands.add("setblock " + x + " 200 " + z + " " + blocks[index % blocks.length]);
                        if (row == 11) {
                            commands.add("fill " + x + " 200 -365 " + (x + 1) + " 205 -365 stone");
                            for (int y = 0; y < 5; y++) {
                                commands.add("summon item_frame " + x + " " + (200 + y) + " -366 {Facing:2b,Item:{id:" + (y % 2 == 0 ? "diamond_sword" : "oak_log") + ",Count:1b}}");
                            }
                        }
                        break;
                    case PARTICLES_WARMUP:
                        if (index % 2 == 0) {
                            commands.add("setblock " + x + " 200 " + z + " " + (index % 4 == 0 ? "campfire" : "torch"));
                        }
                        break;
                    default:
                        break;
                }
            }
        }

        return commands;
    }

    private void setUpWorld(IntegratedServer server) {
        server.execute(() -> {
            for (String command : new String[] {"gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                    "gamerule doMobSpawning false", "gamerule doFireTick false", "gamerule randomTickSpeed 0", "time set 3500",
                    "weather clear 1000000",
                    // Peaceful removes husks, witches and creepers. Without loot, the mobs of one scene leave nothing behind for the next.
                    "difficulty easy", "gamerule doMobLoot false", "gamerule doEntityDrops false", "gamerule doTileDrops false",
                    "kill @e[type=!player]"}) {
                server.getCommands().performCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
            }
        });
    }

    private void moveTo(Minecraft mc, double x, float yaw) {
        moveTo(mc, x, Y, Z, yaw);
    }

    private void moveTo(Minecraft mc, double x, double y, double z, float yaw) {
        mc.player.abilities.flying = true;
        mc.player.setDeltaMovement(0, 0, 0);
        mc.player.setPos(x, y, z);
        mc.player.yRot = yaw;
        mc.player.xRot = 20;
    }

    private void prepare(Minecraft mc) {
        // Slowly along the way, so that the server has time to generate everything
        double x = X + tick * 0.4;
        moveTo(mc, x, -90);

        if (++tick > 30 * 20 + Scene.FLY.ticks * SPEED / 0.4) {
            LOGGER.info("The world is ready");
            done = true;
            mc.stop();
        }
    }

    private void nextPack(Minecraft mc) throws Exception {
        if (++pack >= packs.length) {
            finish(mc);
            return;
        }

        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cornea") && !prepareOnly) {
            selectPack(packs[pack]);
        }

        scene = Scene.WARMUP;
        tick = 0;
    }

    /** By reflection, because Cornea might not be there. */
    private static void selectPack(String pack) throws Exception {
        Class<?> iris = Class.forName("net.coderbot.iris.Iris");
        Object config = iris.getMethod("getIrisConfig").invoke(null);
        boolean enabled = !pack.equals("off");
        config.getClass().getMethod("setShaderPackName", String.class).invoke(config, enabled ? pack : null);
        config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, enabled);
        config.getClass().getMethod("save").invoke(config);
        iris.getMethod("reload").invoke(null);

        if ((boolean) iris.getMethod("isFallback").invoke(null)) {
            throw new IllegalStateException("Could not load " + pack);
        }
    }

    private void measure(Minecraft mc) throws Exception {
        if (done) {
            return;
        }

        collectFrames(mc.getFrameTimer());

        if (tick == 0) {
            if (scene == Scene.CHUNKGEN && Boolean.getBoolean("cornea.benchmark.watchdog")) {
                if (renderThread == null) startWatchdog();
                lastFrameEndNs = System.nanoTime();
                watchStalls = true;
            } else {
                watchStalls = false;
            }
            frames.clear();
            waitStart = waitNanos;
            allocatedStart = getAllocatedBytes();
            gcStart = getGarbageCollections(false);
            gcTimeStart = getGarbageCollections(true);
            buildStart = System.nanoTime();
            pictures.clear();
            pictureTimes.clear();
            serverLatenciesMs.clear();
            maxServerTickMs = 0;
            sumServerAvgMspt = 0;
            serverSamples = 0;

            if (scene == Scene.BUILD) {
                mc.levelRenderer.allChanged();
            }
        }

        tick++;

        switch (scene) {
            case TURN:
                moveTo(mc, X, -90 + tick * 360.0F / Scene.TURN.ticks);
                break;
            case FLY:
                moveTo(mc, X + tick * SPEED, -90);
                break;
            case CHUNKGEN: {
                // Start far from the pre-generated area so the integrated server actually generates new chunks.
                double cx = 5000.5 + tick * 0.8;
                moveTo(mc, cx, 96, Z + Math.sin(tick * 0.05) * 16.0, -90 + (float) Math.sin(tick * 0.08) * 35.0F);
                IntegratedServer srv = mc.getSingleplayerServer();
                if (srv != null) {
                    sumServerAvgMspt += srv.getAverageTickTime();
                    serverSamples++;
                    for (long t : srv.tickTimes) {
                        double ms = t / 1e6;
                        if (ms > maxServerTickMs) maxServerTickMs = ms;
                    }
                    if (tick % 10 == 0) {
                        int bx = (int) Math.floor(cx) + 4;
                        int bz = (int) Math.floor(Z);
                        net.minecraft.core.BlockPos bpos = new net.minecraft.core.BlockPos(bx, 95, bz);
                        mc.particleEngine.destroy(bpos, net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
                        String block = (tick % 20 == 0) ? "oak_log" : "air";
                        long sentNs = System.nanoTime();
                        int curTick = tick;
                        srv.execute(() -> {
                            srv.getCommands().performCommand(srv.createCommandSourceStack().withSuppressedOutput(), "setblock " + bx + " 95 " + bz + " " + block);
                            double latMs = (System.nanoTime() - sentNs) / 1e6;
                            synchronized (serverLatenciesMs) {
                                serverLatenciesMs.add(latMs);
                            }
                            if (latMs >= 100.0) {
                                LOGGER.info("SERVER_LATENCY tick={} latMs={} avgMspt={}", curTick,
                                        String.format(Locale.ROOT, "%.1f", latMs),
                                        String.format(Locale.ROOT, "%.1f", srv.getAverageTickTime()));
                            }
                        });
                    }
                }
                break;
            }
            case WARMUP:
            case BUILD:
            case STAND:
                moveTo(mc, X, -90);
                break;
            default:
                moveTo(mc, 0.5, 203, -396, 0);

                // The chunks have to be loaded for this.
                if (scene.name().endsWith("_WARMUP") && tick == 60) {
                    run(mc.getSingleplayerServer(), buildPlatform(scene));
                }

                if (scene == Scene.PARTICLES) {
                    for (int i = 0; i < 40; i++) {
                        mc.level.addParticle(i % 2 == 0 ? ParticleTypes.CLOUD : ParticleTypes.FLAME, (i % 20) - 9.5, 201 + i % 4, -388 + i % 13, 0, 0.02, 0);
                    }
                }
                break;
        }

        if (scene == Scene.BUILD) {
            pictures.add(takePicture(mc));
            pictureTimes.add(System.nanoTime() - buildStart);
        }

        if (tick >= scene.ticks) {
            endScene(mc);
        }
    }

    private void endScene(Minecraft mc) throws Exception {
        watchStalls = false;
        if (scene == Scene.BUILD) {
            addResult(String.format(Locale.ROOT, "\"scene\": \"build\", \"seconds\": %.2f", findBuildTime() / 1e9));
        } else if (!scene.name().endsWith("WARMUP")) {
            addFrameResult();
        }

        if (scene == Scene.MOBS) {
            long mobs = java.util.stream.StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
                    .filter(entity -> entity != mc.player).count();
            LOGGER.info("MOBS {} of 240 are there", mobs);
        }

        if (scene == Scene.STAND || scene.ordinal() > Scene.FLY.ordinal() && !scene.name().endsWith("WARMUP")) {
            try (com.mojang.blaze3d.platform.NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget().width,
                    mc.getMainRenderTarget().height, mc.getMainRenderTarget())) {
                image.writeToFile(new File(output.replace(".json", "_" + packs[pack].replace(".zip", "") + "_" + scene.name().toLowerCase(Locale.ROOT) + ".png")));
            }
        }

        tick = 0;
        checkWindow = scene == Scene.STAND;

        do {
            if (scene.ordinal() == Scene.values().length - 1) {
                nextPack(mc);
                return;
            }
            scene = Scene.values()[scene.ordinal() + 1];
        } while ((!onlyScenes.contains("") && !onlyScenes.contains(scene.name().replace("_WARMUP", "")))
                || (onlyScenes.contains("") && scene == Scene.CHUNKGEN));
    }

    /**
     * Every 16th row of the lower half of the screen, where the terrain is. The renderers have different ideas of when they
     * are done, so look at what the player sees.
     */
    private static byte[] takePicture(Minecraft mc) {
        int width = mc.getMainRenderTarget().width, height = mc.getMainRenderTarget().height;
        mc.getMainRenderTarget().bindWrite(false);
        java.nio.ByteBuffer row = org.lwjgl.BufferUtils.createByteBuffer(width * 4);
        byte[] picture = new byte[(height / 2 + 15) / 16 * width * 4];

        for (int y = 0, i = 0; y < height / 2; y += 16, i++) {
            row.clear();
            GL11C.glReadPixels(0, y, width, 1, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, row);
            row.get(picture, i * width * 4, width * 4);
        }

        return picture;
    }

    /** The time of the first picture after which nothing but small things, such as the water animation, changed. */
    private long findBuildTime() {
        byte[] finished = pictures.get(pictures.size() - 1);
        int i = pictures.size() - 1;

        while (i > 0 && !isDifferent(pictures.get(i - 1), finished)) {
            i--;
        }

        return pictureTimes.get(i);
    }

    /** The water animation changes up to 0.6% of the pixels. */
    private static boolean isDifferent(byte[] a, byte[] b) {
        return getDifference(a, b) > 0.015;
    }

    private static double getDifference(byte[] a, byte[] b) {
        int different = 0;

        for (int i = 0; i < a.length; i += 4) {
            int difference = 0;
            for (int channel = 0; channel < 3; channel++) {
                difference += Math.abs((a[i + channel] & 0xFF) - (b[i + channel] & 0xFF));
            }
            if (difference > 60) {
                different++;
            }
        }

        return different / (a.length / 4.0);
    }

    /** The game keeps the last 240 frames, which is more than fits in a tick. */
    private void collectFrames(FrameTimer timer) {
        long[] log = timer.getLog();
        int end = timer.getLogEnd();

        if (lastLogEnd >= 0) {
            for (int i = lastLogEnd; i != end; i = (i + 1) % log.length) {
                long ns = log[i];
                frames.add(ns);
                if (scene == Scene.CHUNKGEN && ns >= 40_000_000L) {
                    LOGGER.info("STALL tick={} frameMs={}", tick, String.format(Locale.ROOT, "%.1f", ns / 1e6));
                }
            }
        }

        lastLogEnd = end;
    }

    private void addFrameResult() {
        long[] sorted = frames.stream().mapToLong(Long::longValue).sorted().toArray();
        int slow = Math.max(1, sorted.length / 100);
        double total = Arrays.stream(sorted).sum() / 1e9;
        double slowest = Arrays.stream(sorted, sorted.length - slow, sorted.length).average().orElse(0);

        int over50 = 0, over100 = 0, over250 = 0;
        for (long ns : sorted) {
            if (ns >= 50_000_000L) over50++;
            if (ns >= 100_000_000L) over100++;
            if (ns >= 250_000_000L) over250++;
        }

        double maxLat = 0, avgLat = 0;
        synchronized (serverLatenciesMs) {
            if (!serverLatenciesMs.isEmpty()) {
                for (double v : serverLatenciesMs) {
                    avgLat += v;
                    if (v > maxLat) maxLat = v;
                }
                avgLat /= serverLatenciesMs.size();
            }
        }
        double avgMspt = serverSamples > 0 ? sumServerAvgMspt / serverSamples : 0;

        addResult(String.format(Locale.ROOT, "\"scene\": \"%s\", \"frames\": %d, \"fps\": %.1f, \"low1\": %.1f, \"medianMs\": %.3f, \"maxMs\": %.1f, \"over50\": %d, \"over100\": %d, \"over250\": %d, \"avgMspt\": %.1f, \"maxServerTickMs\": %.1f, \"avgServerLatMs\": %.1f, \"maxServerLatMs\": %.1f, \"cpuMs\": %.3f, \"allocatedKb\": %d, \"gcs\": %d, \"gcMs\": %d",
                scene.name().toLowerCase(Locale.ROOT), sorted.length, sorted.length / total, 1e9 / slowest,
                sorted[sorted.length / 2] / 1e6, sorted[sorted.length - 1] / 1e6,
                over50, over100, over250,
                avgMspt, maxServerTickMs, avgLat, maxLat,
                (total * 1e3 - (waitNanos - waitStart) / 1e6) / sorted.length, (getAllocatedBytes() - allocatedStart) / 1024 / sorted.length,
                getGarbageCollections(false) - gcStart, getGarbageCollections(true) - gcTimeStart));
    }

    /** @return how often the game was stopped to clean up memory, or for how many milliseconds */
    private static long getGarbageCollections(boolean time) {
        return java.lang.management.ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(gc -> time ? gc.getCollectionTime() : gc.getCollectionCount()).sum();
    }

    /** Called just before the window shows a new frame. */
    public static void checkWindow() {
        checkWindow = false;
        com.mojang.blaze3d.pipeline.RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        int width = target.width, height = target.height, different = 0, worst = 0;
        java.nio.ByteBuffer[] pictures = {org.lwjgl.BufferUtils.createByteBuffer(width * height * 4), org.lwjgl.BufferUtils.createByteBuffer(width * height * 4)};
        org.lwjgl.opengl.GL30C.glBindFramebuffer(org.lwjgl.opengl.GL30C.GL_READ_FRAMEBUFFER, 0);
        GL11C.glReadPixels(0, 0, width, height, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, pictures[0]);
        org.lwjgl.opengl.GL30C.glBindFramebuffer(org.lwjgl.opengl.GL30C.GL_READ_FRAMEBUFFER, target.frameBufferId);
        GL11C.glReadPixels(0, 0, width, height, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, pictures[1]);
        org.lwjgl.opengl.GL30C.glBindFramebuffer(org.lwjgl.opengl.GL30C.GL_READ_FRAMEBUFFER, 0);
        long sum = 0;

        for (int i = 0; i < width * height * 4; i++) {
            if (i % 4 != 3) {
                int difference = Math.abs((pictures[0].get(i) & 0xFF) - (pictures[1].get(i) & 0xFF));
                different += difference > 0 ? 1 : 0;
                worst = Math.max(worst, difference);
                sum += pictures[0].get(i) & 0xFF;
            }
        }

        LOGGER.info("WINDOW {}x{}: {} of {} values differ, by {} at most, average brightness {}", width, height, different, width * height * 3, worst, sum / (width * height * 3));
    }

    /** By the render thread. */
    private static long getAllocatedBytes() {
        return ((com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean())
                .getThreadAllocatedBytes(Thread.currentThread().getId());
    }

    private void addResult(String values) {
        String result = "{\"setup\": \"" + setup + "\", \"pack\": \"" + packs[pack] + "\", " + values + "}";
        LOGGER.info("RESULT {}", result);
        results.add(result);
    }

    private void finish(Minecraft mc) throws Exception {
        done = true;
        String info = String.format(Locale.ROOT, "\"renderer\": \"%s\", \"gl\": \"%s\", \"java\": \"%s\", \"framebuffer\": \"%dx%d\", \"renderDistance\": %d",
                GL11C.glGetString(GL11C.GL_RENDERER), GL11C.glGetString(GL11C.GL_VERSION), System.getProperty("java.version"),
                mc.getWindow().getWidth(), mc.getWindow().getHeight(), RENDER_DISTANCE);
        Files.write(new File(output).toPath(), ("{" + info + ", \"results\": [\n" + String.join(",\n", results) + "\n]}\n").getBytes(StandardCharsets.UTF_8));
        mc.stop();
    }
}
