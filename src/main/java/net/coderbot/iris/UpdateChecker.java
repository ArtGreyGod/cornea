package net.coderbot.iris;

import net.coderbot.iris.config.IrisConfig;
import net.fabricmc.loader.api.Version;
import net.minecraft.network.chat.Component;

import java.util.Optional;

/** Update checks are intentionally disabled in Cornea. */
public final class UpdateChecker {
	public UpdateChecker(Version version) {
	}

	public void checkForUpdates(IrisConfig config) {
		// Cornea never makes update-check network requests.
	}

	public Optional<Component> getUpdateMessage() {
		return Optional.empty();
	}
}
