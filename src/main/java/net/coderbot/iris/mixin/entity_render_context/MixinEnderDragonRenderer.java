package net.coderbot.iris.mixin.entity_render_context;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.shaderpack.materialmap.NamespacedId;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the beam of end crystals its own entity ID. */
@Mixin(EnderDragonRenderer.class)
public class MixinEnderDragonRenderer {
	@Unique
	private static final NamespacedId END_BEAM = new NamespacedId("minecraft", "end_crystal_beam");

	@Unique
	private static int iris$previousEntity;

	@Inject(method = "renderCrystalBeams", at = @At("HEAD"))
	private static void iris$setBeamId(float x, float y, float z, float tickDelta, int age, PoseStack poseStack,
									   MultiBufferSource bufferSource, int light, CallbackInfo ci) {
		iris$previousEntity = CapturedRenderingState.INSTANCE.getCurrentRenderedEntity();

		Object2IntFunction<NamespacedId> entityIds = BlockRenderingSettings.INSTANCE.getEntityIds();
		if (entityIds != null) {
			CapturedRenderingState.INSTANCE.setCurrentEntity(entityIds.applyAsInt(END_BEAM));
		}
	}

	@Inject(method = "renderCrystalBeams", at = @At("RETURN"))
	private static void iris$restoreId(CallbackInfo ci) {
		CapturedRenderingState.INSTANCE.setCurrentEntity(iris$previousEntity);
	}
}
