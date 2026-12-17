package net.coderbot.iris.compat.sodium.mixin.vertex_format;

import dev.cornea.pupil.client.gl.attribute.GlVertexAttributeBinding;
import dev.cornea.pupil.client.model.vertex.type.ChunkVertexType;
import dev.cornea.pupil.client.render.chunk.region.RegionChunkRenderBackend;
import dev.cornea.pupil.client.render.chunk.region.RegionGraphicsState;
import dev.cornea.pupil.client.render.chunk.shader.ChunkRenderShaderBackend;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.compat.sodium.impl.IrisChunkShaderBindingPoints;
import net.coderbot.iris.compat.sodium.impl.vertex_format.IrisChunkMeshAttributes;
import org.apache.commons.lang3.ArrayUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(RegionChunkRenderBackend.class)
public abstract class MixinRegionChunkRenderBackend extends ChunkRenderShaderBackend<RegionGraphicsState> {
	public MixinRegionChunkRenderBackend(ChunkVertexType vertexType) {
		// make compiler happy
		super(vertexType);
	}

	@ModifyArg(method = "createTessellation", remap = false,
			at = @At(value = "INVOKE",
					target = "dev/cornea/pupil/client/gl/tessellation/TessellationBinding.<init>(" +
								"Ldev/cornea/pupil/client/gl/buffer/GlBuffer;" +
								"[Ldev/cornea/pupil/client/gl/attribute/GlVertexAttributeBinding;" +
							")V",
					remap = false,
					ordinal = 0))
	private GlVertexAttributeBinding[] iris$addAdditionalBindings(GlVertexAttributeBinding[] base) {
		return BlockRenderingSettings.INSTANCE.shouldUseExtendedVertexFormat() ? ArrayUtils.addAll(base,
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.NORMAL,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.NORMAL)),
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.TANGENT,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.TANGENT)),
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.MID_TEX_COORD,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.MID_TEX_COORD)),
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.BLOCK_ID,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.BLOCK_ID)),
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.MID_BLOCK,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.MID_BLOCK))
		) : base;
	}
}
