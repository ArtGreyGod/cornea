package net.coderbot.iris.shaderpack;

import com.google.common.collect.ImmutableList;
import net.coderbot.iris.Iris;
import net.coderbot.iris.features.FeatureFlags;
import net.coderbot.iris.gl.shader.StandardMacros;
import net.coderbot.iris.uniforms.BiomeParameters;
import net.minecraft.world.level.biome.Biome;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public class IrisDefines {
	private static final Pattern SEMVER_PATTERN = Pattern.compile("(?<major>\\d+)\\.(?<minor>\\d+)\\.*(?<bugfix>\\d*)(.*)");

	private static void define(List<StringPair> defines, String key) {
		defines.add(new StringPair(key, ""));
	}

	private static void define(List<StringPair> defines, String key, String value) {
		defines.add(new StringPair(key, value));
	}

	/**
	 * Creates a define for every feature flag that can be used on this system.
	 */
	public static List<StringPair> createFeatureDefines() {
		List<StringPair> defines = new ArrayList<>();

		for (FeatureFlags flag : FeatureFlags.values()) {
			if (flag.isUsable()) {
				define(defines, "IRIS_FEATURE_" + flag.name());

				if (flag == FeatureFlags.TESSELLATION_SHADERS) {
					define(defines, "IRIS_FEATURE_TESSELATION_SHADERS");
				}
			}
		}

		return defines;
	}

	public static ImmutableList<StringPair> createIrisReplacements() {
		ArrayList<StringPair> s = new ArrayList<>(StandardMacros.createStandardEnvironmentDefines());
		define(s, "PPT_NONE", "0");
		define(s, "PPT_RAIN", "1");
		define(s, "PPT_SNOW", "2");
		define(s, "BIOME_SWAMP_HILLS", "-1");

		BiomeParameters.getBiomeDefines().forEach((name, id) -> define(s, name, String.valueOf(id)));

		Biome.BiomeCategory[] categories = Biome.BiomeCategory.values();
		for (int i = 0; i < categories.length; i++) {
            define(s, "CAT_" + categories[i].getName().toUpperCase(Locale.ROOT), String.valueOf(i));
		}

		return ImmutableList.copyOf(s);
	}
}
