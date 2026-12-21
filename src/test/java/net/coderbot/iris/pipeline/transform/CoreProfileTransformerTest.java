package net.coderbot.iris.pipeline.transform;

import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.coderbot.iris.gl.texture.TextureType;
import net.coderbot.iris.helpers.Tri;
import net.coderbot.iris.shaderpack.texture.TextureStage;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CoreProfileTransformerTest {
	private static final String VERTEX = "#version 120\nvoid main() { gl_Position = ftransform(); }\n";
	private static final String FRAGMENT = "#version 120\nvoid main() { gl_FragData[0] = vec4(1.0); }\n";
	private static final InputAvailability ALL = new InputAvailability(true, true, true);

	private static final Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> NO_TEXTURES = new Object2ObjectOpenHashMap<>();

	private static String normalize(String source) {
		return source.replaceAll("\\s+", " ").replaceAll(" ?([(),;{}=*\\[\\]]) ?", "$1");
	}

	private static String vertex(String source) {
		return normalize(TransformPatcher.patchAttributes(source, null, null, null, FRAGMENT, ALL, NO_TEXTURES).get(PatchShaderType.VERTEX));
	}

	private static String fragment(String source) {
		return normalize(TransformPatcher.patchAttributes(VERTEX, null, null, null, source, ALL, NO_TEXTURES).get(PatchShaderType.FRAGMENT));
	}

	private static String compositeFragment(String source) {
		return normalize(TransformPatcher.patchComposite(VERTEX, null, source, TextureStage.COMPOSITE_AND_FINAL, NO_TEXTURES).get(PatchShaderType.FRAGMENT));
	}

	private static void assertContains(String source, String expected) {
		assertTrue(source.contains(expected), () -> "Expected <" + expected + "> in:\n" + source);
	}

	private static void assertLacks(String source, String unexpected) {
		assertFalse(source.contains(unexpected), () -> "Unexpected <" + unexpected + "> in:\n" + source);
	}

	private static int count(String source, String regex) {
		Matcher matcher = Pattern.compile(regex).matcher(source);
		int count = 0;
		while (matcher.find()) {
			count++;
		}
		return count;
	}

	@Test
	void upgradesVersionAndDropsCoreExtensions() {
		String result = compositeFragment("#version 130\n#extension GL_ARB_shader_texture_lod : enable\n"
				+ "#extension GL_ARB_shader_image_load_store : enable\nvoid main() { gl_FragColor = vec4(1.0); }");
		assertTrue(result.startsWith("#version 410 core"), result);
		assertLacks(result, "GL_ARB_shader_texture_lod");
		assertContains(result, "GL_ARB_shader_image_load_store");
	}

	@Test
	void keepsVersionsNewerThan410() {
		assertTrue(compositeFragment("#version 430 compatibility\nvoid main() { gl_FragColor = vec4(1.0); }")
				.startsWith("#version 430 core"));
	}

	@Test
	void replacesVertexInputs() {
		String result = vertex("#version 120\nattribute vec4 mc_Entity;\nvarying vec4 color;\nvarying vec3 normal;\n"
				+ "varying vec2 uv;\nvoid main() { gl_Position = ftransform(); color = gl_Color * mc_Entity.x;"
				+ "normal = gl_NormalMatrix * gl_Normal; uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy; }");
		assertContains(result, "in vec4 mc_Entity;");
		assertContains(result, "out vec4 color;");
		assertContains(result, "layout(location=0)in vec4 iris_ffVertex;");
		assertContains(result, "layout(location=1)in vec4 iris_ffColor;");
		assertContains(result, "layout(location=2)in vec4 iris_ffMultiTexCoord0;");
		assertContains(result, "layout(location=5)in vec3 iris_ffNormal;");
		assertContains(result, "uniform mat4 iris_ffModelViewProjectionMatrix;");
		assertContains(result, "uniform mat3 iris_ffNormalMatrix;");
		assertLacks(result, "ftransform");
		assertLacks(result, "attribute ");
		assertLacks(result, "varying ");
		assertEquals(0, count(result, "\\bgl_(?!Position)"), result);
	}

	@Test
	void declaresVertexInputOnceWhenFtransformIsAlsoUsed() {
		String result = vertex("#version 120\nvarying vec4 pos;\n"
				+ "void main() { gl_Position = ftransform(); pos = gl_Vertex; }");
		assertEquals(1, count(result, "in vec4 iris_ffVertex;"), result);
	}

	@Test
	void replacesMatrixVariants() {
		String result = compositeFragment("#version 120\nvoid main() { gl_FragColor = gl_ProjectionMatrixInverse"
				+ " * gl_ModelViewMatrixTranspose * vec4(1.0); }");
		assertContains(result, "uniform mat4 iris_ffProjectionMatrixInverse;");
		assertContains(result, "uniform mat4 iris_ffModelViewMatrixTranspose;");
		assertContains(result, "iris_ffProjectionMatrixInverse*iris_ffModelViewMatrixTranspose");
		assertLacks(result, "inverse(");
		assertLacks(result, "transpose(");
	}

	@Test
	void replacesTextureFunctions() {
		String result = compositeFragment("#version 120\nuniform sampler2D a;\nuniform sampler2DShadow s;\n"
				+ "void main() { gl_FragColor = texture2D(a, vec2(0.0)) + texture2DLod(a, vec2(0.0), 1.0)"
				+ " + texture2DGradARB(a, vec2(0.0), vec2(0.0), vec2(0.0)) + shadow2D(s, vec3(0.0)).x; }");
		assertContains(result, "texture(a,vec2(");
		assertContains(result, "textureLod(a,");
		assertContains(result, "textureGrad(a,");
		assertContains(result, "vec4(texture(s,vec3(");
		assertEquals(0, count(result, "texture2D|shadow2D\\("), result);
	}

	@Test
	void renamesSamplersThatHideTheTextureFunction() {
		String result = fragment("#version 120\nuniform sampler2D texture;\n"
				+ "void main() { gl_FragData[0] = texture2D(texture, vec2(0.0)); }");
		assertContains(result, "uniform sampler2D gtexture;");
		assertContains(result, "texture(gtexture,");
	}

	@Test
	void keepsUserFunctionsThatLookLikeLegacyTextureFunctions() {
		String result = compositeFragment("#version 120\nuniform sampler2D a;\n"
				+ "vec4 texture2DRect(sampler2D s, vec2 uv) { return texture2D(s, uv); }\n"
				+ "void main() { gl_FragColor = texture2DRect(a, vec2(0.0)); }");
		assertContains(result, "iris_FragData0=texture2DRect(a,");
	}

	@Test
	void renamesIdentifiersThatBecameReserved() {
		String result = compositeFragment("#version 120\n"
				+ "void main() { float sample = 1.0; vec4 filter = vec4(sample); gl_FragColor = filter; }");
		assertEquals(0, count(result, "(?<!_)\\b(sample|filter)\\b"), result);
	}

	@Test
	void replacesFragmentOutputs() {
		String result = compositeFragment("#version 120\n"
				+ "void main() { gl_FragData[0] = vec4(1.0); gl_FragData[2].rgb = vec3(0.5); }");
		assertContains(result, "layout(location=0)out vec4 iris_FragData0;");
		assertContains(result, "layout(location=2)out vec4 iris_FragData2;");
		assertContains(result, "iris_FragData2.rgb=");
		assertLacks(result, "iris_FragData1");
	}

	@Test
	void wrapsMainForTheAlphaTestSoEarlyReturnsAreCovered() {
		String result = fragment("#version 120\n"
				+ "void main() { gl_FragData[0] = vec4(1.0); if (gl_FragCoord.x > 1.0) return; gl_FragData[0].a = 0.5; }");
		assertContains(result, "void irisMain(){");
		assertContains(result, "void main(){irisMain();");
		assertContains(result, "iris_FragData0.a;");
		assertContains(result, "uniform float iris_ffAlphaTestRef;");
		assertContains(result, "discard;");
	}

	@Test
	void alphaTestUsesUserDeclaredOutputAtLocationZero() {
		String result = fragment("#version 330 compatibility\nlayout(location = 1) out vec4 second;\n"
				+ "layout(location = 0) out vec4 first;\nvoid main() { first = vec4(1.0); second = vec4(0.0); }");
		assertContains(result, "first.a;");
	}

	@Test
	void upgradesComputeShaders() {
		String result = normalize(TransformPatcher.patchCompute("#version 430 compatibility\nlayout(local_size_x = 8) in;\n"
				+ "uniform sampler2D a;\nlayout(rgba8) uniform image2D img;\n"
				+ "void main() { imageStore(img, ivec2(0), texture2D(a, vec2(0.0))); }", TextureStage.SHADOWCOMP, NO_TEXTURES));
		assertTrue(result.startsWith("#version 430 core"), result);
		assertContains(result, "texture(a,vec2(");
		assertLacks(result, "iris_ffAlphaTest");
	}

	@Test
	void renamesCustomTexturesOnlyWhenTypeAndStageMatch() {
		Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textures = new Object2ObjectOpenHashMap<>();
		textures.put(new Tri<>("depthtex0", TextureType.TEXTURE_3D, TextureStage.COMPOSITE_AND_FINAL), "custom0");
		textures.put(new Tri<>("colortex1", TextureType.TEXTURE_3D, TextureStage.COMPOSITE_AND_FINAL), "custom1");
		textures.put(new Tri<>("colortex2", TextureType.TEXTURE_2D, TextureStage.DEFERRED), "custom2");
		String result = normalize(TransformPatcher.patchComposite(VERTEX, null, "#version 130\nuniform sampler3D depthtex0;\n"
				+ "uniform sampler2D colortex1;\nuniform sampler2D colortex2;\nvoid main() { gl_FragData[0] = texture3D(depthtex0, vec3(0.0))"
				+ " + texture2D(colortex1, vec2(0.0)) + texture2D(colortex2, vec2(0.0)); }",
				TextureStage.COMPOSITE_AND_FINAL, textures).get(PatchShaderType.FRAGMENT));
		assertContains(result, "uniform sampler3D custom0;");
		assertContains(result, "texture(custom0,vec3(");
		assertContains(result, "uniform sampler2D colortex1;");
		assertContains(result, "uniform sampler2D colortex2;");
	}

	@Test
	void compositesHaveNoAlphaTest() {
		assertLacks(compositeFragment(FRAGMENT), "iris_ffAlphaTest");
	}

	@Test
	void skipsAlphaTestWhenDynamicAlphaTestDisabledOrOverrideOff() {
		String disabled = normalize(TransformPatcher.patchSodiumTerrain(VERTEX, null, null, null, FRAGMENT, NO_TEXTURES, null, false)
				.get(PatchShaderType.FRAGMENT));
		assertLacks(disabled, "iris_ffAlphaTest");
		assertLacks(disabled, "discard;");

		String off = normalize(TransformPatcher.patchSodiumTerrain(VERTEX, null, null, null, FRAGMENT, NO_TEXTURES,
				net.coderbot.iris.gl.blending.AlphaTestOverride.OFF, true).get(PatchShaderType.FRAGMENT));
		assertLacks(off, "iris_ffAlphaTest");
		assertLacks(off, "discard;");

		String folded = normalize(TransformPatcher.patchSodiumTerrain(VERTEX, null, null, null, FRAGMENT, NO_TEXTURES,
				new net.coderbot.iris.gl.blending.AlphaTestOverride(
						new net.coderbot.iris.gl.blending.AlphaTest(net.coderbot.iris.gl.blending.AlphaTestFunction.GREATER, 0.1f)), true)
				.get(PatchShaderType.FRAGMENT));
		assertLacks(folded, "iris_ffAlphaTestFunc");
		assertContains(folded, "!(iris_alpha > 0.1f)");
		assertContains(folded, "discard;");
	}

	@Test
	void linksBuiltinVaryingsAcrossStages() {
		Map<PatchShaderType, String> result = TransformPatcher.patchAttributes(
				"#version 120\nvoid main() { gl_Position = ftransform(); gl_FrontColor = gl_Color; gl_TexCoord[0] = gl_MultiTexCoord0; }",
				null, null, null,
				"#version 120\nuniform sampler2D tex;\nvoid main() { gl_FragData[0] = texture2D(tex, gl_TexCoord[0].st) * gl_Color * gl_FogFragCoord; }",
				ALL, NO_TEXTURES);
		String vertex = normalize(result.get(PatchShaderType.VERTEX));
		String fragment = normalize(result.get(PatchShaderType.FRAGMENT));

		assertContains(vertex, "out vec4 iris_ffFrontColor;");
		assertContains(fragment, "in vec4 iris_ffFrontColor;");
		assertContains(vertex, "out vec4 iris_ffTexCoord0;");
		assertContains(fragment, "in vec4 iris_ffTexCoord0;");
		assertLacks(vertex, "iris_ffTexCoord[8]");
		// Only the fragment shader uses this one, but core GL still requires the previous stage to write it.
		assertContains(vertex, "out float iris_ffFogFragCoord;");
		assertContains(vertex, "iris_ffFogFragCoord=0.0");
	}

	@Test
	void declaresTheFogStructBeforeItsUniform() {
		String result = compositeFragment("#version 120\nvoid main() { gl_FragColor = gl_Fog.color * gl_Fog.density; }");
		int struct = result.indexOf("struct iris_FogParameters");
		int uniform = result.indexOf("uniform iris_FogParameters iris_ffFog;");
		assertTrue(struct >= 0 && uniform > struct, result);
	}

	@Test
	void sodiumTerrainKeepsItsOwnAttributes() {
		Map<PatchShaderType, String> result = TransformPatcher.patchSodiumTerrain(
				"#version 120\nvarying vec4 color;\nvoid main() { gl_Position = ftransform(); color = gl_Color; }",
				null, null, null, FRAGMENT, NO_TEXTURES);
		String vertex = normalize(result.get(PatchShaderType.VERTEX));
		assertContains(vertex, "in vec4 iris_Pos;");
		assertContains(vertex, "iris_getSectionOffset(int(iris_Pos.w))");
		assertContains(vertex, "in vec4 iris_Color;");
		assertLacks(vertex, "iris_ffVertex");
		assertContains(normalize(result.get(PatchShaderType.FRAGMENT)), "iris_ffAlphaTestRef");
	}

	@Test
	void coreProfileInputsBecomeLegacyOnes() {
		String vertex = vertex("#version 330 core\n"
				+ "in vec3 vaPosition;\nin ivec2 vaUV2;\nuniform mat4 modelViewMatrix, projectionMatrix;\nuniform vec3 chunkOffset;\nout vec2 light;\n"
				+ "void main() { gl_Position = projectionMatrix * modelViewMatrix * vec4(vaPosition + chunkOffset, 1.0); light = vaUV2; }");

		assertLacks(vertex, "vaPosition");
		assertContains(vertex, "iris_ffProjectionMatrix*iris_ffModelViewMatrix");
		assertContains(vertex, "ivec2(iris_ffMultiTexCoord");
		assertContains(vertex, "#version 410 core");
	}

	@Test
	void entityIdsComeFromTheVertexAttribute() {
		Map<PatchShaderType, String> result = TransformPatcher.patchAttributes(VERTEX, null, null, null,
				"#version 120\nuniform int entityId, blockEntityId;\nvoid main() { gl_FragData[0] = vec4(entityId, blockEntityId, 0.0, 1.0); }",
				ALL, NO_TEXTURES);
		String fragment = normalize(result.get(PatchShaderType.FRAGMENT));

		assertContains(fragment, "vec4(iris_entityInfo.x,iris_entityInfo.y");
		assertLacks(fragment, "uniform int entityId");
		assertContains(normalize(result.get(PatchShaderType.VERTEX)), "layout(location=10)in vec3 iris_Entity;");
	}

	@Test
	void entityDataPassesThroughTessellation() {
		Map<PatchShaderType, String> result = TransformPatcher.patchAttributes("#version 410 compatibility\nvoid main() { gl_Position = ftransform(); }", null,
				"#version 410 compatibility\nlayout(vertices = 3) out;\nvoid main() { gl_TessLevelInner[0] = 1.0; }",
				"#version 410 compatibility\nlayout(triangles) in;\nvoid main() { gl_Position = gl_in[0].gl_Position; }",
				"#version 410 compatibility\nuniform vec4 entityColor;\nuniform int entityId;\nout vec4 outColor0;\nvoid main() { outColor0 = entityColor * entityId; }",
				ALL, NO_TEXTURES);
		String fragment = normalize(result.get(PatchShaderType.FRAGMENT));

		assertContains(fragment, "entityColorTES*iris_entityInfoTES.x");
		assertContains(fragment, "layout(location=0)out vec4 outColor0;");
		assertContains(normalize(result.get(PatchShaderType.TESS_EVAL)), "patch in ivec3 iris_entityInfoTCS;");
	}

	@Test
	void declaresStandardUniformsThatThePackForgot() {
		String result = compositeFragment("#version 130\nuniform float far;\nfloat f(int moonPhase) { return far * moonPhase; }\n"
				+ "void main() { float wetness = f(worldDay % 9); gl_FragColor = vec4(wetness * worldTime); }");
		assertContains(result, "uniform int worldDay;");
		assertContains(result, "uniform int worldTime;");
		assertEquals(1, count(result, "uniform float far;"), result);
		assertLacks(result, "uniform int moonPhase;");
		assertLacks(result, "uniform float wetness;");
	}
}
