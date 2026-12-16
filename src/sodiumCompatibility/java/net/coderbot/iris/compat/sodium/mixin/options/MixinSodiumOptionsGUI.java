package net.coderbot.iris.compat.sodium.mixin.options;

import com.google.common.collect.ImmutableList;
import dev.cornea.pupil.client.gui.SodiumOptionsGUI;
import dev.cornea.pupil.client.gui.options.OptionPage;
import dev.cornea.pupil.client.gui.theme.Theme;
import net.coderbot.iris.gui.screen.HudHideable;
import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TranslatableComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Adds our Shader Packs tab to Pupil's settings.
 */
@Mixin(SodiumOptionsGUI.class)
public class MixinSodiumOptionsGUI extends Screen implements HudHideable {
	@Shadow(remap = false)
	@Final
	private List<OptionPage> pages;

	@Unique
	private OptionPage shaderPacks;

	// make compiler happy
	protected MixinSodiumOptionsGUI(Component title) {
		super(title);
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void iris$onInit(Screen prevScreen, CallbackInfo ci) {
		String shaderPacksTranslated = new TranslatableComponent("options.iris.shaderPackSelection.title").getString();
		shaderPacks = new OptionPage(shaderPacksTranslated, Theme.SHADERS, ImmutableList.of());
		pages.add(shaderPacks);
	}

	@Inject(method = "setPage", at = @At("HEAD"), remap = false, cancellable = true)
	private void iris$onSetPage(OptionPage page, CallbackInfo ci) {
		if (page == shaderPacks) {
			Minecraft.getInstance().setScreen(new ShaderPackScreen(this));
			ci.cancel();
		}
	}
}
