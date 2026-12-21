package net.coderbot.iris.shaderpack;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import net.coderbot.iris.shaderpack.include.IncludeGraph;
import net.coderbot.iris.shaderpack.option.ShaderPackOptions;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import com.google.common.collect.ImmutableSet;
import net.coderbot.iris.test.IrisTests;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PackDirectivesTest {
	@Test
	void explicitFlipsOverrideDefaultsOnce() {
		assertEquals(ImmutableSet.of(0, 1, 3), ProgramDirectives.resolveFlips(
			new int[]{0, 1, 2}, ImmutableMap.of(1, true, 2, false, 3, true)));
	}

	@Test
	void independentWeatherRatesAndShadowSamplingOverrides() {
		PackDirectives pack = IrisTests.loadPackOrFail("ambient_occlusion_out_of_bounds")
			.getProgramSet(DimensionId.OVERWORLD).getPackDirectives();
		DispatchingDirectiveHolder holder = new DispatchingDirectiveHolder();
		pack.acceptDirectivesFrom(holder);
		ConstDirectiveParser.findDirectives("const float wetnessHalflife = 70.0;\n" +
			"const float drynessHalflife = 15.0;\n" +
			"const bool generateShadowColorMipmap = true;\n" +
			"const bool shadowColor7Mipmap = false;\n" +
			"const bool shadowcolor1MinMagNearest = true;").forEach(holder::processDirective);
		assertEquals(70f, pack.getWetnessHalfLife());
		assertEquals(15f, pack.getDrynessHalfLife());
		assertTrue(pack.getShadowDirectives().getColorSamplingSettings().get(0).getMipmap());
		assertFalse(pack.getShadowDirectives().getColorSamplingSettings().get(7).getMipmap());
		assertTrue(pack.getShadowDirectives().getColorSamplingSettings().get(1).getNearest());
	}

	@Test
	void malformedConstructorsNeverInvokeConsumers() {
		DispatchingDirectiveHolder holder = new DispatchingDirectiveHolder();
		holder.acceptConstVec2Directive("a", v -> fail());
		holder.acceptConstIVec3Directive("b", v -> fail());
		holder.acceptConstVec4Directive("c", v -> fail());
		ConstDirectiveParser.findDirectives("const vec2 a = x;\nconst ivec3 b = ivec3(2,3);\n" +
			"const vec4 c = vec4(1,2,3,4,);").forEach(holder::processDirective);
	}

	@Test
	void ignoresMalformedPropertiesWithoutLosingValidOnes(@TempDir Path root) {
		ShaderPackOptions options = new ShaderPackOptions(new IncludeGraph(root, ImmutableList.of()), ImmutableMap.of());
		ShaderProperties properties = new ShaderProperties("program.broken=true\ntexture.missing=foo\n" +
			"blend.bad=ONE ZERO NO_SUCH_MODE ZERO\nblend.short=ONE ZERO\n" +
			"blend.valid=ONE  ZERO ONE ZERO\nclouds=false\nprogram.world_main/begin.enabled=false\n",
			options, IrisTests.TEST_ENVIRONMENT_DEFINES);
		assertEquals(CloudSetting.OFF, properties.getCloudSetting());
		assertEquals(ImmutableSet.of("valid"), properties.getBlendModeOverrides().keySet());
		assertEquals("false", properties.getConditionallyEnabledPrograms().get("world_main/begin"));
	}
}
