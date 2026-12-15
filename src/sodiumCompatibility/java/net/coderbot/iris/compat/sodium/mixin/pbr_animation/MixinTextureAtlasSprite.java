package net.coderbot.iris.compat.sodium.mixin.pbr_animation;

import dev.cornea.pupil.client.render.texture.SpriteUtil;
import net.coderbot.iris.texture.pbr.PBRSpriteHolder;
import net.coderbot.iris.texture.pbr.TextureAtlasSpriteExtension;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SpriteUtil.class, remap = false)
public class MixinTextureAtlasSprite {
	@Inject(method = "markSpriteActive", at = @At("TAIL"))
	private static void iris$onSpriteMarkedActive(TextureAtlasSprite sprite, CallbackInfo ci) {
		PBRSpriteHolder pbrHolder = ((TextureAtlasSpriteExtension) (Object) sprite).getPBRHolder();
		if (pbrHolder != null) {
			TextureAtlasSprite normalSprite = pbrHolder.getNormalSprite();
			TextureAtlasSprite specularSprite = pbrHolder.getSpecularSprite();
			if (normalSprite != null) {
				SpriteUtil.markSpriteActive(normalSprite);
			}
			if (specularSprite != null) {
				SpriteUtil.markSpriteActive(specularSprite);
			}
		}
	}
}
