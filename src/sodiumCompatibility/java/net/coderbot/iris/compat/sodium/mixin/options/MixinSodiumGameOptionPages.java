package net.coderbot.iris.compat.sodium.mixin.options;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.cornea.pupil.client.gui.SodiumGameOptionPages;
import dev.cornea.pupil.client.gui.options.Option;
import dev.cornea.pupil.client.gui.options.OptionGroup;
import dev.cornea.pupil.client.gui.options.storage.MinecraftOptionsStorage;
import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.impl.options.IrisSodiumOptions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Adds the Iris-specific options / option changes to the Sodium game options pages.
 */
@Mixin(SodiumGameOptionPages.class)
public class MixinSodiumGameOptionPages {
	@Shadow(remap = false)
	@Final
	private static MinecraftOptionsStorage vanillaOpts;

	@Redirect(method = "general", remap = false,
			slice = @Slice(
					from = @At(value = "CONSTANT", args = "stringValue=View Distance"),
					to = @At(value = "CONSTANT", args = "stringValue=Brightness")
			),
			at = @At(value = "INVOKE", remap = false,
					target = "dev/cornea/pupil/client/gui/options/OptionGroup$Builder.add(" +
							"Ldev/cornea/pupil/client/gui/options/Option;" +
							")Ldev/cornea/pupil/client/gui/options/OptionGroup$Builder;"),
			allow = 1)
	private static OptionGroup.Builder iris$addMaxShadowDistanceOption(OptionGroup.Builder builder,
																	   Option<?> candidate) {
		builder.add(candidate);
		builder.add(IrisSodiumOptions.createMaxShadowDistanceSlider(vanillaOpts));

		return builder;
	}

	@Redirect(method = "quality", remap = false,
			slice = @Slice(
					from = @At(value = "CONSTANT", args = "stringValue=Graphics Quality"),
					to = @At(value = "CONSTANT", args = "stringValue=Clouds Quality")
			),
			at = @At(value = "INVOKE", remap = false,
					target = "dev/cornea/pupil/client/gui/options/OptionGroup$Builder.add(" +
								"Ldev/cornea/pupil/client/gui/options/Option;" +
							")Ldev/cornea/pupil/client/gui/options/OptionGroup$Builder;"),
			allow = 1)
	private static OptionGroup.Builder iris$replaceGraphicsQualityButton(OptionGroup.Builder builder, Option<?> candidate) {
		if (!Iris.getIrisConfig().areShadersEnabled() && GlStateManager.supportsFramebufferBlit()) {
			builder.add(candidate);
		} else {
			builder.add(IrisSodiumOptions.createLimitedVideoSettingsButton(vanillaOpts));
		}

		// The general page has no space left, and these pages can't scroll.
		return builder.add(IrisSodiumOptions.createColorSpaceButton(vanillaOpts));
	}
}
