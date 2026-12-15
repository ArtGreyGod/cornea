package net.coderbot.iris.config;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class CorneaRuntimeSettings {
	private static final boolean PUPIL_RENDERER_ENABLED = readPupilRendererSetting();

	private CorneaRuntimeSettings() {
	}

	public static boolean isPupilRendererEnabled() {
		return PUPIL_RENDERER_ENABLED;
	}

	private static boolean readPupilRendererSetting() {
		if (Boolean.getBoolean("cornea.disablePupil")) {
			return false;
		}

		Path config = FabricLoader.getInstance().getConfigDir().resolve("cornea.properties");
		if (!Files.isRegularFile(config)) {
			return true;
		}

		Properties properties = new Properties();
		try (InputStream input = Files.newInputStream(config)) {
			properties.load(input);
			return !"false".equalsIgnoreCase(properties.getProperty("usePupilRenderer", "true").trim());
		} catch (IOException exception) {
			System.err.println("[Cornea] Could not read config/cornea.properties; enabling Pupil renderer: " + exception);
			return true;
		}
	}
}
