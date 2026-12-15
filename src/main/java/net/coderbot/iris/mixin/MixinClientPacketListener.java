package net.coderbot.iris.mixin;

import net.coderbot.iris.Iris;
import net.coderbot.iris.block_rendering.BlockMaterialMapping;
import net.coderbot.iris.block_rendering.BlockRenderingSettings;
import net.coderbot.iris.shaderpack.IdMap;
import net.minecraft.network.protocol.game.ClientboundUpdateTagsPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class MixinClientPacketListener {
	@Shadow
	private Minecraft minecraft;

	@Inject(method = "handleLogin", at = @At("TAIL"))
	private void iris$showUpdateMessage(ClientboundLoginPacket arg, CallbackInfo ci) {
		if (this.minecraft.player == null) {
			return;
		}

		Iris.getUpdateChecker().getUpdateMessage().ifPresent(msg ->
			this.minecraft.player.displayClientMessage(msg, false));
	}

	// The pipeline is usually created before the server has sent the block tags, so look the tags up again.
	@Inject(method = "handleUpdateTags", at = @At("RETURN"))
	private void iris$onTagsUpdated(ClientboundUpdateTagsPacket packet, CallbackInfo ci) {
		Iris.getCurrentPack().ifPresent(pack -> {
			IdMap idMap = pack.getIdMap();

			if (idMap.getTagEntries().values().stream().anyMatch(tags -> !tags.isEmpty())
					&& Minecraft.getInstance().isSameThread()) {
				// This also rebuilds the chunks if something changed.
				BlockRenderingSettings.INSTANCE.setBlockStateIds(
					BlockMaterialMapping.createBlockStateIdMap(idMap.getBlockProperties(), idMap.getTagEntries()));
			}
		});
	}
}
