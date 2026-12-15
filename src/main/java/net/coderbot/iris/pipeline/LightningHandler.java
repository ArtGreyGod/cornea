package net.coderbot.iris.pipeline;

import net.coderbot.iris.layer.InnerWrappedRenderType;
import net.coderbot.iris.layer.LightningRenderStateShard;
import net.minecraft.client.renderer.RenderType;

public class LightningHandler {
	/** The vanilla render type for lightning, but it lets the shader pack know that it is a lightning bolt. */
	public static final RenderType IRIS_LIGHTNING =
			new InnerWrappedRenderType("iris_lightning", RenderType.lightning(), new LightningRenderStateShard());
}
