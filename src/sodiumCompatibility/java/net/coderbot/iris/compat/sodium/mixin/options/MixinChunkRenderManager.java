package net.coderbot.iris.compat.sodium.mixin.options;

import dev.cornea.pupil.client.gui.SodiumGameOptions;
import dev.cornea.pupil.client.render.chunk.ChunkRenderManager;
import net.coderbot.iris.Iris;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Disables fog occlusion when a shader pack is enabled, since shaders are not guaranteed to actually implement fog.
 */
@Mixin(ChunkRenderManager.class)
public class MixinChunkRenderManager {
	@Redirect(method = "setup", remap = false,
			at = @At(value = "FIELD",
					target = "dev/cornea/pupil/client/gui/SodiumGameOptions$AdvancedSettings.useFogOcclusion : Z",
					remap = false))
	private boolean iris$disableFogOcclusion(SodiumGameOptions.AdvancedSettings settings) {
		if (Iris.getCurrentPack().isPresent()) {
			return false;
		} else {
			return settings.useFogOcclusion;
		}
	}
}
