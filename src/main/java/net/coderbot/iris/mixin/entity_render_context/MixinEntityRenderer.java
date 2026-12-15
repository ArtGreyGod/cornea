package net.coderbot.iris.mixin.entity_render_context;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.shaderpack.materialmap.NamespacedId;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives name tags their own entity ID. */
@Mixin(EntityRenderer.class)
public class MixinEntityRenderer<T extends Entity> {
	@Unique
	private static final NamespacedId NAME_TAG = new NamespacedId("minecraft", "name_tag");

	@Unique
	private int iris$previousEntity;

	@Inject(method = "renderNameTag", at = @At("HEAD"))
	private void iris$setNameTagId(T entity, Component name, PoseStack poseStack, MultiBufferSource bufferSource, int light, CallbackInfo ci) {
		iris$previousEntity = CapturedRenderingState.INSTANCE.getCurrentRenderedEntity();

		Object2IntFunction<NamespacedId> entityIds = BlockRenderingSettings.INSTANCE.getEntityIds();
		if (entityIds != null) {
			CapturedRenderingState.INSTANCE.setCurrentEntity(entityIds.applyAsInt(NAME_TAG));
		}
	}

	@Inject(method = "renderNameTag", at = @At("RETURN"))
	private void iris$restoreId(CallbackInfo ci) {
		CapturedRenderingState.INSTANCE.setCurrentEntity(iris$previousEntity);
	}
}
