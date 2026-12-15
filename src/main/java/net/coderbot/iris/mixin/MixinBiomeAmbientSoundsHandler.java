package net.coderbot.iris.mixin;

import net.coderbot.iris.mixinterface.BiomeAmbienceInterface;
import net.minecraft.client.resources.sounds.BiomeAmbientSoundsHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.AmbientMoodSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keeps track of the cave mood like vanilla, but without starting over once the sound has been played.
 */
@Mixin(BiomeAmbientSoundsHandler.class)
public class MixinBiomeAmbientSoundsHandler implements BiomeAmbienceInterface {
	@Unique
	private float iris$constantMood;

	// method_26271 is the lambda in tick() that handles the mood sound
	@Redirect(method = "method_26271", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBrightness(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/BlockPos;)I", ordinal = 0))
	private int iris$calculateConstantMood(Level level, LightLayer layer, BlockPos pos, AmbientMoodSettings settings) {
		int skyLight = level.getBrightness(layer, pos);

		if (skyLight > 0) {
			this.iris$constantMood -= (float) skyLight / (float) level.getMaxLightLevel() * 0.001F;
		} else {
			this.iris$constantMood -= (float) (level.getBrightness(LightLayer.BLOCK, pos) - 1) / (float) settings.getTickDelay();
		}

		this.iris$constantMood = Mth.clamp(this.iris$constantMood, 0.0F, 1.0F);

		return skyLight;
	}

	@Override
	public float iris$getConstantMood() {
		return iris$constantMood;
	}
}
