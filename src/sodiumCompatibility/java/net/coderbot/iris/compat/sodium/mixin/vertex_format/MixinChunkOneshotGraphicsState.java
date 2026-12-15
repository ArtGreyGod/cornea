package net.coderbot.iris.compat.sodium.mixin.vertex_format;

import dev.cornea.pupil.client.gl.attribute.GlVertexAttributeBinding;
import dev.cornea.pupil.client.gl.attribute.GlVertexFormat;
import dev.cornea.pupil.client.gl.buffer.VertexData;
import dev.cornea.pupil.client.render.chunk.backends.oneshot.ChunkOneshotGraphicsState;
import dev.cornea.pupil.client.render.chunk.format.ChunkMeshAttribute;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.compat.sodium.impl.IrisChunkShaderBindingPoints;
import net.coderbot.iris.compat.sodium.impl.vertex_format.IrisChunkMeshAttributes;
import org.apache.commons.lang3.ArrayUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChunkOneshotGraphicsState.class)
public abstract class MixinChunkOneshotGraphicsState {
	@Unique
	private GlVertexFormat<ChunkMeshAttribute> vertexFormat;

	@ModifyArg(method = "upload", remap = false,
			at = @At(value = "INVOKE",
					target = "dev/cornea/pupil/client/gl/device/CommandList.uploadData (" +
								"Ldev/cornea/pupil/client/gl/buffer/GlMutableBuffer;" +
								"Ldev/cornea/pupil/client/gl/buffer/VertexData;" +
							")V",
					remap = false))
	@SuppressWarnings("unchecked")
	private VertexData iris$captureVertexFormat(VertexData vertexData) {
		vertexFormat = (GlVertexFormat<ChunkMeshAttribute>) vertexData.format;

		return vertexData;
	}

	@ModifyArg(method = "upload", remap = false,
			at = @At(value = "INVOKE",
					target = "dev/cornea/pupil/client/gl/tessellation/TessellationBinding.<init> (" +
								"Ldev/cornea/pupil/client/gl/buffer/GlBuffer;" +
								"[Ldev/cornea/pupil/client/gl/attribute/GlVertexAttributeBinding;" +
								"Z" +
							")V",
					remap = false,
					ordinal = 0))
	private GlVertexAttributeBinding[] iris$addAdditionalBindings(GlVertexAttributeBinding[] base) {
		return BlockRenderingSettings.INSTANCE.shouldUseExtendedVertexFormat() ? ArrayUtils.addAll(base,
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.BLOCK_ID,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.BLOCK_ID)),
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.MID_TEX_COORD,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.MID_TEX_COORD)),
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.TANGENT,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.TANGENT)),
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.NORMAL,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.NORMAL)),
				new GlVertexAttributeBinding(IrisChunkShaderBindingPoints.MID_BLOCK,
						vertexFormat.getAttribute(IrisChunkMeshAttributes.MID_BLOCK))
		) : base;
	}
}
