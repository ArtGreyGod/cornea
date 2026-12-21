package net.coderbot.iris.mixin;

import dev.cornea.glcore.gl.GlCoreContext;
import net.coderbot.iris.gl.BooleanStateExtended;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com/mojang/blaze3d/platform/GlStateManager$BooleanState")
public class MixinBooleanState implements BooleanStateExtended {
	@Shadow
	@Final
	private int state;
	@Shadow
	private boolean enabled;
	@Unique
	private boolean stateUnknown;

	@Inject(method = "setEnabled", at = @At("HEAD"), cancellable = true)
	private void iris$setUnknownState(boolean enable, CallbackInfo ci) {
		if (stateUnknown) {
			ci.cancel();
			this.enabled = enable;
			stateUnknown = false;
			if (enable) {
				GL11.glEnable(this.state);
			} else {
				GL11.glDisable(this.state);
			}
			GlCoreContext.get().state().setCoreCapability(this.state, enable);
		}
	}

	@Override
	public void setUnknownState() {
		stateUnknown = true;
	}
}
