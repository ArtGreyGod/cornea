package dev.cornea.capture;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.platform.NativeImage;
import dev.cornea.glcore.gl.GlCoreContext;
import dev.cornea.pupil.client.SodiumClientMod;
import dev.cornea.pupil.client.render.SodiumWorldRenderer;
import dev.cornea.pupil.client.gui.options.control.ControlElement;
import dev.cornea.pupil.client.util.Dim2i;
import dev.cornea.pupil.client.gui.SodiumOptionsGUI;
import dev.cornea.pupil.client.gui.widgets.FlatButtonWidget;
import net.coderbot.iris.Iris;
import net.coderbot.iris.colorspace.ColorSpace;
import net.coderbot.iris.gui.FeatureMissingErrorScreen;
import net.coderbot.iris.gui.option.IrisVideoSettings;
import net.coderbot.iris.config.CorneaRuntimeSettings;
import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.shaderpack.option.OptionSet;
import net.coderbot.iris.shaderpack.option.menu.OptionMenuContainer;
import net.coderbot.iris.shaderpack.option.menu.OptionMenuElementScreen;
import net.coderbot.iris.shaderpack.option.menu.OptionMenuOptionElement;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.Version;
import org.lwjgl.glfw.GLFW;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Development-only automated screenshot and chunk-rebuild soak harness for M3 (Pupil).
 */
public final class M3CaptureMod implements ClientModInitializer {
    private static final Logger LOGGER = LogManager.getLogger("cornea-m3-capture");
    private static final String WORLD_FOLDER_NAME = "cornea_m3_world";
    private static final long WORLD_SEED = 424242L;
    private static final String GUIDE = System.getProperty("cornea.m3Guide");
    /** The world of an earlier run. A new one has its trees in other places each time, so pictures can't be compared. */
    private static final String SAVED_WORLD = System.getProperty("cornea.m3World");
    private static final String STATIONS_FILE = "cornea-stations.txt";

    private enum Phase {
        WAIT_TITLE_SCREEN, CREATE_WORLD, WAIT_WORLD_JOIN, BUILD_STATIONS, WAIT_BUILD_SETTLE, SETTINGS, SELECT_PACK, SCENES, SWEEP, APPLY, FINISH, DONE
    }

    private enum Scene {
        MENU, DAY, SUNSET, NIGHT, RAIN, ENTITIES, UNDERWATER, NETHER, END,
        /** Layers of water, stained glass and ice behind each other, across several of Pupil's regions. */
        TRANSLUCENT,
        /** Entities with an outline that is visible through walls. */
        GLOWING,
        /** The inventory with block items (a chest) and chat text with shadows, drawn over the world. Only runs if it's asked for. */
        INVENTORY,
        /**
         * Blocks change every tick through the server, as when other players build, and end as air. Whatever is still
         * drawn afterwards is a stale mesh. Only runs if it's asked for.
         */
        CHURN,
        /** Like {@link #CHURN}, but the player leaves until the chunks unload, and the cubes become air meanwhile. */
        CHURN_AWAY,
        /** Flies far through new terrain and back again, to see whether memory is freed. Only runs if it's asked for. */
        FLIGHT
    }

    private static final int FLIGHT_TICKS = 800;

    private static final int TRANSLUCENT_Y = 180;
    /** Only these, for example END,TRANSLUCENT. With several times the same pack, this finds problems that come and go. */
    private static final List<String> ONLY_SCENES = System.getProperty("cornea.m3Scenes", "").isEmpty()
            ? Collections.emptyList() : Arrays.asList(System.getProperty("cornea.m3Scenes").split(","));

    /** Each entry is a zip name in the shaderpacks folder, or "off". */
    private String[] packs;
    private int packIndex = 0;
    private int sceneIndex = 0;
    private static final String FEATURE_TEST_PACK = "cornea-feature-test";
    private final List<String> sceneReports = new ArrayList<>();
    private final List<String> featureReports = new ArrayList<>();

    private final List<Map<String, String>> sweepSteps = new ArrayList<>();
    private int sweepIndex;
    private int sweepFailures;

    private final List<NativeImage> animationFrames = new ArrayList<>();

    private boolean titleScreenMenuDone;
    private float lastFrameTime = -1;
    private File outputDir;
    private Phase phase = Phase.WAIT_TITLE_SCREEN;
    private int waitTicks = 0;
    private boolean stepPrepared = false;
    private boolean lateCapture;
    private boolean initializedOptions = false;
    private final List<String> capturedScenes = new ArrayList<>();

    private int baseX = 0;
    private int baseY = 64;
    private int baseZ = 0;
    private int netherX = 0;
    private int netherY = 64;
    private int netherZ = 0;


    @Override
    public void onInitializeClient() {
        String prop = System.getProperty("cornea.m3OutputDir");
        if (prop == null || prop.trim().isEmpty()) {
            LOGGER.info("M3 capture harness loaded without cornea.m3OutputDir; staying idle.");
            return;
        }
        outputDir = new File(prop);
        packs = System.getProperty("cornea.m3Packs", "off").split(",");
        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw new IllegalStateException("Failed to create M3 output directory: " + outputDir);
        }
        LOGGER.info("M3 capture harness active; outputDir={}", outputDir.getAbsolutePath());
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(Minecraft mc) {
        // After a slow frame (saving a screenshot takes long), the game runs several ticks at once. Each step has to be drawn.
        if (phase == Phase.DONE || mc.getFrameTime() == lastFrameTime) {
            return;
        }
        lastFrameTime = mc.getFrameTime();
        if (mc.options != null) {
            if (!initializedOptions) {
                mc.options.pauseOnLostFocus = false;
                mc.options.renderDistance = 8;
                mc.options.hideGui = false;
                mc.options.renderDebug = false;
                SodiumClientMod.options().advanced.useChunkMultidraw = !Boolean.getBoolean("cornea.m3DisableMultidraw");
                initializedOptions = true;
            }
            mc.options.tutorialStep = TutorialSteps.NONE;
            mc.getToasts().clear();

            // Each tick, because the title screen closes F3 again
            if (Boolean.getBoolean("cornea.m3SpeedrunF3") && mc.level != null) {
                SodiumClientMod.options().advanced.speedrunF3 = true;
                mc.options.renderDebug = true;
                mc.options.renderDebugCharts = true;
            }
        }

        try {
            tickStateMachine(mc);
        } catch (Throwable t) {
            LOGGER.error("M3 capture failed in phase {}", phase, t);
            phase = Phase.DONE;
            mc.stop();
        }
    }

    private void tickStateMachine(Minecraft mc) throws IOException {
        switch (phase) {
            case WAIT_TITLE_SCREEN: {
                if (mc.screen instanceof FeatureMissingErrorScreen && ++waitTicks >= 20) {
                    capture(mc, "startup_message.png");
                    clickButton(mc, "Back");
                    waitTicks = 0;
                }
                if (mc.screen instanceof ShaderPackScreen && ++waitTicks >= 10) {
                    capture(mc, "title_screen_menu.png");
                    clickButton(mc, "Done");
                    titleScreenMenuDone = true;
                    waitTicks = 0;
                } else if (mc.screen instanceof TitleScreen && mc.getOverlay() == null && !titleScreenMenuDone) {
                    mc.setScreen(new ShaderPackScreen(mc.screen));
                }
                if (mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                    if (++waitTicks >= 45) {
                        transition(Phase.CREATE_WORLD);
                    }
                }
                break;
            }
            case CREATE_WORLD: {
                File worldDir = new File(new File(mc.gameDirectory, "saves"), WORLD_FOLDER_NAME);
                deleteRecursive(worldDir);
                if (SAVED_WORLD != null) {
                    copyRecursive(new File(SAVED_WORLD), worldDir);
                    mc.loadLevel(WORLD_FOLDER_NAME);
                    transition(Phase.WAIT_WORLD_JOIN);
                    break;
                }
                LevelSettings settings = new LevelSettings(
                        "Cornea M3 Verification",
                        GameType.CREATIVE,
                        false,
                        Difficulty.PEACEFUL,
                        true,
                        new GameRules(),
                        DataPackConfig.DEFAULT
                );
                WorldGenSettings worldGen = WorldGenSettings.makeDefault()
                        .withSeed(false, OptionalLong.of(WORLD_SEED));
                if (GUIDE != null) {
                    Properties flat = new Properties();
                    flat.setProperty("level-type", "flat");
                    worldGen = WorldGenSettings.create(flat);
                }
                mc.createLevel(WORLD_FOLDER_NAME, settings, RegistryAccess.builtin(), worldGen);
                transition(Phase.WAIT_WORLD_JOIN);
                break;
            }
            case WAIT_WORLD_JOIN: {
                if (mc.level != null && mc.player != null && mc.getSingleplayerServer() != null) {
                    if (++waitTicks >= 40) {
                        transition(Phase.BUILD_STATIONS);
                    }
                }
                break;
            }
            case BUILD_STATIONS: {
                if (!stepPrepared) {
                    stepPrepared = true;
                    if (GUIDE == null) {
                        IntegratedServer server = mc.getSingleplayerServer();
                        server.execute(() -> {
                            if (SAVED_WORLD == null) {
                                prepareWorldStations(server);
                                saveStations(mc);
                            } else {
                                loadStations(mc);
                            }
                        });
                    } else {
                        typeCommandsFromGuide(mc);
                    }
                }
                if (++waitTicks >= 25) {
                    transition(Phase.WAIT_BUILD_SETTLE);
                }
                break;
            }
            case WAIT_BUILD_SETTLE: {
                if (GUIDE != null) {
                    transition(Phase.SELECT_PACK);
                    break;
                }
                if (!stepPrepared) {
                    stepPrepared = true;
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.5, baseZ + 1.5, 180.0f, 8.0f);
                }
                snapClientLook(mc, 180.0f, 8.0f);
                if (waitUntilChunksReady(mc, 50, 120)) {
                    transition(Boolean.getBoolean("cornea.m3TestSettings") ? Phase.SETTINGS : Phase.SELECT_PACK);
                }
                break;
            }
            case SETTINGS: {
                tickSettings(mc);
                break;
            }
            case SELECT_PACK: {
                String pack = packs[packIndex];
                boolean enabled = !pack.equals("off");
                Iris.getIrisConfig().setShaderPackName(enabled ? pack : null);
                Iris.getIrisConfig().setShadersEnabled(enabled);
                IrisVideoSettings.colorSpace = ColorSpace.valueOf(System.getProperty("cornea.colorSpace", "SRGB"));
                Iris.getIrisConfig().save();
                Iris.reload();
                sceneIndex = pack.equals(FEATURE_TEST_PACK) ? Scene.ENTITIES.ordinal() : 0;
                transition(Boolean.getBoolean("cornea.m3SweepOptions") ? Phase.SWEEP
                        : System.getProperty("cornea.m3ApplyOptions", "").isEmpty() ? Phase.SCENES : Phase.APPLY);
                break;
            }
            case SWEEP: {
                tickSweep(mc);
                break;
            }
            case SCENES: {
                tickScene(mc, Scene.values()[sceneIndex]);
                break;
            }
            case APPLY: {
                tickApply(mc);
                break;
            }
            case FINISH: {
                writeReport();
                LOGGER.info("Captured {} M3 scenes into {} (glErrorCount={})",
                        capturedScenes.size(), outputDir.getAbsolutePath(), GlCoreContext.get().getGlErrorCount());
                phase = Phase.DONE;
                mc.stop();
                break;
            }
            case DONE:
            default:
                break;
        }
    }

    /**
     * Applies every value of every option of the pack, one at a time, and reports the ones that don't compile. Draws a
     * frame with each, because Pupil compiles its terrain programs when it first draws.
     */
    private void tickSweep(Minecraft mc) throws IOException {
        String pack = packs[packIndex];

        if (!stepPrepared) {
            stepPrepared = true;
            sweepSteps.clear();
            sweepIndex = -1;
            sweepFailures = 0;
            OptionSet options = Iris.getCurrentPack().get().getShaderPackOptions().getOptionSet();
            OptionMenuContainer menu = Iris.getCurrentPack().get().getMenuContainer();
            List<OptionMenuElementScreen> screens = new ArrayList<>(menu.subScreens.values());
            screens.add(menu.mainScreen);
            Set<String> visible = screens.stream().flatMap(screen -> screen.elements.stream())
                    .filter(element -> element instanceof OptionMenuOptionElement)
                    .map(element -> ((OptionMenuOptionElement) element).optionId).collect(Collectors.toSet());
            visible.retainAll(findNamesInConditions(new File(mc.gameDirectory, "shaderpacks/" + pack)));
            // Takes a while, so stay out of the way.
            GLFW.glfwHideWindow(mc.getWindow().getWindow());
            options.getBooleanOptions().forEach((name, option) -> {
                if (visible.contains(name)) {
                    sweepSteps.add(Collections.singletonMap(name, Boolean.toString(!option.getOption().getDefaultValue())));
                }
            });
            options.getStringOptions().forEach((name, option) -> {
                if (!visible.contains(name)) {
                    return;
                }

                List<String> values = new ArrayList<>(option.getOption().getAllowedValues());
                values.remove(option.getOption().getDefaultValue());
                // Sliders that also switch something: both ends are enough
                if (values.size() > 8 || values.stream().anyMatch(value -> value.contains("."))) {
                    values = new ArrayList<>(new LinkedHashSet<>(Arrays.asList(values.get(0), values.get(values.size() - 1))));
                }
                values.forEach(value -> sweepSteps.add(Collections.singletonMap(name, value)));
            });
            menu.getProfiles().forEach((name, profile) -> sweepSteps.add(profile.optionValues));
            LOGGER.info("SWEEP {}: {} steps", pack, sweepSteps.size());
        } else if (++waitTicks % 2 == 0) {
            return;
        }

        if (sweepIndex >= 0 && (Iris.isFallback() || Iris.getLoadProblem().isPresent())) {
            sweepFailures++;
            LOGGER.error("SWEEP {} {} {}: {}", pack, Iris.isFallback() ? "SHADERS OFF" : "left out", sweepSteps.get(sweepIndex),
                    Iris.getLoadProblem().map(problem -> problem.getChatMessage().getString()).orElse("no message"));
        }

        Files.deleteIfExists(new File(mc.gameDirectory, "shaderpacks/" + pack + ".txt").toPath());

        if (++sweepIndex < sweepSteps.size()) {
            Iris.getShaderPackOptionQueue().putAll(sweepSteps.get(sweepIndex));
            Iris.reload();
        } else {
            LOGGER.info("SWEEP {}: {} of {} steps failed, glErrors={}", pack, sweepFailures, sweepSteps.size(), GlCoreContext.get().getGlErrorCount());
            transition(++packIndex < packs.length ? Phase.SELECT_PACK : Phase.FINISH);
        }
    }

    /** Only options in preprocessor conditions can break a shader. The others are just numbers in it. */
    private static Set<String> findNamesInConditions(File pack) throws IOException {
        Set<String> names = new HashSet<>();

        try (ZipFile zip = new ZipFile(pack)) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (!entry.getName().matches(".*\\.(glsl|[vfgc]sh|tcs|tes|properties|inc|settings)")) {
                    continue;
                }

                try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip.getInputStream(entry), StandardCharsets.ISO_8859_1))) {
                    for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                        if (line.matches("\\s*#\\s*(el)?if.*") || line.contains(".enabled")) {
                            names.addAll(Arrays.asList(line.split("\\W+")));
                        }
                    }
                }
            }
        }

        return names;
    }

    /**
     * Changes settings ("A=1,B=false") in the shader pack screen the way a player does, and goes back to the game.
     */
    private void tickApply(Minecraft mc) throws IOException {
        String pack = packs[packIndex].replace(".zip", "");

        switch (++waitTicks) {
            case 60:
                mc.setScreen(new ShaderPackScreen(null));
                break;
            case 64:
                capture(mc, pack + "_apply_0_list.png");
                ((ShaderPackScreen) mc.screen).openPackSettings();
                break;
            case 70:
                for (String option : System.getProperty("cornea.m3ApplyOptions").split(",")) {
                    Iris.getShaderPackOptionQueue().put(option.split("=")[0], option.split("=")[1]);
                }
                break;
            case 72:
                clickButton(mc, "Apply");
                break;
            case 90:
                capture(mc, pack + "_apply_1_message.png");
                if (mc.screen instanceof FeatureMissingErrorScreen) {
                    clickButton(mc, "Back");
                }
                break;
            case 94:
                capture(mc, pack + "_apply_1_settings.png");
                // Opens a page in the settings of most packs. Some have nothing there.
                mc.screen.mouseClicked(176, 131, 0);
                GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), 176 * 3, 107 * 3);
                break;
            case 124:
                capture(mc, pack + "_apply_1_subpage.png");
                clickButton(mc, "Done");
                break;
            case 170: {
                capture(mc, pack + "_apply_2_game.png");
                WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
                LOGGER.info("APPLY {}: pipeline={} fallback={} options={}", pack, pipeline.getClass().getSimpleName(), Iris.isFallback(),
                        Iris.getCurrentPack().map(p -> p.getShaderPackOptions().getOptionValues().getOptionsChanged()).orElse(-1));
                transition(++packIndex < packs.length ? Phase.SELECT_PACK : Phase.FINISH);
                break;
            }
            default:
                break;
        }
    }

    /**
     * Opens Pupil's settings the way a player does, then changes the resolution with real clicks.
     */
    private void tickSettings(Minecraft mc) throws IOException {
        switch (++waitTicks) {
            case 1:
                mc.setScreen(new OptionsScreen(null, mc.options));
                break;
            case 10:
                capture(mc, "settings_1_options.png");
                clickButton(mc, "Video Settings...");
                break;
            case 20:
                logWindow(mc, "before");
                capture(mc, "settings_2_pupil.png");
                // Two steps forward, one back, to cover both directions
                clickResolution(mc, 0.9);
                clickResolution(mc, 0.9);
                clickResolution(mc, 0.1);
                break;
            case 30:
                capture(mc, "settings_3_changed.png");
                clickApply(mc);
                break;
            case 50:
                logWindow(mc, "after apply");
                capture(mc, "settings_4_applied.png");
                clickResolution(mc, 0.1);
                break;
            case 60:
                clickApply(mc);
                break;
            case 80:
                logWindow(mc, "after default");
                mc.getWindow().toggleFullScreen();
                break;
            case 130:
                logWindow(mc, "fullscreen default");
                mc.setScreen(new OptionsScreen(null, mc.options));
                clickButton(mc, "Video Settings...");
                clickResolution(mc, 0.9);
                break;
            case 140:
                clickApply(mc);
                break;
            case 190:
                logWindow(mc, "fullscreen smallest");
                capture(mc, "settings_5_fullscreen.png");
                mc.getWindow().toggleFullScreen();
                break;
            case 250:
                logWindow(mc, "windowed again");
                // Fill the screen with the window (macOS "Window -> Fill") while override is still active
                fillWindowToWorkArea(mc);
                break;
            case 254:
                logWindow(mc, "filled keeps override");
                capture(mc, "settings_5b_filled.png");
                // Change resolution while filled: window must stay filled, framebuffer must follow the new resolution
                clickResolution(mc, 0.9);
                break;
            case 256:
                clickApply(mc);
                break;
            case 258:
                logWindow(mc, "filled after change");
                clickResolution(mc, 0.1);
                clickResolution(mc, 0.1);
                break;
            case 260:
                clickApply(mc);
                break;
            case 261:
                logWindow(mc, "filled back to default");
                break;
            case 262:
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 720);
                break;
            case 266: {
                SodiumOptionsGUI screen = new SodiumOptionsGUI(null);
                mc.setScreen(screen);
                screen.setPage(screen.getPages().get(1));
                break;
            }
            case 270:
                moveMouseTo(mc, "Entity Distance");
                break;
            case 274:
                capture(mc, "settings_6_quality.png");
                break;
            case 276:
                clickOption(mc, "Vignette", 0.95);
                clickOption(mc, "Mipmap Levels", 0.80);
                break;
            // The animations take about three ticks
            case 277:
            case 278:
            case 279:
                animationFrames.add(Screenshot.takeScreenshot(mc.getMainRenderTarget().width, mc.getMainRenderTarget().height, mc.getMainRenderTarget()));
                break;
            case 280:
                for (int i = 0; i < animationFrames.size(); i++) {
                    animationFrames.get(i).writeToFile(new File(outputDir, "settings_animation_" + (i + 1) + ".png"));
                    animationFrames.get(i).close();
                }
                clickButton(mc, "Undo");
                clickTab(mc, 2);
                break;
            case 281:
                moveMouseTo(mc, "Speedrun F3");
                break;
            case 284:
                capture(mc, "settings_7_performance.png");
                break;
            case 285:
                // The smallest size that Minecraft's menus are made for
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 640, 480);
                break;
            case 287:
                clickTab(mc, 0);
                break;
            case 290:
                capture(mc, "settings_8_small_general.png");
                clickTab(mc, 3);
                break;
            case 292:
                capture(mc, "settings_9_small_packs.png");
                clickTab(mc, 1);
                break;
            case 295:
                logWindow(mc, "final");
                clickButton(mc, "Done");
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 720);
                break;
            case 300:
                transition(Phase.SELECT_PACK);
                break;
            default:
                break;
        }
    }

    /**
     * The feature test pack draws one tile per feature, 16 in a row: green if it works, blue if the system can't do it.
     */
    private void checkFeatureTiles(Minecraft mc, File screenshot) throws IOException {
        List<String> names = Files.readAllLines(new File(mc.gameDirectory, "shaderpacks/" + FEATURE_TEST_PACK + "/tiles.txt").toPath());

        try (NativeImage image = NativeImage.read(Files.newInputStream(screenshot.toPath()))) {
            for (int i = 0; i < names.size(); i++) {
                int x = (int) ((i % 16 + 0.5) * image.getWidth() / 16);
                // Near the bottom of the tile: action bar messages cover the rest of the first row
                int y = (int) ((i / 16 + 0.92) * image.getHeight() / 9);
                int abgr = image.getPixelRGBA(x, y);
                int red = abgr & 0xFF, green = abgr >> 8 & 0xFF, blue = abgr >> 16 & 0xFF;
                String result = green > 200 && red < 50 ? "pass" : blue > 200 && red < 50 ? "unsupported" : "FAIL";

                LOGGER.info("FEATURE {}: {}", names.get(i), result);
                featureReports.add(String.format(Locale.ROOT, "    \"%s\": \"%s\"", names.get(i), result));
            }
        }
    }

    private static void moveMouseTo(Minecraft mc, String option) {
        Dim2i dim = findOption(mc, option).getDimensions();
        double scale = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
        GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), (dim.getOriginX() + 40) * scale, dim.getCenterY() * scale);

        // The window only hears about it if it's in front, so tell the game directly. The first two numbers are the position.
        try {
            double[] position = {(dim.getOriginX() + 40) * scale, dim.getCenterY() * scale};
            int i = 0;
            for (java.lang.reflect.Field field : mc.mouseHandler.getClass().getDeclaredFields()) {
                if (field.getType() == double.class && i < 2) {
                    field.setAccessible(true);
                    field.setDouble(mc.mouseHandler, position[i++]);
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void fillWindowToWorkArea(Minecraft mc) {
        com.mojang.blaze3d.platform.Monitor monitor = mc.getWindow().findBestMonitor();
        if (monitor != null) {
            int[] wx = new int[1], wy = new int[1], ww = new int[1], wh = new int[1];
            GLFW.glfwGetMonitorWorkarea(monitor.getMonitor(), wx, wy, ww, wh);
            if (ww[0] > 0 && wh[0] > 0) {
                GLFW.glfwSetWindowPos(mc.getWindow().getWindow(), wx[0], wy[0]);
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), ww[0], wh[0]);
            }
        }
    }

    private void logWindow(Minecraft mc, String step) {
        int[] aw = new int[1], ah = new int[1];
        GLFW.glfwGetFramebufferSize(mc.getWindow().getWindow(), aw, ah);
        LOGGER.info("SETTINGS {}: window={}x{} framebuffer={}x{} actualFb={}x{} fullscreen={} override={}x{} mode={}", step,
                mc.getWindow().getScreenWidth(), mc.getWindow().getScreenHeight(), mc.getWindow().getWidth(), mc.getWindow().getHeight(),
                aw[0], ah[0],
                mc.getWindow().isFullscreen(), mc.options.overrideWidth, mc.options.overrideHeight,
                mc.getWindow().getPreferredFullscreenVideoMode());
    }

    private static void clickButton(Minecraft mc, String label) {
        for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof AbstractWidget && ((AbstractWidget) child).getMessage().getString().equals(label)) {
                AbstractWidget widget = (AbstractWidget) child;
                click(mc, widget.x + widget.getWidth() / 2, widget.y + widget.getHeight() / 2);
                return;
            }
            if (child instanceof FlatButtonWidget && ((FlatButtonWidget) child).getLabel().equals(label)) {
                Dim2i dim = ((FlatButtonWidget) child).getDimensions();
                click(mc, dim.getCenterX(), dim.getCenterY());
                return;
            }
        }
        throw new IllegalStateException("No button called " + label + " on " + mc.screen);
    }

    /** Tabs are on the left side, 22 pixels apart. */
    private static void clickTab(Minecraft mc, int index) {
        click(mc, 40, 44 + 22 * index);
    }

    private static ControlElement<?> findOption(Minecraft mc, String name) {
        return ((SodiumOptionsGUI) mc.screen).getControls().stream().filter(control -> control.getOption().getName().equals(name))
                .findFirst().orElseThrow(() -> new IllegalStateException("No option called " + name));
    }

    /** @param position 0 is the left end of the option, 1 the right end */
    private static void clickOption(Minecraft mc, String name, double position) {
        Dim2i dim = findOption(mc, name).getDimensions();
        click(mc, (int) (dim.getOriginX() + (dim.getWidth() - 1) * position), dim.getCenterY());
        mc.screen.mouseReleased(0, 0, 0);
    }

    private static void clickApply(Minecraft mc) {
        // Only clickable from the frame after a change
        clickButton(mc, "Apply");
    }

    private static void clickResolution(Minecraft mc, double position) {
        Dim2i dim = findOption(mc, "Resolution").getDimensions();
        click(mc, (int) (dim.getLimitX() - 90 + 84 * position), dim.getCenterY());
    }

    private static void click(Minecraft mc, int x, int y) {
        if (!mc.screen.mouseClicked(x, y, 0)) {
            throw new IllegalStateException("Nothing to click at " + x + ", " + y + " on " + mc.screen);
        }
    }

    private void tickScene(Minecraft mc, Scene scene) throws IOException {
        if (ONLY_SCENES.isEmpty() ? scene == Scene.FLIGHT || scene == Scene.INVENTORY || scene == Scene.CHURN || scene == Scene.CHURN_AWAY : !ONLY_SCENES.contains(scene.name())) {
            nextScene(false);
            return;
        }

        if (scene == Scene.FLIGHT && waitTicks < FLIGHT_TICKS) {
            tickFlight(mc);
            return;
        }

        float yaw = scene == Scene.END ? 135.0f : scene == Scene.ENTITIES || scene == Scene.GLOWING ? 0.0f : 180.0f;
        float pitch = scene == Scene.SUNSET || scene == Scene.NIGHT ? 0.0f : scene == Scene.TRANSLUCENT ? 20.0f : 8.0f;

        if (!stepPrepared) {
            stepPrepared = true;
            switch (scene) {
                case MENU:
                    runCommand(mc, "time set 6000");
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.5, baseZ + 1.5, yaw, pitch);
                    break;
                case DAY:
                    runCommand(mc, "time set 3500");
                    break;
                case SUNSET:
                    runCommand(mc, "time set 12400");
                    break;
                case NIGHT:
                    runCommand(mc, "time set 18000");
                    break;
                case RAIN:
                    runCommand(mc, "time set 6000");
                    runCommand(mc, "weather rain 6000");
                    break;
                case ENTITIES:
                    runCommand(mc, "weather clear 6000");
                    // The feature test starts with this scene, and another pack might have ended in the End
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.5, baseZ + 1.5, yaw, pitch);
                    break;
                case GLOWING:
                    runCommand(mc, "effect give @e[type=!player] glowing 1000 0 true");
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.5, baseZ + 1.5, yaw, pitch);
                    break;
                case INVENTORY:
                    runCommand(mc, "time set 6000");
                    runCommand(mc, "gamemode survival @p");
                    runCommand(mc, "clear @p");
                    runCommand(mc, "give @p chest 3");
                    runCommand(mc, "give @p crafting_table 1");
                    runCommand(mc, "give @p furnace 1");
                    runCommand(mc, "give @p oak_stairs 1");
                    runCommand(mc, "give @p diamond_sword 1");
                    runCommand(mc, "tellraw @a [{\"text\":\"Player42 was slain by \",\"color\":\"white\"},{\"text\":\"Zombie6208\",\"color\":\"red\"}]");
                    runCommand(mc, "tellraw @a {\"text\":\"Set own game mode to Creative Mode\",\"color\":\"yellow\"}");
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.5, baseZ + 1.5, yaw, pitch);
                    break;
                case CHURN:
                case CHURN_AWAY:
                    runCommand(mc, "time set 6000");
                    churnTicks = 0;
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.5, baseZ + 1.5, yaw, pitch);
                    break;
                case TRANSLUCENT:
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, TRANSLUCENT_Y + 6, baseZ - 70.5, yaw, pitch);
                    break;
                case UNDERWATER:
                    teleportPlayer(mc, Level.OVERWORLD, baseX + 24.5, baseY - 3.2, baseZ + 3.5, yaw, pitch);
                    break;
                case NETHER:
                    teleportPlayer(mc, Level.NETHER, netherX + 0.5, netherY + 1.0, netherZ + 0.5, yaw, pitch);
                    break;
                case END:
                    IntegratedServer server = mc.getSingleplayerServer();
                    server.execute(() -> prepareEndPlatform(server));
                    teleportPlayer(mc, Level.END, 34.5, 72.0, 34.5, yaw, pitch);
                    break;
                default:
                    break;
            }
        }

        snapClientLook(mc, yaw, pitch);

        // Dimension changes close the open screen, so wait for the teleport to finish first.
        if (scene == Scene.MENU && mc.screen == null && waitTicks >= 40) {
            mc.setScreen(new ShaderPackScreen(null));
        }

        if (scene == Scene.CHURN_AWAY && churnTicks < AWAY_TICKS) {
            churnTicks++;
            IntegratedServer server = mc.getSingleplayerServer();
            int tick = churnTicks;
            if (tick > 20 && tick < 140) {
                // Changes while nearby, then leave while they keep going
                server.execute(() -> churn(server, tick));
            } else if (tick == 140) {
                teleportPlayer(mc, Level.OVERWORLD, baseX + 2000.5, baseY + 80, baseZ + 0.5, yaw, pitch);
            } else if (tick > 140 && tick < 300 && tick % 10 == 0) {
                server.execute(() -> churn(server, tick));
            } else if (tick == 300) {
                server.execute(() -> churn(server, CHURN_TICKS));
            } else if (tick == AWAY_TICKS - 1) {
                teleportPlayer(mc, Level.OVERWORLD, baseX + 0.5, baseY + 1.5, baseZ + 1.5, yaw, pitch);
                waitTicks = 0;
            }
            return;
        }

        if (scene == Scene.CHURN && churnTicks < CHURN_TICKS) {
            if (++churnTicks > 20) {
                IntegratedServer server = mc.getSingleplayerServer();
                int tick = churnTicks;
                server.execute(() -> churn(server, tick));
            }
            return;
        }

        if (scene == Scene.INVENTORY && mc.screen == null && waitTicks >= 40) {
            mc.setScreen(new InventoryScreen(mc.player));
        }

        // A torch emits particles randomly. Keep real flame particles in view while sampling
        // the particle shader, even when the previous scene was in another dimension.
        if (scene == Scene.ENTITIES && FEATURE_TEST_PACK.equals(packs[packIndex])
                && GUIDE == null && waitTicks >= 100 && waitTicks % 4 == 0) {
            runCommand(mc, "particle minecraft:flame " + (baseX + 0.5) + " " + (baseY + 2.25)
                    + " " + (baseZ + 4.5) + " 0.25 0.1 0.1 0 12 force");
        }

        // Rain needs time to fade in and out, dimension changes rebuild the whole pipeline.
        int minTicks = scene == Scene.RAIN || scene == Scene.ENTITIES || scene.ordinal() >= Scene.UNDERWATER.ordinal() ? 120 : 60;
        if (!lateCapture && !waitUntilChunksReady(mc, minTicks, 200) || lateCapture && ++waitTicks < 100) {
            return;
        }

        String pack = packs[packIndex].replace(".zip", "");
        String fileName = String.format(Locale.ROOT, "%s_%d_%s%s.png", pack, sceneIndex + 1, scene.name().toLowerCase(Locale.ROOT),
                ONLY_SCENES.isEmpty() ? "" : "_" + packIndex + (lateCapture ? "_late" : ""));
        capture(mc, fileName);
        boolean featureTest = pack.equals(FEATURE_TEST_PACK);
        LOGGER.info("CHUNKS {}: {} received, {}, after {} ticks", fileName, mc.level.getChunkSource().getLoadedChunksCount(),
                mc.levelRenderer.getChunkStatistics(), waitTicks);

        if (!ONLY_SCENES.isEmpty() && !lateCapture && scene != Scene.FLIGHT && !featureTest) {
            lateCapture = true;
            waitTicks = 0;
            return;
        }
        lateCapture = false;

        if (featureTest) {
            checkFeatureTiles(mc, new File(outputDir, fileName));
        }

        WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();
        boolean expectedShaders = !"off".equals(packs[packIndex]);
        boolean active = pipeline instanceof net.coderbot.iris.pipeline.DeferredWorldRenderingPipeline;
        boolean matches = active == expectedShaders && (!active || packs[packIndex].equals(Iris.getCurrentPackName()));
        if (!matches) {
            LOGGER.error("Capture {} used the wrong pipeline for {}", fileName, packs[packIndex]);
        }
        sceneReports.add(String.format(Locale.ROOT,
                "    {\"file\": \"%s\", \"pipeline\": \"%s\", \"pipelineMatchesRequest\": %b, \"sodiumTerrainPipeline\": %b, \"fps\": %d, \"glErrorsSoFar\": %d}",
                escapeJson(fileName),
                pipeline == null ? "none" : pipeline.getClass().getSimpleName(),
                matches, pipeline != null && pipeline.getSodiumTerrainPipeline() != null,
                parseLeadingFps(mc.fpsString),
                GlCoreContext.get().getGlErrorCount()));

        if (scene == Scene.MENU || scene == Scene.INVENTORY) {
            mc.setScreen(null);
        }
        if (scene == Scene.INVENTORY) {
            runCommand(mc, "clear @p");
            runCommand(mc, "gamemode creative @p");
        }
        if (scene == Scene.GLOWING) {
            runCommand(mc, "effect clear @e[type=!player] glowing");
        }

        nextScene(featureTest);
    }

    private static final int CHURN_TICKS = 220;
    private static final int AWAY_TICKS = 340;
    private int churnTicks;

    /** Cubes across section borders, in front of the camera, that switch between stone, glowstone, glass and air. */
    private void churn(IntegratedServer server, int tick) {
        ServerLevel level = server.getLevel(Level.OVERWORLD);
        BlockState[] states = {Blocks.STONE.defaultBlockState(), Blocks.GLOWSTONE.defaultBlockState(),
                Blocks.GLASS.defaultBlockState(), Blocks.AIR.defaultBlockState()};
        for (int k = 0; k < 6; k++) {
            int x0 = (baseX & ~15) - 18 + k * 7;
            int z0 = (baseZ & ~15) - 18 - (k % 2) * 16;
            int y0 = baseY + 1;
            // Every cube ends as air
            BlockState state = tick >= CHURN_TICKS - 1 ? states[3] : states[(tick + k) % states.length];
            for (int x = x0; x < x0 + 4; x++) {
                for (int y = y0; y < y0 + 4; y++) {
                    for (int z = z0; z < z0 + 4; z++) {
                        level.setBlock(new BlockPos(x, y, z), state, 3);
                    }
                }
            }
        }
    }

    private void tickFlight(Minecraft mc) {
        // 1.5 blocks per tick, twice as fast as sprinting
        double distance = Math.min(waitTicks, FLIGHT_TICKS - waitTicks) * 1.5;
        mc.player.abilities.flying = true;
        mc.player.setDeltaMovement(0, 0, 0);
        mc.player.setPos(baseX + distance, 130, baseZ);
        snapClientLook(mc, waitTicks < FLIGHT_TICKS / 2 ? -90 : 90, 20);

        if (waitTicks++ % 100 == 0) {
            LOGGER.info("FLIGHT {} blocks: {}, {} chunks received, {} MB of Java memory", (int) distance,
                    String.join(", ", SodiumWorldRenderer.getInstance().getChunkRenderer().getDebugStrings()),
                    mc.level.getChunkSource().getLoadedChunksCount(),
                    (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20);
        }
    }

    private void nextScene(boolean lastOfPack) {
        if (++sceneIndex < Scene.values().length && !lastOfPack) {
            transition(Phase.SCENES);
        } else if (++packIndex < packs.length) {
            transition(Phase.SELECT_PACK);
        } else {
            transition(Phase.FINISH);
        }
    }

    /** Types the commands of docs/windows-test.md into the chat, to check that following the guide makes all tiles green. */
    private static void typeCommandsFromGuide(Minecraft mc) throws IOException {
        for (String line : Files.readAllLines(new File(GUIDE).toPath())) {
            if (line.trim().startsWith("/") && line.startsWith("   ")) {
                LOGGER.info("GUIDE {}", line.trim());
                mc.player.chat(line.trim());
            }
        }
    }

    private void prepareWorldStations(IntegratedServer server) {
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) {
            throw new IllegalStateException("Overworld level is null");
        }

        runServerCommand(server, "gamerule doDaylightCycle false");
        runServerCommand(server, "gamerule doWeatherCycle false");
        runServerCommand(server, "gamerule doMobSpawning false");
        runServerCommand(server, "gamerule doFireTick false");
        runServerCommand(server, "gamerule randomTickSpeed 0");
        runServerCommand(server, "gamerule sendCommandFeedback false");
        runServerCommand(server, "gamerule announceAdvancements false");
        runServerCommand(server, "time set 6000");
        runServerCommand(server, "weather clear 6000");

        int[] site = findOverworldSite(overworld);
        baseX = site[0];
        baseZ = site[1];
        baseY = Math.max(64, overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, baseX, baseZ));
        LOGGER.info("Selected M3 Overworld site at ({}, {}, {})", baseX, baseY, baseZ);

        // Foreground pad & showcase testing cutout (leaves, flowers, tall grass, glass) + translucency (water)
        fillSolid(overworld, baseX - 5, baseY - 2, baseZ - 11, baseX + 5, baseY, baseZ + 2, Blocks.GRASS_BLOCK.defaultBlockState());
        fillAir(overworld, baseX - 5, baseY + 1, baseZ - 11, baseX + 5, baseY + 7, baseZ + 2);
        fillSolid(overworld, baseX - 2, baseY, baseZ - 1, baseX + 2, baseY, baseZ + 2, Blocks.STONE_BRICKS.defaultBlockState());

        // Cutout foliage arch on left
        overworld.setBlockAndUpdate(new BlockPos(baseX - 4, baseY + 1, baseZ - 6), Blocks.OAK_LOG.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX - 4, baseY + 2, baseZ - 6), Blocks.OAK_LOG.defaultBlockState());
        fillSolid(overworld, baseX - 5, baseY + 3, baseZ - 7, baseX - 3, baseY + 4, baseZ - 5, Blocks.OAK_LEAVES.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX - 2, baseY + 1, baseZ - 5), Blocks.GRASS.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX - 1, baseY + 1, baseZ - 5), Blocks.POPPY.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX, baseY + 1, baseZ - 5), Blocks.DANDELION.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX - 2, baseY + 1, baseZ - 7), Blocks.GLASS.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX - 2, baseY + 2, baseZ - 7), Blocks.GLASS.defaultBlockState());

        // Translucent water showcase basin on right
        fillSolid(overworld, baseX + 1, baseY - 2, baseZ - 9, baseX + 5, baseY - 2, baseZ - 4, Blocks.PRISMARINE_BRICKS.defaultBlockState());
        fillSolid(overworld, baseX + 1, baseY - 1, baseZ - 9, baseX + 5, baseY, baseZ - 4, Blocks.WATER.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX + 3, baseY - 2, baseZ - 6), Blocks.SEA_LANTERN.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX + 2, baseY + 1, baseZ - 4), Blocks.TORCH.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX - 2, baseY + 1, baseZ - 4), Blocks.TORCH.defaultBlockState());

        // Deep underwater kelp/seagrass tank at (baseX + 24, baseY, baseZ)
        int ux = baseX + 24;
        fillSolid(overworld, ux - 5, baseY - 8, baseZ - 10, ux + 5, baseY, baseZ + 6, Blocks.STONE_BRICKS.defaultBlockState());
        fillAir(overworld, ux - 4, baseY + 1, baseZ - 9, ux + 4, baseY + 4, baseZ + 5);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -9; dz <= 5; dz++) {
                overworld.setBlockAndUpdate(new BlockPos(ux + dx, baseY - 7, baseZ + dz),
                        ((dx + dz) & 1) == 0 ? Blocks.SAND.defaultBlockState() : Blocks.PRISMARINE_BRICKS.defaultBlockState());
                for (int dy = -6; dy <= 0; dy++) {
                    overworld.setBlockAndUpdate(new BlockPos(ux + dx, baseY + dy, baseZ + dz), Blocks.WATER.defaultBlockState());
                }
            }
        }
        overworld.setBlockAndUpdate(new BlockPos(ux - 2, baseY - 7, baseZ - 4), Blocks.SEA_LANTERN.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(ux + 2, baseY - 7, baseZ - 6), Blocks.SEA_LANTERN.defaultBlockState());
        for (int yOff = -6; yOff <= -3; yOff++) {
            overworld.setBlockAndUpdate(new BlockPos(ux - 1, baseY + yOff, baseZ - 3), Blocks.KELP_PLANT.defaultBlockState());
            overworld.setBlockAndUpdate(new BlockPos(ux + 2, baseY + yOff, baseZ - 4), Blocks.KELP_PLANT.defaultBlockState());
        }
        overworld.setBlockAndUpdate(new BlockPos(ux, baseY - 6, baseZ - 2), Blocks.SEAGRASS.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(ux + 1, baseY - 6, baseZ - 3), Blocks.SEAGRASS.defaultBlockState());

        BlockState[] layers = {Blocks.WATER.defaultBlockState(), Blocks.RED_STAINED_GLASS.defaultBlockState(), Blocks.ICE.defaultBlockState(),
                Blocks.LIME_STAINED_GLASS.defaultBlockState(), Blocks.SLIME_BLOCK.defaultBlockState(), Blocks.BLUE_STAINED_GLASS.defaultBlockState()};
        // Regions are 128 blocks wide, so one border is in the middle of the picture at the latest after 64
        for (int i = 0; i < 12; i++) {
            int z = baseZ - 80 - i * 9, x = baseX - 44 + i * 5;
            fillSolid(overworld, x, TRANSLUCENT_Y - 1, z - 2, x + 34, TRANSLUCENT_Y - 1, z + 2, (i % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.BLACK_CONCRETE).defaultBlockState());
            fillSolid(overworld, x, TRANSLUCENT_Y, z, x + 34, TRANSLUCENT_Y + 3 + i, z, layers[i % layers.length]);
        }
        fillSolid(overworld, baseX - 3, TRANSLUCENT_Y + 3, baseZ - 74, baseX + 3, TRANSLUCENT_Y + 3, baseZ - 68, Blocks.SMOOTH_STONE.defaultBlockState());

        // Entities behind the player, on the same pad
        fillSolid(overworld, baseX - 5, baseY - 1, baseZ + 2, baseX + 5, baseY, baseZ + 10, Blocks.SMOOTH_STONE.defaultBlockState());
        fillAir(overworld, baseX - 5, baseY + 1, baseZ + 2, baseX + 5, baseY + 7, baseZ + 10);
        String mob = " {NoAI:1b,Silent:1b,Rotation:[180f,0f]";
        runServerCommand(server, "kill @e[type=!player]");
        runServerCommand(server, "summon cow " + (baseX - 2.5) + " " + (baseY + 1) + " " + (baseZ + 6.5) + mob + "}");
        runServerCommand(server, "summon sheep " + (baseX - 0.5) + " " + (baseY + 1) + " " + (baseZ + 6.5) + mob + "}");
        runServerCommand(server, "summon armor_stand " + (baseX + 1.5) + " " + (baseY + 1) + " " + (baseZ + 6.5)
                + " {Rotation:[180f,0f],ArmorItems:[{id:iron_boots,Count:1b},{id:iron_leggings,Count:1b},"
                + "{id:diamond_chestplate,Count:1b,tag:{Enchantments:[{id:protection,lvl:1}]}},{id:golden_helmet,Count:1b}]}");
        runServerCommand(server, "summon item " + (baseX + 3.5) + " " + (baseY + 1) + " " + (baseZ + 5.5)
                + " {Item:{id:diamond,Count:1b},Age:-32768,PickupDelay:32767}");
        overworld.setBlockAndUpdate(new BlockPos(baseX + 4, baseY + 1, baseZ + 7), Blocks.CHEST.defaultBlockState());
        overworld.setBlockAndUpdate(new BlockPos(baseX + 2, baseY + 1, baseZ + 4), Blocks.TORCH.defaultBlockState());
        runServerCommand(server, "replaceitem entity @a weapon.mainhand diamond_sword");
        runServerCommand(server, "replaceitem entity @a weapon.offhand torch");

        // Nether cavern balcony
        ServerLevel nether = server.getLevel(Level.NETHER);
        if (nether != null) {
            int[] nSite = findNetherCavern(nether);
            netherX = nSite[0];
            netherY = nSite[1];
            netherZ = nSite[2];
            fillSolid(nether, netherX - 2, netherY, netherZ - 2, netherX + 2, netherY, netherZ + 2, Blocks.OBSIDIAN.defaultBlockState());
            fillAir(nether, netherX - 3, netherY + 1, netherZ - 8, netherX + 3, netherY + 5, netherZ + 3);
            nether.setBlockAndUpdate(new BlockPos(netherX - 2, netherY + 1, netherZ - 2), Blocks.GLOWSTONE.defaultBlockState());
            nether.setBlockAndUpdate(new BlockPos(netherX + 2, netherY + 1, netherZ - 2), Blocks.GLOWSTONE.defaultBlockState());
            nether.setBlockAndUpdate(new BlockPos(netherX + 3, netherY + 3, netherZ - 9), Blocks.NETHERRACK.defaultBlockState());
            nether.setBlockAndUpdate(new BlockPos(netherX + 2, netherY + 3, netherZ - 9), Blocks.LAVA.defaultBlockState());
        }
    }

    private void prepareEndPlatform(IntegratedServer server) {
        ServerLevel end = server.getLevel(Level.END);
        if (end != null) {
            fillSolid(end, 32, 70, 32, 36, 70, 36, Blocks.OBSIDIAN.defaultBlockState());
            fillAir(end, 32, 71, 32, 36, 75, 36);
            end.setBlockAndUpdate(new BlockPos(33, 71, 33), Blocks.TORCH.defaultBlockState());
            end.setBlockAndUpdate(new BlockPos(35, 71, 35), Blocks.TORCH.defaultBlockState());
        }
    }

    private int[] findOverworldSite(ServerLevel level) {
        int[] fallback = null;
        for (int radius = 0; radius <= 768; radius += 48) {
            for (int dx = -radius; dx <= radius; dx += 48) {
                for (int dz = -radius; dz <= radius; dz += 48) {
                    if (Math.abs(dx) != radius && Math.abs(dz) != radius && radius != 0) {
                        continue;
                    }
                    Biome biome = level.getBiome(new BlockPos(dx, 70, dz));
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dx, dz);
                    if (biome.getPrecipitation() == Biome.Precipitation.RAIN && y >= 64 && y <= 90) {
                        if (fallback == null) {
                            fallback = new int[]{dx, dz};
                        }
                        int y16 = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dx, dz - 16);
                        int y32 = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dx, dz - 32);
                        if (y16 <= y + 2 && y32 <= y + 4) {
                            return new int[]{dx, dz};
                        }
                    }
                }
            }
        }
        return fallback != null ? fallback : new int[]{0, 0};
    }

    private int[] findNetherCavern(ServerLevel nether) {
        int bestX = 0;
        int bestY = 64;
        int bestZ = 0;
        int bestAir = -1;
        int[] coords = {0, 48, -48, 96, -96};
        int[] ys = {56, 66, 76};
        for (int cx : coords) {
            for (int cz : coords) {
                for (int cy : ys) {
                    int air = 0;
                    for (int dx = -3; dx <= 3; dx++) {
                        for (int dy = 1; dy <= 4; dy++) {
                            for (int dz = -12; dz <= -1; dz++) {
                                if (nether.isEmptyBlock(new BlockPos(cx + dx, cy + dy, cz + dz))) {
                                    air++;
                                }
                            }
                        }
                    }
                    if (air > bestAir) {
                        bestAir = air;
                        bestX = cx;
                        bestY = cy;
                        bestZ = cz;
                    }
                }
            }
        }
        return new int[]{bestX, bestY, bestZ};
    }

    private void transition(Phase next) {
        phase = next;
        waitTicks = 0;
        stepPrepared = false;
    }

    private boolean waitUntilChunksReady(Minecraft mc, int minTicks, int maxTicks) {
        waitTicks++;
        if (waitTicks < minTicks) {
            return false;
        }
        return mc.levelRenderer.hasRenderedAllChunks() || waitTicks >= maxTicks;
    }

    private void capture(Minecraft mc, String fileName) throws IOException {
        mc.options.tutorialStep = TutorialSteps.NONE;
        mc.getToasts().clear();
        RenderTarget target = mc.getMainRenderTarget();
        File outFile = new File(outputDir, fileName);
        try (NativeImage image = Screenshot.takeScreenshot(target.width, target.height, target)) {
            image.writeToFile(outFile);
        }
        capturedScenes.add(fileName);
        LOGGER.info("Captured M3 scene {} ({}x{}, glErrors={})",
                fileName, target.width, target.height, GlCoreContext.get().getGlErrorCount());
    }

    private void fillSolid(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    level.setBlockAndUpdate(new BlockPos(x, y, z), state);
                }
            }
        }
    }

    private void fillAir(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1) {
        fillSolid(level, x0, y0, z0, x1, y1, z1, Blocks.AIR.defaultBlockState());
    }

    private void teleportPlayer(Minecraft mc, net.minecraft.resources.ResourceKey<Level> dimension,
                                double x, double y, double z, float yaw, float pitch) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) {
            return;
        }
        String playerName = mc.player.getGameProfile().getName();
        server.execute(() -> {
            ServerLevel target = server.getLevel(dimension);
            ServerPlayer sp = server.getPlayerList().getPlayerByName(playerName);
            if (target != null && sp != null) {
                sp.teleportTo(target, x, y, z, yaw, pitch);
            }
        });
    }

    private void snapClientLook(Minecraft mc, float yaw, float pitch) {
        if (mc.player == null) {
            return;
        }
        mc.player.yRot = yaw;
        mc.player.yRotO = yaw;
        mc.player.yHeadRot = yaw;
        mc.player.yHeadRotO = yaw;
        mc.player.xRot = pitch;
        mc.player.xRotO = pitch;
    }

    private void runCommand(Minecraft mc, String command) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> runServerCommand(server, command));
        }
    }

    private void runServerCommand(IntegratedServer server, String command) {
        server.getCommands().performCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static int parseLeadingFps(String fpsString) {
        if (fpsString == null || fpsString.isEmpty()) {
            return -1;
        }
        int end = 0;
        while (end < fpsString.length() && Character.isDigit(fpsString.charAt(end))) {
            end++;
        }
        if (end == 0) {
            return -1;
        }
        try {
            return Integer.parseInt(fpsString.substring(0, end));
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private void writeReport() throws IOException {
        String json = String.format(Locale.ROOT,
                "{\n"
                        + "  \"minecraftVersion\": \"1.16.1\",\n"
                        + "  \"lwjglVersion\": \"%s\",\n"
                        + "  \"javaVersion\": \"%s\",\n"
                        + "  \"glRenderer\": \"%s\",\n"
                        + "  \"glVersion\": \"%s\",\n"
                        + "  \"pupilRendererEnabled\": %b,\n"
                        + "  \"glErrorCount\": %d,\n"
                        + "  \"worldSeed\": %d,\n"
                        + "  \"features\": {\n%s\n  },\n"
                        + "  \"scenes\": [\n%s\n  ]\n"
                        + "}\n",
                escapeJson(Version.getVersion()),
                escapeJson(System.getProperty("java.version", "unknown")),
                escapeJson(GlUtil.getRenderer()),
                escapeJson(GlUtil.getOpenGLVersion()),
                CorneaRuntimeSettings.isPupilRendererEnabled(),
                GlCoreContext.get().getGlErrorCount(),
                WORLD_SEED,
                String.join(",\n", featureReports),
                String.join(",\n", sceneReports));
        Files.write(new File(outputDir, "report.json").toPath(), json.getBytes(StandardCharsets.UTF_8));
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    private void saveStations(Minecraft mc) {
        try {
            Files.write(stationsFile(mc).toPath(), String.format(Locale.ROOT, "%d %d %d %d %d %d", baseX, baseY, baseZ, netherX, netherY, netherZ)
                    .getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void loadStations(Minecraft mc) {
        try {
            String[] parts = new String(Files.readAllBytes(stationsFile(mc).toPath()), StandardCharsets.UTF_8).split(" ");
            baseX = Integer.parseInt(parts[0]);
            baseY = Integer.parseInt(parts[1]);
            baseZ = Integer.parseInt(parts[2]);
            netherX = Integer.parseInt(parts[3]);
            netherY = Integer.parseInt(parts[4]);
            netherZ = Integer.parseInt(parts[5]);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static File stationsFile(Minecraft mc) {
        return new File(mc.gameDirectory, "saves/" + WORLD_FOLDER_NAME + "/" + STATIONS_FILE);
    }

    private static void copyRecursive(File from, File to) throws IOException {
        try (Stream<Path> files = Files.walk(from.toPath())) {
            for (Path file : (Iterable<Path>) files::iterator) {
                Files.copy(file, to.toPath().resolve(from.toPath().relativize(file)), StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private static void deleteRecursive(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursive(child);
            }
        }
        file.delete();
    }
}
