package net.coderbot.iris.postprocess;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.cornea.pupil.client.render.FramePresentation;
import dev.cornea.pupil.client.util.RenderTargetDirectExt;
import dev.cornea.pupil.client.util.WindowResolutionExt;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.coderbot.iris.mixin.GlStateManagerAccessor;
import net.coderbot.iris.colorspace.ColorSpace;
import net.coderbot.iris.features.FeatureFlags;
import net.coderbot.iris.gui.option.IrisVideoSettings;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.buffer.FilledIndirectPointer;
import net.coderbot.iris.gl.buffer.ShaderStorageBufferHolder;
import net.coderbot.iris.gl.framebuffer.GlFramebuffer;
import net.coderbot.iris.gl.image.GlImage;
import net.coderbot.iris.gl.program.ComputeProgram;
import net.coderbot.iris.gl.program.Program;
import net.coderbot.iris.gl.program.ProgramBuilder;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.gl.sampler.SamplerLimits;
import net.coderbot.iris.gl.texture.TextureAccess;
import net.coderbot.iris.pipeline.DeferredWorldRenderingPipeline;
import net.coderbot.iris.pipeline.ShaderPrinter;
import net.coderbot.iris.pipeline.WorldRenderingPipeline;
import net.coderbot.iris.pipeline.transform.PatchShaderType;
import net.coderbot.iris.pipeline.transform.TransformPatcher;
import net.coderbot.iris.rendertarget.Blaze3dRenderTargetExt;
import net.coderbot.iris.rendertarget.RenderTarget;
import net.coderbot.iris.rendertarget.RenderTargets;
import net.coderbot.iris.samplers.IrisImages;
import net.coderbot.iris.samplers.IrisSamplers;
import net.coderbot.iris.shaderpack.ComputeSource;
import net.coderbot.iris.shaderpack.PackRenderTargetDirectives;
import net.coderbot.iris.shaderpack.ProgramDirectives;
import net.coderbot.iris.shaderpack.ProgramSet;
import net.coderbot.iris.shaderpack.ProgramSource;
import net.coderbot.iris.shaderpack.texture.TextureStage;
import net.coderbot.iris.shadows.ShadowRenderTargets;
import net.coderbot.iris.uniforms.CommonUniforms;
import net.coderbot.iris.uniforms.custom.CustomUniforms;
import net.coderbot.iris.uniforms.FrameUpdateNotifier;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryUtil;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

public class FinalPassRenderer {
	private static final boolean USE_COPY_IMAGE = GL.getCapabilities().glCopyImageSubData != MemoryUtil.NULL;

	private final RenderTargets renderTargets;

	@Nullable
	private final Pass finalPass;
	private final ImmutableList<SwapPass> swapPasses;
	private final GlFramebuffer baseline;
	private final GlFramebuffer colorHolder;
	private final Object2ObjectMap<String, TextureAccess> irisCustomTextures;
	private final Set<GlImage> customImages;
	private int lastColorTextureId;
	private int lastColorTextureVersion;
	private final TextureAccess noiseTexture;
	private final FrameUpdateNotifier updateNotifier;
	private final CenterDepthSampler centerDepthSampler;
	private final Object2ObjectMap<String, TextureAccess> customTextureIds;
	private WorldRenderingPipeline pipeline;
	private final CustomUniforms customUniforms;

	// TODO: The length of this argument list is getting a bit ridiculous

	public FinalPassRenderer(WorldRenderingPipeline pipeline, ProgramSet pack, RenderTargets renderTargets, TextureAccess noiseTexture, ShaderStorageBufferHolder holder,
							 FrameUpdateNotifier updateNotifier, ImmutableSet<Integer> flippedBuffers,
							 CenterDepthSampler centerDepthSampler,
							 Supplier<ShadowRenderTargets> shadowTargetsSupplier,
							 Object2ObjectMap<String, TextureAccess> customTextureIds,
							 Object2ObjectMap<String, TextureAccess> irisCustomTextures, Set<GlImage> customImages, ImmutableSet<Integer> flippedAtLeastOnce,
							 CustomUniforms customUniforms) {
		this.pipeline = pipeline;
		this.customUniforms = customUniforms;
		this.updateNotifier = updateNotifier;
		this.centerDepthSampler = centerDepthSampler;
		this.customTextureIds = customTextureIds;
		this.irisCustomTextures = irisCustomTextures;
		this.customImages = customImages;

		final PackRenderTargetDirectives renderTargetDirectives = pack.getPackDirectives().getRenderTargetDirectives();
		final Map<Integer, PackRenderTargetDirectives.RenderTargetSettings> renderTargetSettings =
				renderTargetDirectives.getRenderTargetSettings();

		this.noiseTexture = noiseTexture;
		this.renderTargets = renderTargets;
		this.finalPass = pack.getCompositeFinal().map(source -> {
			Pass pass = new Pass();
			ProgramDirectives directives = source.getDirectives();

			pass.program = createProgram(source, flippedBuffers, flippedAtLeastOnce, shadowTargetsSupplier);
			pass.computes = createComputes(pack.getFinalCompute(), flippedBuffers, flippedAtLeastOnce, shadowTargetsSupplier, holder);
			pass.stageReadsFromAlt = flippedBuffers;
			pass.mipmappedBuffers = directives.getMipmappedBuffers();

			return pass;
		}).orElse(null);

		IntList buffersToBeCleared = pack.getPackDirectives().getRenderTargetDirectives().getBuffersToBeCleared();

		// The name of this method might seem a bit odd here, but we want a framebuffer with color attachments that line
		// up with whatever was written last (since we're reading from these framebuffers) instead of trying to create
		// a framebuffer with color attachments different from what was written last (as we do with normal composite
		// passes that write to framebuffers).
		this.baseline = renderTargets.createGbufferFramebuffer(flippedBuffers, new int[] {0});
		this.colorHolder = new GlFramebuffer();
		this.lastColorTextureId = Minecraft.getInstance().getMainRenderTarget().colorTextureId;
		this.lastColorTextureVersion = ((Blaze3dRenderTargetExt) Minecraft.getInstance().getMainRenderTarget()).iris$getColorBufferVersion();
		this.colorHolder.addColorAttachment(0, lastColorTextureId);

		// TODO: We don't actually fully swap the content, we merely copy it from alt to main
		// This works for the most part, but it's not perfect. A better approach would be creating secondary
		// framebuffers for every other frame, but that would be a lot more complex...
		ImmutableList.Builder<SwapPass> swapPasses = ImmutableList.builder();

		flippedBuffers.forEach((i) -> {
			int target = i;

			if (buffersToBeCleared.contains(target)) {
				return;
			}

			SwapPass swap = new SwapPass();
			RenderTarget target1 = renderTargets.getOrCreate(target);
			swap.target = target;
			swap.width = target1.getWidth();
			swap.height = target1.getHeight();
			swap.from = renderTargets.createColorFramebuffer(ImmutableSet.of(), new int[] {target});
			// NB: This is handled in RenderTargets now.
			//swap.from.readBuffer(target);
			swap.sourceTexture = target1.getAltTexture();
			swap.targetTexture = target1.getMainTexture();

			swapPasses.add(swap);
		});

		this.swapPasses = swapPasses.build();

		GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, 0);
	}

	private static final class Pass {
		Program program;
		ComputeProgram[] computes;
		ImmutableSet<Integer> stageReadsFromAlt;
		ImmutableSet<Integer> mipmappedBuffers;

		private void destroy() {
			this.program.destroy();
			for (ComputeProgram compute : computes) {
				if (compute != null) {
					compute.destroy();
				}
			}
		}
	}

	private static final class SwapPass {
		public int target;
		public int width;
		public int height;
		GlFramebuffer from;
		int sourceTexture;
		int targetTexture;
	}

	public void renderFinalPass() {
		// The GUI is drawn next. Without depth writes, its depth clear does nothing and block items and text shadows
		// are drawn in the wrong order (a chest showed its inside, text its shadow), so the mask is restored at the end.
		final boolean depthMaskBefore = GlStateManagerAccessor.getDEPTH().mask;

		RenderSystem.disableBlend();
		RenderSystem.disableAlphaTest();
		RenderSystem.depthMask(false);

		final Minecraft mc = Minecraft.getInstance();
		final com.mojang.blaze3d.pipeline.RenderTarget main = mc.getMainRenderTarget();
		final int baseWidth = main.width;
		final int baseHeight = main.height;

		boolean renderDirectToWindow = false;
		// Metal's mid-frame CAMetalDrawable acquisition stalls shader fly frames; keep direct-to-FBO-0 for Windows/Linux.
		if (this.finalPass != null
				&& !Minecraft.ON_OSX
				&& main instanceof RenderTargetDirectExt
				&& (Object) mc.getWindow() instanceof WindowResolutionExt
				&& FramePresentation.isDirectAllowed()
				&& IrisVideoSettings.colorSpace == ColorSpace.SRGB
				&& !Minecraft.useShaderTransparency()
				&& mc.gameRenderer.currentEffect() == null) {
			WindowResolutionExt winExt = (WindowResolutionExt) (Object) mc.getWindow();
			renderDirectToWindow = main.viewWidth == winExt.pupil$getActualFramebufferWidth()
					&& main.viewHeight == winExt.pupil$getActualFramebufferHeight();
		}

		if (!renderDirectToWindow && (((Blaze3dRenderTargetExt) main).iris$getColorBufferVersion() != lastColorTextureVersion || main.colorTextureId != lastColorTextureId)) {
			lastColorTextureVersion = ((Blaze3dRenderTargetExt) main).iris$getColorBufferVersion();
			this.lastColorTextureId = main.colorTextureId;
			colorHolder.addColorAttachment(0, lastColorTextureId);
		}

		boolean runSwapBeforeFinal = renderDirectToWindow
				&& this.finalPass != null
				&& this.finalPass.program.getActiveImages() == 0;

		if (this.finalPass != null) {
			boolean ranCompute = false;
			for (ComputeProgram computeProgram : finalPass.computes) {
				if (computeProgram != null) {
					ranCompute = true;
					computeProgram.use();
					this.customUniforms.push(computeProgram);
					computeProgram.dispatch(baseWidth, baseHeight);
				}
			}

			if (ranCompute) {
				renderTargets.invalidateAllMipmaps();
			}

			if (runSwapBeforeFinal) {
				// Avoid switching off FBO 0 between the final pass and swap copies on tile-based GPUs.
				RenderSystem.activeTexture(GL15C.GL_TEXTURE0);
				runSwapPasses();
			}

			if (!finalPass.mipmappedBuffers.isEmpty()) {
				RenderSystem.activeTexture(GL15C.GL_TEXTURE0);

				for (int index : finalPass.mipmappedBuffers) {
					setupMipmapping(renderTargets, index, finalPass.stageReadsFromAlt.contains(index));
				}
			}

			FullScreenQuadRenderer.INSTANCE.begin();

			if (renderDirectToWindow) {
				GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, 0);
				RenderSystem.viewport(0, 0, baseWidth, baseHeight);
			} else {
				colorHolder.bind();
			}

			finalPass.program.use();

			// program is the identifier for final :shrug:
			this.customUniforms.push(finalPass.program);

			FullScreenQuadRenderer.INSTANCE.renderQuad();

			FullScreenQuadRenderer.end();
		} else {
			this.baseline.bindAsReadBuffer();

			IrisRenderSystem.copyTexSubImage2D(main.colorTextureId, GL11C.GL_TEXTURE_2D, 0, 0, 0, 0, 0, baseWidth, baseHeight);
		}

		RenderSystem.activeTexture(GL15C.GL_TEXTURE0);

		long dirtyMain = renderTargets.getDirtyMipmapFilterMainMask();
		long dirtyAlt = renderTargets.getDirtyMipmapFilterAltMask();
		long dirtyAny = renderTargets.consumeDirtyMipmapFilterMask();
		if (dirtyAny != 0L) {
			int count = renderTargets.getRenderTargetCount();
			for (int i = 0; i < count && i < 64; i++) {
				long bit = 1L << i;
				if ((dirtyAny & bit) != 0L) {
					resetRenderTarget(renderTargets.get(i), (dirtyMain & bit) != 0L, (dirtyAlt & bit) != 0L);
				}
			}
			RenderSystem.bindTexture(0);
		}

		if (!runSwapBeforeFinal) {
			runSwapPasses();
		}

		if (renderDirectToWindow) {
			((RenderTargetDirectExt) main).pupil$setDirectToScreen(true);
		}

		// Make sure to reset the viewport to how it was before... Otherwise weird issues could occur.
		// Also bind the "main" framebuffer if it isn't already bound.
		main.bindWrite(true);
		ProgramUniforms.clearActiveUniforms();
		ProgramSamplers.clearActiveSamplers();
		GlStateManager._glUseProgram(0);

		RenderSystem.activeTexture(GL15C.GL_TEXTURE0);
		RenderSystem.depthMask(depthMaskBefore);
	}

	private void runSwapPasses() {
		for (SwapPass swapPass : swapPasses) {
			if (USE_COPY_IMAGE) {
				GL43C.glCopyImageSubData(swapPass.sourceTexture, GL11C.GL_TEXTURE_2D, 0, 0, 0, 0,
						swapPass.targetTexture, GL11C.GL_TEXTURE_2D, 0, 0, 0, 0, swapPass.width, swapPass.height, 1);
			} else {
				// NB: We need to use bind(), not bindAsReadBuffer()... Previously we used bindAsReadBuffer() here which
				//     broke TAA on many packs and on many drivers.
				swapPass.from.bind();

				RenderSystem.bindTexture(swapPass.targetTexture);
				GlStateManager._glCopyTexSubImage2D(GL20C.GL_TEXTURE_2D, 0, 0, 0, 0, 0, swapPass.width, swapPass.height);
			}
		}
	}

	public void recalculateSwapPassSize() {
		for (SwapPass swapPass : swapPasses) {
			RenderTarget target = renderTargets.get(swapPass.target);
			renderTargets.destroyFramebuffer(swapPass.from);
			swapPass.from = renderTargets.createColorFramebuffer(ImmutableSet.of(), new int[] {swapPass.target});
			swapPass.width = target.getWidth();
			swapPass.height = target.getHeight();
			swapPass.sourceTexture = target.getAltTexture();
			swapPass.targetTexture = target.getMainTexture();
		}
	}

	private static void setupMipmapping(RenderTargets renderTargets, int index, boolean readFromAlt) {
		RenderTarget target = renderTargets.get(index);
		if (target == null) return;

		int texture = readFromAlt ? target.getAltTexture() : target.getMainTexture();

		if (renderTargets.needsMipmap(index, readFromAlt)) {
			IrisRenderSystem.generateMipmaps(texture, GL20C.GL_TEXTURE_2D);
			renderTargets.markMipmapValid(index, readFromAlt);
		}

		if (!renderTargets.isMipmapFilterActive(index, readFromAlt)) {
			int filter = GL20C.GL_LINEAR_MIPMAP_LINEAR;
			if (target.getInternalFormat().getPixelFormat().isInteger()) {
				filter = GL20C.GL_NEAREST_MIPMAP_NEAREST;
			}

			IrisRenderSystem.texParameteri(texture, GL20C.GL_TEXTURE_2D, GL20C.GL_TEXTURE_MIN_FILTER, filter);
			renderTargets.markMipmapFilterActive(index, readFromAlt);
		}
	}

	private static void resetRenderTarget(RenderTarget target, boolean resetMain, boolean resetAlt) {
		if (target == null) return;
		int filter = GL20C.GL_LINEAR;
		if (target.getInternalFormat().getPixelFormat().isInteger()) {
			filter = GL20C.GL_NEAREST;
		}

		if (resetMain) {
			IrisRenderSystem.texParameteri(target.getMainTexture(), GL20C.GL_TEXTURE_2D, GL20C.GL_TEXTURE_MIN_FILTER, filter);
		}
		if (resetAlt) {
			IrisRenderSystem.texParameteri(target.getAltTexture(), GL20C.GL_TEXTURE_2D, GL20C.GL_TEXTURE_MIN_FILTER, filter);
		}
	}

	// TODO: Don't just copy this from DeferredWorldRenderingPipeline
	private Program createProgram(ProgramSource source, ImmutableSet<Integer> flipped, ImmutableSet<Integer> flippedAtLeastOnceSnapshot,
								  Supplier<ShadowRenderTargets> shadowTargetsSupplier) {
		// TODO: Properly handle empty shaders
		Map<PatchShaderType, String> transformed = TransformPatcher.patchComposite(
			source.getVertexSource().orElseThrow(NullPointerException::new),
			source.getGeometrySource().orElse(null),
			source.getFragmentSource().orElseThrow(NullPointerException::new), TextureStage.COMPOSITE_AND_FINAL, pipeline.getTextureMap());
		String vertex = transformed.get(PatchShaderType.VERTEX);
		String geometry = transformed.get(PatchShaderType.GEOMETRY);
		String fragment = transformed.get(PatchShaderType.FRAGMENT);

		ShaderPrinter.printProgram(source.getName()).addSources(transformed).print();

		Objects.requireNonNull(flipped);
		ProgramBuilder builder;

		try {
			builder = ProgramBuilder.begin(source.getName(), vertex, geometry, fragment,
				IrisSamplers.COMPOSITE_RESERVED_TEXTURE_UNITS);
		} catch (RuntimeException e) {
			// TODO: Better error handling
			throw new RuntimeException("Shader compilation failed for final!", e);
		}

		CommonUniforms.addCommonUniforms(builder, source.getParent().getPack().getIdMap(), source.getParent().getPackDirectives(), updateNotifier);
		this.customUniforms.assignTo(builder);

		ProgramSamplers.CustomTextureSamplerInterceptor customTextureSamplerInterceptor = ProgramSamplers.customTextureSamplerInterceptor(builder, customTextureIds, flippedAtLeastOnceSnapshot);

		IrisSamplers.addRenderTargetSamplers(customTextureSamplerInterceptor, () -> flipped, renderTargets, true);
		IrisSamplers.addCustomImages(customTextureSamplerInterceptor, customImages);
		IrisImages.addRenderTargetImages(builder, () -> flipped, renderTargets);
		IrisImages.addCustomImages(builder, customImages);

		IrisSamplers.addCustomTextures(builder, irisCustomTextures);
		IrisSamplers.addNoiseSampler(customTextureSamplerInterceptor, noiseTexture);
		IrisSamplers.addCompositeSamplers(customTextureSamplerInterceptor, renderTargets);

		if (IrisSamplers.hasShadowSamplers(customTextureSamplerInterceptor)) {
			IrisSamplers.addShadowSamplers(customTextureSamplerInterceptor, shadowTargetsSupplier.get(), null, pipeline.hasFeature(FeatureFlags.SEPARATE_HARDWARE_SAMPLERS));
			IrisImages.addShadowColorImages(builder, shadowTargetsSupplier.get(), null);
		}

		// TODO: Don't duplicate this with CompositeRenderer
		centerDepthSampler.setUsage(builder.addDynamicSampler(centerDepthSampler::getCenterDepthTexture, "iris_centerDepthSmooth"));

		Program build = builder.build();

		// tell the customUniforms that those locations belong to this pass
		// this is just an object to index the internal map
		this.customUniforms.mapholderToPass(builder, build);

		return build;
	}

	private ComputeProgram[] createComputes(ComputeSource[] compute, ImmutableSet<Integer> flipped, ImmutableSet<Integer> flippedAtLeastOnceSnapshot, Supplier<ShadowRenderTargets> shadowTargetsSupplier, ShaderStorageBufferHolder holder) {
		ComputeProgram[] programs = new ComputeProgram[compute.length];
		for (int i = 0; i < programs.length; i++) {
			ComputeSource source = compute[i];
			if (source == null || !source.getSource().isPresent() || !IrisRenderSystem.supportsCompute()) {
				continue;
			} else {
				// TODO: Properly handle empty shaders
				Objects.requireNonNull(flipped);
				ProgramBuilder builder;

				try {
					String transformed =  TransformPatcher.patchCompute(source.getSource().orElse(null), TextureStage.COMPOSITE_AND_FINAL, pipeline.getTextureMap());

					ShaderPrinter.printProgram(source.getName()).addSource(PatchShaderType.COMPUTE, transformed).print();

					builder = ProgramBuilder.beginCompute(source.getName(), transformed, IrisSamplers.COMPOSITE_RESERVED_TEXTURE_UNITS);
				} catch (RuntimeException e) {
					// TODO: Better error handling
					throw new RuntimeException("Shader compilation failed for final compute " + source.getName() + "!", e);
				}

				ProgramSamplers.CustomTextureSamplerInterceptor customTextureSamplerInterceptor = ProgramSamplers.customTextureSamplerInterceptor(builder, customTextureIds, flippedAtLeastOnceSnapshot);

				CommonUniforms.addCommonUniforms(builder, source.getParent().getPack().getIdMap(), source.getParent().getPackDirectives(), updateNotifier);
				customUniforms.assignTo(builder);

				IrisSamplers.addRenderTargetSamplers(customTextureSamplerInterceptor, () -> flipped, renderTargets, true);
				IrisSamplers.addCustomTextures(builder, irisCustomTextures);
				IrisSamplers.addCustomImages(customTextureSamplerInterceptor, customImages);

				IrisImages.addRenderTargetImages(builder, () -> flipped, renderTargets);
				IrisImages.addCustomImages(builder, customImages);

				IrisSamplers.addNoiseSampler(customTextureSamplerInterceptor, noiseTexture);
				IrisSamplers.addCompositeSamplers(customTextureSamplerInterceptor, renderTargets);

				if (IrisSamplers.hasShadowSamplers(customTextureSamplerInterceptor)) {
					IrisSamplers.addShadowSamplers(customTextureSamplerInterceptor, shadowTargetsSupplier.get(), null, pipeline.hasFeature(FeatureFlags.SEPARATE_HARDWARE_SAMPLERS));
					IrisImages.addShadowColorImages(builder, shadowTargetsSupplier.get(), null);
				}

				// TODO: Don't duplicate this with FinalPassRenderer
				centerDepthSampler.setUsage(builder.addDynamicSampler(centerDepthSampler::getCenterDepthTexture, "iris_centerDepthSmooth"));

				programs[i] = builder.buildCompute();
				customUniforms.mapholderToPass(builder, programs[i]);

				programs[i].setWorkGroupInfo(source.getWorkGroupRelative(), source.getWorkGroups(), FilledIndirectPointer.basedOff(holder, source.getIndirectPointer()));
			}
		}


		return programs;
	}

	public void destroy() {
		colorHolder.destroy();
		if (finalPass != null) {
			finalPass.destroy();
		}
	}
}
