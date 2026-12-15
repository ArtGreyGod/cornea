package net.coderbot.iris.uniforms;

import net.coderbot.iris.gl.uniform.FloatSupplier;
import net.coderbot.iris.gl.uniform.UniformHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;

import static net.coderbot.iris.gl.uniform.UniformUpdateFrequency.ONCE;
import static net.coderbot.iris.gl.uniform.UniformUpdateFrequency.PER_TICK;

public class BiomeParameters {
	private static final Minecraft client = Minecraft.getInstance();

	public static void addBiomeUniforms(UniformHolder uniforms) {

		uniforms
				.uniform1i(PER_TICK, "biome", playerI(player ->
						Registry.BIOME.getId(player.level.getBiome(player.blockPosition()))))
				.uniform1i(PER_TICK, "biome_category", playerI(player ->
						player.level.getBiome(player.blockPosition()).getBiomeCategory().ordinal()))
				.uniform1i(PER_TICK, "biome_precipitation", playerI(player -> {
					Biome.Precipitation precipitation = player.level.getBiome(player.blockPosition()).getPrecipitation();
					switch (precipitation){
						case NONE: return 0;
						case RAIN: return 1;
						case SNOW: return 2;
					}
					throw new IllegalStateException("Unknown precipitation type:" + precipitation);
				}))
				.uniform1f(PER_TICK, "rainfall", playerF(player ->
						player.level.getBiome(player.blockPosition()).getDownfall()))
				.uniform1f(PER_TICK, "temperature", playerF(player ->
						player.level.getBiome(player.blockPosition()).getTemperature()))


				.uniform1i(ONCE, "PPT_NONE", () -> 0)
				.uniform1i(ONCE, "PPT_RAIN", () -> 1)
				.uniform1i(ONCE, "PPT_SNOW", () -> 2);




		addBiomes(uniforms);
		addCategories(uniforms);

	}

	/** Names that biomes got in 1.18, and what they are called here. */
	private static final String[][] RENAMED_BIOMES = {
			{"SNOWY_PLAINS", "SNOWY_TUNDRA"}, {"SPARSE_JUNGLE", "JUNGLE_EDGE"}, {"STONY_SHORE", "STONE_SHORE"},
			{"OLD_GROWTH_BIRCH_FOREST", "TALL_BIRCH_FOREST"}, {"OLD_GROWTH_PINE_TAIGA", "GIANT_TREE_TAIGA"},
			{"OLD_GROWTH_SPRUCE_TAIGA", "GIANT_SPRUCE_TAIGA"}, {"WINDSWEPT_HILLS", "MOUNTAINS"},
			{"WINDSWEPT_FOREST", "WOODED_MOUNTAINS"}, {"WINDSWEPT_GRAVELLY_HILLS", "GRAVELLY_MOUNTAINS"},
			{"WINDSWEPT_SAVANNA", "SHATTERED_SAVANNA"}, {"WOODED_BADLANDS", "WOODED_BADLANDS_PLATEAU"}
	};

	/**
	 * Biomes that don't exist here. Packs compare the current biome with lists of them, and the whole list would be
	 * ignored if one of the names was unknown.
	 */
	private static final String[] NEWER_BIOMES = {
			"DRIPSTONE_CAVES", "LUSH_CAVES", "DEEP_DARK", "MEADOW", "GROVE", "SNOWY_SLOPES", "FROZEN_PEAKS", "JAGGED_PEAKS",
			"STONY_PEAKS", "MANGROVE_SWAMP", "CHERRY_GROVE", "PALE_GARDEN"
	};

	public static Map<String, Integer> getBiomeDefines() {
		Map<String, Integer> defines = new LinkedHashMap<>();

		for (Biome biome : Registry.BIOME) {
			ResourceLocation id = Registry.BIOME.getKey(biome);
			if (id != null && id.getNamespace().equals("minecraft")) {
				defines.put("BIOME_" + id.getPath().toUpperCase(Locale.ROOT), Registry.BIOME.getId(biome));
			}
		}

		for (String[] names : RENAMED_BIOMES) {
			Integer id = defines.get("BIOME_" + names[1]);
			if (id != null) {
				defines.putIfAbsent("BIOME_" + names[0], id);
			}
		}

		for (String name : NEWER_BIOMES) {
			defines.putIfAbsent("BIOME_" + name, -1);
		}

		return defines;
	}

	public static void addBiomes(UniformHolder uniforms) {
		for (Biome biome : Registry.BIOME) {
			ResourceLocation id = Registry.BIOME.getKey(biome);
			if (id == null || !id.getNamespace().equals("minecraft")) {
				continue; // TODO: What should we do with non-standard biomes?
			}
			int rawId = Registry.BIOME.getId(biome);
			uniforms.uniform1i(ONCE, "BIOME_" + id.getPath().toUpperCase(Locale.ROOT), () -> rawId);
		}
	}

	public static void addCategories(UniformHolder uniforms) {
		Biome.BiomeCategory[] categories = Biome.BiomeCategory.values();
		for (int i = 0; i < categories.length; i++) {
			int finalI = i;
			uniforms.uniform1i(ONCE, "CAT_" + categories[i].getName().toUpperCase(Locale.ROOT), () -> finalI);
		}
	}

	static IntSupplier playerI(ToIntFunction<LocalPlayer> function) {
		return () -> {
			LocalPlayer player = client.player;
			if (player == null) {
				return 0; // TODO: I'm not sure what I'm supposed to do here?
			} else {
				return function.applyAsInt(player);
			}
		};
	}

	static FloatSupplier playerF(ToFloatFunction<LocalPlayer> function) {
		return () -> {
			LocalPlayer player = client.player;
			if (player == null) {
				return 0.0f; // TODO: I'm not sure what I'm supposed to do here?
			} else {
				return function.applyAsFloat(player);
			}
		};
	}

	@FunctionalInterface
	public interface ToFloatFunction<T> {
		/**
		 * Applies this function to the given argument.
		 *
		 * @param value the function argument
		 * @return the function result
		 */
		float applyAsFloat(T value);
	}
}
