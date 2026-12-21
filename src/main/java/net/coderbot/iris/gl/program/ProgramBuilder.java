package net.coderbot.iris.gl.program;

import com.google.common.collect.ImmutableSet;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.cornea.glcore.gl.GlCoreContext;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.ResourceTracker;
import net.coderbot.iris.gl.image.ImageHolder;
import net.coderbot.iris.gl.sampler.GlSampler;
import net.coderbot.iris.gl.sampler.SamplerHolder;
import net.coderbot.iris.gl.shader.GlShader;
import net.coderbot.iris.gl.shader.ProgramCreator;
import net.coderbot.iris.gl.shader.ShaderType;
import net.coderbot.iris.gl.texture.InternalTextureFormat;
import net.coderbot.iris.gl.state.ValueUpdateNotifier;
import net.coderbot.iris.gl.texture.TextureType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

public class ProgramBuilder extends ProgramUniforms.Builder implements SamplerHolder, ImageHolder {
	private final int program;
	private boolean transferred;
	private final ProgramSamplers.Builder samplers;
	private final ProgramImages.Builder images;

	private ProgramBuilder(String name, int program, ImmutableSet<Integer> reservedTextureUnits) {
		super(name, program);

		this.program = program;
		// Sampler or image validation can fail after linking, before a GlResource owns the ID.
		ResourceTracker.onCreated(() -> {
			if (!transferred) {
				GlStateManager.glDeleteProgram(program);
			}
		});
		this.samplers = ProgramSamplers.builder(program, reservedTextureUnits);
		this.images = ProgramImages.builder(program);
	}

	public void bindAttributeLocation(int index, String name) {
		IrisRenderSystem.bindAttributeLocation(program, index, name);
	}

	public static ProgramBuilder begin(String name, @Nullable String vertexSource, @Nullable String geometrySource,
									   @Nullable String fragmentSource, ImmutableSet<Integer> reservedTextureUnits) {
		return begin(name, vertexSource, geometrySource, null, null, fragmentSource, reservedTextureUnits);
	}

	public static ProgramBuilder begin(String name, @Nullable String vertexSource, @Nullable String geometrySource,
									   @Nullable String tessControlSource, @Nullable String tessEvalSource,
									   @Nullable String fragmentSource, ImmutableSet<Integer> reservedTextureUnits) {
		RenderSystem.assertThread(RenderSystem::isOnRenderThread);

		List<GlShader> shaders = new ArrayList<>();

		shaders.add(buildShader(ShaderType.VERTEX, name + ".vsh", vertexSource));

		if (tessControlSource != null) {
			shaders.add(buildShader(ShaderType.TESSELATION_CONTROL, name + ".tcs", tessControlSource));
		}

		if (tessEvalSource != null) {
			shaders.add(buildShader(ShaderType.TESSELATION_EVAL, name + ".tes", tessEvalSource));
		}

		if (geometrySource != null) {
			shaders.add(buildShader(ShaderType.GEOMETRY, name + ".gsh", geometrySource));
		}

		shaders.add(buildShader(ShaderType.FRAGMENT, name + ".fsh", fragmentSource));

		int programId = ProgramCreator.create(name, shaders.toArray(new GlShader[0]));
		GlCoreContext.get().setUsesTessellation(programId, tessEvalSource != null);

		for (GlShader shader : shaders) {
			shader.destroy();
		}

		return new ProgramBuilder(name, programId, reservedTextureUnits);
	}

	public static ProgramBuilder beginCompute(String name, @Nullable String source, ImmutableSet<Integer> reservedTextureUnits) {
		RenderSystem.assertThread(RenderSystem::isOnRenderThread);

		if (!IrisRenderSystem.supportsCompute()) {
			throw new IllegalStateException("This PC does not support compute shaders, but it's attempting to be used???");
		}

		GlShader compute = buildShader(ShaderType.COMPUTE, name + ".csh", source);

		int programId = ProgramCreator.create(name, compute);

		compute.destroy();

		return new ProgramBuilder(name, programId, reservedTextureUnits);
	}

	public Program build() {
		ProgramUniforms uniforms = super.buildUniforms();
		ProgramSamplers samplerBindings = this.samplers.build();
		ProgramImages imageBindings = this.images.build();
		transferred = true;
		return new Program(program, uniforms, samplerBindings, imageBindings);
	}

	public ComputeProgram buildCompute() {
		ProgramUniforms uniforms = super.buildUniforms();
		ProgramSamplers samplerBindings = this.samplers.build();
		ProgramImages imageBindings = this.images.build();
		transferred = true;
		return new ComputeProgram(program, uniforms, samplerBindings, imageBindings);
	}

	private static GlShader buildShader(ShaderType shaderType, String name, @Nullable String source) {
		try {
			return new GlShader(shaderType, name, source);
		} catch (RuntimeException e) {
			throw new RuntimeException("Failed to compile " + shaderType + " shader for program " + name, e);
		}
	}

	@Override
	public void addExternalSampler(int textureUnit, String... names) {
		samplers.addExternalSampler(textureUnit, names);
	}

	@Override
	public boolean hasSampler(String name) {
		return samplers.hasSampler(name);
	}

	@Override
	public boolean addDefaultSampler(IntSupplier sampler, String... names) {
		return samplers.addDefaultSampler(sampler, names);
	}

	@Override
	public boolean addDefaultSampler(TextureType type, IntSupplier texture, ValueUpdateNotifier notifier, GlSampler sampler, String... names) {
		return samplers.addDefaultSampler(type, texture, notifier, sampler, names);
	}

	@Override
	public boolean addDynamicSampler(IntSupplier sampler, String... names) {
		return samplers.addDynamicSampler(sampler, names);
	}

	@Override
	public boolean addDynamicSampler(TextureType type, IntSupplier texture, GlSampler sampler, String... names) {
		return samplers.addDynamicSampler(type, texture, sampler, names);
	}

	public boolean addDynamicSampler(IntSupplier sampler, ValueUpdateNotifier notifier, String... names) {
		return samplers.addDynamicSampler(sampler, notifier, names);
	}

	@Override
	public boolean addDynamicSampler(TextureType type, IntSupplier texture, ValueUpdateNotifier notifier, GlSampler sampler, String... names) {
		return samplers.addDynamicSampler(type, texture, notifier, sampler, names);
	}

	@Override
	public boolean hasImage(String name) {
		return images.hasImage(name);
	}

	@Override
	public void addTextureImage(IntSupplier textureID, InternalTextureFormat internalFormat, String name) {
		images.addTextureImage(textureID, internalFormat, name);
	}
}
