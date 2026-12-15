package net.coderbot.iris.compat.sodium.mixin.vertex_format;

import dev.cornea.pupil.client.model.vertex.type.ChunkVertexType;
import dev.cornea.pupil.client.render.SodiumWorldRenderer;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.compat.sodium.impl.vertex_format.IrisModelVertexFormats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Enables usage of the extended vertex format needed by Iris.
 */
@Mixin(SodiumWorldRenderer.class)
public class MixinSodiumWorldRenderer {
	@ModifyArg(method = "initRenderer()V", remap = false,
			at = @At(value = "INVOKE", remap = false,
					target = "dev/cornea/pupil/client/render/SodiumWorldRenderer.createChunkRenderBackend (" +
								"Ldev/cornea/pupil/client/gl/device/RenderDevice;" +
								"Ldev/cornea/pupil/client/gui/SodiumGameOptions;" +
								"Ldev/cornea/pupil/client/model/vertex/type/ChunkVertexType;" +
							")Ldev/cornea/pupil/client/render/chunk/ChunkRenderBackend;"))
	private ChunkVertexType iris$overrideVertexType(ChunkVertexType vertexType) {
		return BlockRenderingSettings.INSTANCE.shouldUseExtendedVertexFormat()
			? IrisModelVertexFormats.MODEL_VERTEX_XHFP : vertexType;
	}
}
