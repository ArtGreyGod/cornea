package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import dev.cornea.pupil.client.gl.device.RenderDevice;
import dev.cornea.pupil.client.gl.shader.GlProgram;
import dev.cornea.pupil.client.gl.shader.GlShader;
import dev.cornea.pupil.client.gl.shader.ShaderConstants;
import dev.cornea.pupil.client.gl.shader.ShaderType;
import dev.cornea.pupil.client.render.chunk.passes.BlockRenderPass;
import dev.cornea.pupil.client.render.chunk.shader.ChunkProgram;
import dev.cornea.pupil.client.render.chunk.shader.ChunkShaderBindingPoints;
import dev.cornea.glcore.gl.GlCoreContext;
import net.coderbot.iris.Iris;
import net.coderbot.iris.compat.sodium.impl.IrisChunkShaderBindingPoints;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.pipeline.SodiumTerrainPipeline;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.shadows.ShadowRenderingState;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Optional;

public class IrisChunkProgramOverrides {
	private static final ShaderConstants EMPTY_CONSTANTS = ShaderConstants.builder().build();

	private final EnumMap<IrisTerrainPass, ChunkProgram> programs = new EnumMap<>(IrisTerrainPass.class);

	private int versionCounterForSodiumShaderReload = -1;
	private SodiumTerrainPipeline compiledPipeline;

	private GlShader createVertexShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
		Optional<String> irisVertexShader;

		if (pass == IrisTerrainPass.SHADOW_SOLID) {
			irisVertexShader = pipeline.getShadowSolidVertexShaderSource();
		} else if (pass == IrisTerrainPass.SHADOW_CUTOUT) {
			irisVertexShader = pipeline.getShadowVertexShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_SOLID) {
			irisVertexShader = pipeline.getTerrainSolidVertexShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_CUTOUT) {
			irisVertexShader = pipeline.getTerrainCutoutVertexShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_TRANSLUCENT) {
			irisVertexShader = pipeline.getTranslucentVertexShaderSource();
		} else {
			throw new IllegalArgumentException("Unknown pass type " + pass);
		}

		String source = irisVertexShader.orElse(null);

		if (source == null) {
			return null;
		}

		return new GlShader(device, ShaderType.VERTEX, new ResourceLocation("cornea",
			"sodium-terrain-" + pass.toString().toLowerCase(Locale.ROOT) + ".vsh"), source, EMPTY_CONSTANTS);
	}

	private GlShader createGeometryShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
		Optional<String> irisGeometryShader;

		if (pass == IrisTerrainPass.SHADOW_SOLID) {
			irisGeometryShader = pipeline.getShadowSolidGeometryShaderSource();
		} else if (pass == IrisTerrainPass.SHADOW_CUTOUT) {
			irisGeometryShader = pipeline.getShadowGeometryShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_SOLID) {
			irisGeometryShader = pipeline.getTerrainSolidGeometryShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_CUTOUT) {
			irisGeometryShader = pipeline.getTerrainCutoutGeometryShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_TRANSLUCENT) {
			irisGeometryShader = pipeline.getTranslucentGeometryShaderSource();
		} else {
			throw new IllegalArgumentException("Unknown pass type " + pass);
		}

		String source = irisGeometryShader.orElse(null);

		if (source == null) {
			return null;
		}

		return new GlShader(device, IrisShaderTypes.GEOMETRY, new ResourceLocation("cornea",
			"sodium-terrain-" + pass.toString().toLowerCase(Locale.ROOT) + ".gsh"), source, EMPTY_CONSTANTS);
	}

	private GlShader createTessControlShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
		Optional<String> irisTessControlShader;

		if (pass == IrisTerrainPass.SHADOW_SOLID) {
			irisTessControlShader = pipeline.getShadowSolidTessControlShaderSource();
		} else if (pass == IrisTerrainPass.SHADOW_CUTOUT) {
			irisTessControlShader = pipeline.getShadowTessControlShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_SOLID) {
			irisTessControlShader = pipeline.getTerrainSolidTessControlShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_CUTOUT) {
			irisTessControlShader = pipeline.getTerrainCutoutTessControlShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_TRANSLUCENT) {
			irisTessControlShader = pipeline.getTranslucentTessControlShaderSource();
		} else {
			throw new IllegalArgumentException("Unknown pass type " + pass);
		}

		String source = irisTessControlShader.orElse(null);

		if (source == null) {
			return null;
		}

		return new GlShader(device, IrisShaderTypes.TESS_CONTROL, new ResourceLocation("cornea",
			"sodium-terrain-" + pass.toString().toLowerCase(Locale.ROOT) + ".tcs"), source, EMPTY_CONSTANTS);
	}

	private GlShader createTessEvalShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
		Optional<String> irisTessEvalShader;

		if (pass == IrisTerrainPass.SHADOW_SOLID) {
			irisTessEvalShader = pipeline.getShadowSolidTessEvalShaderSource();
		} else if (pass == IrisTerrainPass.SHADOW_CUTOUT) {
			irisTessEvalShader = pipeline.getShadowTessEvalShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_SOLID) {
			irisTessEvalShader = pipeline.getTerrainSolidTessEvalShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_CUTOUT) {
			irisTessEvalShader = pipeline.getTerrainCutoutTessEvalShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_TRANSLUCENT) {
			irisTessEvalShader = pipeline.getTranslucentTessEvalShaderSource();
		} else {
			throw new IllegalArgumentException("Unknown pass type " + pass);
		}

		String source = irisTessEvalShader.orElse(null);

		if (source == null) {
			return null;
		}

		return new GlShader(device, IrisShaderTypes.TESS_EVAL, new ResourceLocation("cornea",
			"sodium-terrain-" + pass.toString().toLowerCase(Locale.ROOT) + ".tes"), source, EMPTY_CONSTANTS);
	}

	private GlShader createFragmentShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
		Optional<String> irisFragmentShader;

		if (pass == IrisTerrainPass.SHADOW_SOLID) {
			irisFragmentShader = pipeline.getShadowSolidFragmentShaderSource();
		} else if (pass == IrisTerrainPass.SHADOW_CUTOUT) {
			irisFragmentShader = pipeline.getShadowFragmentShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_SOLID) {
			irisFragmentShader = pipeline.getTerrainSolidFragmentShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_CUTOUT) {
			irisFragmentShader = pipeline.getTerrainCutoutFragmentShaderSource();
		} else if (pass == IrisTerrainPass.GBUFFER_TRANSLUCENT) {
			irisFragmentShader = pipeline.getTranslucentFragmentShaderSource();
		} else {
			throw new IllegalArgumentException("Unknown pass type " + pass);
		}

		String source = irisFragmentShader.orElse(null);

		if (source == null) {
			return null;
		}

		return new GlShader(device, ShaderType.FRAGMENT, new ResourceLocation("cornea",
			"sodium-terrain-" + pass.toString().toLowerCase(Locale.ROOT) + ".fsh"), source, EMPTY_CONSTANTS);
	}

	@Nullable
	private ChunkProgram createShader(RenderDevice device, IrisTerrainPass pass, SodiumTerrainPipeline pipeline) {
		GlShader vertShader = null;
		GlShader geomShader = null;
		GlShader tessControlShader = null;
		GlShader tessEvalShader = null;
		GlShader fragShader = null;
		try {
			vertShader = createVertexShader(device, pass, pipeline);
			geomShader = createGeometryShader(device, pass, pipeline);
			tessControlShader = createTessControlShader(device, pass, pipeline);
			tessEvalShader = createTessEvalShader(device, pass, pipeline);
			fragShader = createFragmentShader(device, pass, pipeline);

			if (vertShader == null || fragShader == null) {
				return null;
			}

			boolean usesTessellation = tessEvalShader != null;
			GlProgram.Builder builder = GlProgram.builder(new ResourceLocation("pupil", "chunk_shader_for_"
					+ pass.getName()));

			if (geomShader != null) {
				builder.attachShader(geomShader);
			}

			if (tessControlShader != null) {
				builder.attachShader(tessControlShader);
			}

			if (tessEvalShader != null) {
				builder.attachShader(tessEvalShader);
			}

			return builder.attachShader(vertShader)
					.attachShader(fragShader)
					.bindAttribute("iris_Pos", ChunkShaderBindingPoints.POSITION)
					.bindAttribute("iris_Color", ChunkShaderBindingPoints.COLOR)
					.bindAttribute("iris_TexCoord", ChunkShaderBindingPoints.TEX_COORD)
					.bindAttribute("iris_LightCoord", ChunkShaderBindingPoints.LIGHT_COORD)
					.bindAttribute("iris_Normal", IrisChunkShaderBindingPoints.NORMAL)
					.bindAttribute("at_tangent", IrisChunkShaderBindingPoints.TANGENT)
					.bindAttribute("mc_midTexCoord", IrisChunkShaderBindingPoints.MID_TEX_COORD)
					.bindAttribute("mc_Entity", IrisChunkShaderBindingPoints.BLOCK_ID)
					.bindAttribute("at_midBlock", IrisChunkShaderBindingPoints.MID_BLOCK)
					.build((program, name) -> {
						ProgramUniforms uniforms = pipeline.initUniforms(name);
						ProgramSamplers samplers;
						ProgramImages images;

						if (pass == IrisTerrainPass.SHADOW_SOLID || pass == IrisTerrainPass.SHADOW_CUTOUT) {
							samplers = pipeline.initShadowSamplers(name);
							images = pipeline.initShadowImages(name);
						} else {
							samplers = pipeline.initTerrainSamplers(name);
							images = pipeline.initTerrainImages(name);
						}

						ChunkProgram chunkProgram = new IrisChunkProgram(device, program, name, uniforms, pipeline.getCustomUniforms(), samplers, images);
						// After the constructor, which forgets everything that was known about this OpenGL name.
						GlCoreContext.get().setUsesTessellation(name, usesTessellation);

						return chunkProgram;
					});
		} finally {
			if (vertShader != null) {
				vertShader.delete();
			}
			if (geomShader != null) {
				geomShader.delete();
			}
			if (tessControlShader != null) {
				tessControlShader.delete();
			}
			if (tessEvalShader != null) {
				tessEvalShader.delete();
			}
			if (fragShader != null) {
				fragShader.delete();
			}
		}
	}

	public void createShaders(SodiumTerrainPipeline sodiumTerrainPipeline, RenderDevice device) {
		deleteShaders();
		if (sodiumTerrainPipeline != null) {
			try {
				for (IrisTerrainPass pass : IrisTerrainPass.values()) {
					boolean isShadow = pass == IrisTerrainPass.SHADOW_SOLID || pass == IrisTerrainPass.SHADOW_CUTOUT;
					if (!isShadow || sodiumTerrainPipeline.hasShadowPass()) {
						this.programs.put(pass, createShader(device, pass, sodiumTerrainPipeline));
					}
				}
			} catch (RuntimeException | Error failure) {
				deleteShaders();
				throw failure;
			}
		}
		compiledPipeline = sodiumTerrainPipeline;
		versionCounterForSodiumShaderReload = Iris.getPipelineManager().getVersionCounterForSodiumShaderReload();
	}

	@Nullable
	public ChunkProgram getProgramOverride(RenderDevice device, BlockRenderPass pass) {
		WorldRenderingPipeline worldRenderingPipeline = Iris.getPipelineManager().getPipelineNullable();
		SodiumTerrainPipeline sodiumTerrainPipeline = null;

		if (worldRenderingPipeline != null) {
			sodiumTerrainPipeline = worldRenderingPipeline.getSodiumTerrainPipeline();
		}

		// A cached dimension can become active without a global shader reload.
		if (compiledPipeline != sodiumTerrainPipeline ||
				versionCounterForSodiumShaderReload != Iris.getPipelineManager().getVersionCounterForSodiumShaderReload()) {
			createShaders(sodiumTerrainPipeline, device);
		}

		if (ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
			if (sodiumTerrainPipeline != null && !sodiumTerrainPipeline.hasShadowPass()) {
				throw new IllegalStateException("Shadow program requested, but the pack does not have a shadow pass?");
			}

			return this.programs.get(pass == BlockRenderPass.SOLID || pass.isTranslucent()
					? IrisTerrainPass.SHADOW_SOLID : IrisTerrainPass.SHADOW_CUTOUT);
		} else {
			if (pass.isTranslucent()) {
				return this.programs.get(IrisTerrainPass.GBUFFER_TRANSLUCENT);
			}

			return this.programs.get(pass == BlockRenderPass.SOLID ? IrisTerrainPass.GBUFFER_SOLID : IrisTerrainPass.GBUFFER_CUTOUT);
		}
	}

	public void deleteShaders() {
		for (ChunkProgram program : this.programs.values()) {
			if (program != null) {
				program.delete();
			}
		}

		this.programs.clear();
		compiledPipeline = null;
		versionCounterForSodiumShaderReload = -1;
	}
}
