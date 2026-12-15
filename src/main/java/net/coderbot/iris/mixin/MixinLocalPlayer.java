package net.coderbot.iris.mixin;

import net.coderbot.iris.mixinterface.BiomeAmbienceInterface;
import net.coderbot.iris.mixinterface.LocalPlayerInterface;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AmbientSoundHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

@Mixin(LocalPlayer.class)
public class MixinLocalPlayer implements LocalPlayerInterface {
	@Shadow
	@Final
	private List<AmbientSoundHandler> ambientSoundHandlers;

	@Override
	public float iris$getConstantMood() {
		for (AmbientSoundHandler handler : this.ambientSoundHandlers) {
			if (handler instanceof BiomeAmbienceInterface) {
				return ((BiomeAmbienceInterface) handler).iris$getConstantMood();
			}
		}

		return 0.0F;
	}
}
