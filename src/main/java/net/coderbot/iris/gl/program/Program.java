package net.coderbot.iris.gl.program;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.ProgramManager;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.GlResource;
import net.coderbot.iris.gl.IrisRenderSystem;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL43C;

public final class Program extends GlResource {
	private final ProgramUniforms uniforms;
	private final ProgramSamplers samplers;
	private final ProgramImages images;
	private final boolean usesTangent;

	Program(int program, ProgramUniforms uniforms, ProgramSamplers samplers, ProgramImages images) {
		super(program);

		this.uniforms = uniforms;
		this.samplers = samplers;
		this.images = images;
		this.usesTangent = GL20C.glGetAttribLocation(program, "at_tangent") != -1;
	}

	public void use() {
		IrisRenderSystem.flushPendingBarrier();
		ProgramManager.glUseProgram(getGlId());

		uniforms.update();
		samplers.update();
		images.update();
		if (images.getActiveImages() > 0) {
			IrisRenderSystem.markBarrierNeeded(
					GL43C.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT
					| GL43C.GL_TEXTURE_FETCH_BARRIER_BIT
					| GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
		}
	}

	public static void unbind() {
		ProgramUniforms.clearActiveUniforms();
		ProgramSamplers.clearActiveSamplers();
		ProgramManager.glUseProgram(0);
	}

	public void destroyInternal() {
		FixedFunctionUniforms.invalidate(getGlId());
		GlStateManager.glDeleteProgram(getGlId());
	}

	/**
	 * @return the OpenGL ID of this program.
	 * @deprecated this should be encapsulated eventually
	 */
	@Deprecated
	public int getProgramId() {
		return getGlId();
	}

	public int getActiveImages() {
		return images.getActiveImages();
	}

	public boolean usesTangent() {
		return usesTangent;
	}
}
