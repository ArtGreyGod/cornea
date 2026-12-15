package net.coderbot.iris.pipeline;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntFunction;

import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.pipeline.transform.PatchShaderType;
import net.coderbot.iris.pipeline.transform.TransformPatcher;
import net.coderbot.iris.shaderpack.ProgramSet;
import net.coderbot.iris.shaderpack.ProgramSource;
import net.coderbot.iris.uniforms.CommonUniforms;
import net.coderbot.iris.uniforms.custom.CustomUniforms;
import net.coderbot.iris.uniforms.builtin.BuiltinReplacementUniforms;

public class SodiumTerrainPipeline {
	Optional<String> terrainSolidVertex = Optional.empty();
	Optional<String> terrainSolidGeometry = Optional.empty();
	Optional<String> terrainSolidFragment = Optional.empty();
	Optional<String> terrainCutoutVertex = Optional.empty();
	Optional<String> terrainCutoutGeometry = Optional.empty();
	Optional<String> terrainCutoutFragment = Optional.empty();
	Optional<String> translucentVertex = Optional.empty();
	Optional<String> translucentGeometry = Optional.empty();
	Optional<String> translucentFragment = Optional.empty();
	Optional<String> shadowVertex = Optional.empty();
	Optional<String> shadowGeometry = Optional.empty();
	Optional<String> shadowFragment = Optional.empty();
	//GlFramebuffer framebuffer;
	ProgramSet programSet;

	private final WorldRenderingPipeline parent;
	private final CustomUniforms customUniforms;

	private final IntFunction<ProgramSamplers> createTerrainSamplers;
	private final IntFunction<ProgramSamplers> createShadowSamplers;

	private final IntFunction<ProgramImages> createTerrainImages;
	private final IntFunction<ProgramImages> createShadowImages;

	public SodiumTerrainPipeline(WorldRenderingPipeline parent,
								 ProgramSet programSet, IntFunction<ProgramSamplers> createTerrainSamplers,
								 IntFunction<ProgramSamplers> createShadowSamplers,
								 IntFunction<ProgramImages> createTerrainImages,
								 IntFunction<ProgramImages> createShadowImages,
								 CustomUniforms customUniforms) {
		this.customUniforms = customUniforms;
		this.parent = Objects.requireNonNull(parent);

		Optional<ProgramSource> terrainSource = first(programSet.getGbuffersTerrain(), programSet.getGbuffersTexturedLit(), programSet.getGbuffersTextured(), programSet.getGbuffersBasic());
		Optional<ProgramSource> terrainSolidSource = first(programSet.getGbuffersTerrainSolid(), terrainSource);
		Optional<ProgramSource> terrainCutoutSource = first(programSet.getGbuffersTerrainCutout(), terrainSource);
		Optional<ProgramSource> translucentSource = first(programSet.getGbuffersWater(), terrainSource);
		Optional<ProgramSource> shadowSource = programSet.getShadow();

		this.programSet = programSet;

		terrainSolidSource.ifPresent(sources -> {
			Map<PatchShaderType, String> result = TransformPatcher.patchSodiumTerrain(
				sources.getVertexSource().orElse(null),
				sources.getGeometrySource().orElse(null),
				sources.getFragmentSource().orElse(null), parent.getTextureMap());
			terrainSolidVertex = Optional.ofNullable(result.get(PatchShaderType.VERTEX));
			terrainSolidGeometry = Optional.ofNullable(result.get(PatchShaderType.GEOMETRY));
			terrainSolidFragment = Optional.ofNullable(result.get(PatchShaderType.FRAGMENT));

			ShaderPrinter.printProgram(sources.getName() + "_sodium_solid").addSources(result).print();
		});

		terrainCutoutSource.ifPresent(sources -> {
			Map<PatchShaderType, String> result = TransformPatcher.patchSodiumTerrain(
				sources.getVertexSource().orElse(null),
				sources.getGeometrySource().orElse(null),
				sources.getFragmentSource().orElse(null), parent.getTextureMap());
			terrainCutoutVertex = Optional.ofNullable(result.get(PatchShaderType.VERTEX));
			terrainCutoutGeometry = Optional.ofNullable(result.get(PatchShaderType.GEOMETRY));
			terrainCutoutFragment = Optional.ofNullable(result.get(PatchShaderType.FRAGMENT));

			ShaderPrinter.printProgram(sources.getName() + "_sodium_cutout").addSources(result).print();
		});

		translucentSource.ifPresent(sources -> {
			Map<PatchShaderType, String> result = TransformPatcher.patchSodiumTerrain(
				sources.getVertexSource().orElse(null),
				sources.getGeometrySource().orElse(null),
				sources.getFragmentSource().orElse(null), parent.getTextureMap());
			translucentVertex = Optional.ofNullable(result.get(PatchShaderType.VERTEX));
			translucentGeometry = Optional.ofNullable(result.get(PatchShaderType.GEOMETRY));
			translucentFragment = Optional.ofNullable(result.get(PatchShaderType.FRAGMENT));

			ShaderPrinter.printProgram(sources.getName() + "_sodium").addSources(result).print();
		});

		shadowSource.ifPresent(sources -> {
			Map<PatchShaderType, String> result = TransformPatcher.patchSodiumTerrain(
				sources.getVertexSource().orElse(null),
				sources.getGeometrySource().orElse(null),
				sources.getFragmentSource().orElse(null), parent.getTextureMap());
			shadowVertex = Optional.ofNullable(result.get(PatchShaderType.VERTEX));
			shadowGeometry = Optional.ofNullable(result.get(PatchShaderType.GEOMETRY));
			shadowFragment = Optional.ofNullable(result.get(PatchShaderType.FRAGMENT));

			ShaderPrinter.printProgram(sources.getName() + "_sodium").addSources(result).print();
		});

		this.createTerrainSamplers = createTerrainSamplers;
		this.createShadowSamplers = createShadowSamplers;
		this.createTerrainImages = createTerrainImages;
		this.createShadowImages = createShadowImages;
	}

	public Optional<String> getTerrainSolidVertexShaderSource() {
		return terrainSolidVertex;
	}

	public Optional<String> getTerrainSolidGeometryShaderSource() {
		return terrainSolidGeometry;
	}

	public Optional<String> getTerrainSolidFragmentShaderSource() {
		return terrainSolidFragment;
	}

	public Optional<String> getTerrainCutoutVertexShaderSource() {
		return terrainCutoutVertex;
	}

	public Optional<String> getTerrainCutoutGeometryShaderSource() {
		return terrainCutoutGeometry;
	}

	public Optional<String> getTerrainCutoutFragmentShaderSource() {
		return terrainCutoutFragment;
	}

	public Optional<String> getTranslucentVertexShaderSource() {
		return translucentVertex;
	}

	public Optional<String> getTranslucentGeometryShaderSource() {
		return translucentGeometry;
	}

	public Optional<String> getTranslucentFragmentShaderSource() {
		return translucentFragment;
	}

	public Optional<String> getShadowVertexShaderSource() {
		return shadowVertex;
	}

	public Optional<String> getShadowGeometryShaderSource() {
		return shadowGeometry;
	}

	public Optional<String> getShadowFragmentShaderSource() {
		return shadowFragment;
	}

	public ProgramUniforms initUniforms(int programId) {
		ProgramUniforms.Builder uniforms = ProgramUniforms.builder("<sodium shaders>", programId);

		CommonUniforms.addCommonUniforms(uniforms, programSet.getPack().getIdMap(), programSet.getPackDirectives(), parent.getFrameUpdateNotifier());
		customUniforms.assignTo(uniforms);
		BuiltinReplacementUniforms.addBuiltinReplacementUniforms(uniforms);

		ProgramUniforms built = uniforms.buildUniforms();
		customUniforms.mapholderToPass(uniforms, built);

		return built;
	}

	public CustomUniforms getCustomUniforms() {
		return customUniforms;
	}

	public boolean hasShadowPass() {
		return createShadowSamplers != null;
	}

	public ProgramSamplers initTerrainSamplers(int programId) {
		return createTerrainSamplers.apply(programId);
	}

	public ProgramSamplers initShadowSamplers(int programId) {
		return createShadowSamplers.apply(programId);
	}

	public ProgramImages initTerrainImages(int programId) {
		return createTerrainImages.apply(programId);
	}

	public ProgramImages initShadowImages(int programId) {
		return createShadowImages.apply(programId);
	}

	/*public void bindFramebuffer() {
		this.framebuffer.bind();
	}

	public void unbindFramebuffer() {
		GlStateManager.bindFramebuffer(GL30C.GL_FRAMEBUFFER, 0);
	}*/

	@SafeVarargs
	private static <T> Optional<T> first(Optional<T>... candidates) {
		for (Optional<T> candidate : candidates) {
			if (candidate.isPresent()) {
				return candidate;
			}
		}

		return Optional.empty();
	}
}
