package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.cornea.pupil.client.render.chunk.passes.BlockRenderPass;

public interface ChunkRenderBackendExt {
	void iris$begin(PoseStack poseStack, BlockRenderPass pass);
}
