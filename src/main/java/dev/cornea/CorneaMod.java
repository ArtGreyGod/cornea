package dev.cornea;

import dev.cornea.glcore.CorneaGlCoreMod;
import dev.cornea.pupil.PupilMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.loader.api.FabricLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Client entrypoint for Cornea.
 */
public final class CorneaMod implements ClientModInitializer {
    public static final String MOD_ID = "cornea";
    private static final Logger LOGGER = LogManager.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        LOGGER.info("Cornea {} initialized (linked with {} {}, {} {}, Fabric API: {}, {})",
            version(),
            CorneaGlCoreMod.MOD_ID, CorneaGlCoreMod.version(),
            PupilMod.MOD_ID, PupilMod.version(),
            KeyBindingHelper.class.getSimpleName(),
            ResourceManagerHelper.class.getSimpleName());
    }

    /**
     * Returns the loaded mod version string, or "dev" if queried outside a loader container.
     */
    public static String version() {
        return FabricLoader.getInstance()
            .getModContainer(MOD_ID)
            .map(container -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("dev");
    }
}
