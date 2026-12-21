package net.coderbot.iris.compat.sodium.impl.shader_overrides;

import java.nio.FloatBuffer;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.system.MemoryUtil;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Matrix4f;

import dev.cornea.pupil.client.gl.device.RenderDevice;
import dev.cornea.pupil.client.render.chunk.shader.ChunkProgram;
import dev.cornea.pupil.client.render.chunk.shader.ChunkShaderFogComponent;
import net.coderbot.iris.gl.program.ProgramImages;
import net.coderbot.iris.gl.program.ProgramSamplers;
import net.coderbot.iris.gl.program.FixedFunctionUniforms;
import net.coderbot.iris.gl.program.ProgramUniforms;
import net.coderbot.iris.uniforms.custom.CustomUniforms;
import net.minecraft.resources.ResourceLocation;

public class IrisChunkProgram extends ChunkProgram {
	// Uniform variable binding indexes
	private final int uModelViewMatrix;
	private final int uNormalMatrix;

	private final float[] mvScratch = new float[16];
	private final float[] normalScratch = new float[16];
	private final FloatBuffer matrixBuffer = MemoryUtil.memAllocFloat(16);

	@Nullable
	private final ProgramUniforms irisProgramUniforms;

	private final CustomUniforms customUniforms;

	@Nullable
	private final ProgramSamplers irisProgramSamplers;

	@Nullable
	private final ProgramImages irisProgramImages;

	public IrisChunkProgram(RenderDevice owner, ResourceLocation name, int handle,
							@Nullable ProgramUniforms irisProgramUniforms, CustomUniforms customUniforms, @Nullable ProgramSamplers irisProgramSamplers,
							@Nullable ProgramImages irisProgramImages) {
		super(owner, name, handle, ChunkShaderFogComponent.None::new);
		// This program wasn't created by ProgramCreator, and its name might have belonged to another program before.
		FixedFunctionUniforms.invalidate(handle);
		this.uModelViewMatrix = this.getUniformLocation("iris_ModelViewMatrix");
		this.uNormalMatrix = this.getUniformLocation("iris_NormalMatrix");
		this.irisProgramUniforms = irisProgramUniforms;
		this.customUniforms = customUniforms;
		this.irisProgramSamplers = irisProgramSamplers;
		this.irisProgramImages = irisProgramImages;
	}

	public void setup(PoseStack poseStack, float modelScale, float textureScale) {
		super.setup(poseStack, modelScale, textureScale);

		if (irisProgramUniforms != null) {
			irisProgramUniforms.update();
			customUniforms.push(irisProgramUniforms);
		}

		if (irisProgramSamplers != null) {
			irisProgramSamplers.update();
		}

		if (irisProgramImages != null) {
			irisProgramImages.update();
		}

		if (uModelViewMatrix != -1 || uNormalMatrix != -1) {
			Matrix4f modelViewMatrix = poseStack.last().pose();
			matrixBuffer.clear();
			modelViewMatrix.store(matrixBuffer);
			matrixBuffer.position(0);
			if (uModelViewMatrix != -1) {
				GL20C.glUniformMatrix4fv(uModelViewMatrix, false, matrixBuffer);
			}
			if (uNormalMatrix != -1) {
				matrixBuffer.get(mvScratch);
				invertTranspose4(mvScratch, normalScratch);
				GL20C.glUniformMatrix4fv(uNormalMatrix, false, normalScratch);
			}
		}

		// Pupil issues its own draw calls, so the draw hook never runs for chunks.
		FixedFunctionUniforms.upload(this.handle());
	}

	@Override
	public void delete() {
		MemoryUtil.memFree(matrixBuffer);
		super.delete();
	}

	private static void invertTranspose4(float[] m, float[] out) {
		float s0 = m[0] * m[5] - m[4] * m[1];
		float s1 = m[0] * m[6] - m[4] * m[2];
		float s2 = m[0] * m[7] - m[4] * m[3];
		float s3 = m[1] * m[6] - m[5] * m[2];
		float s4 = m[1] * m[7] - m[5] * m[3];
		float s5 = m[2] * m[7] - m[6] * m[3];

		float c5 = m[10] * m[15] - m[14] * m[11];
		float c4 = m[9] * m[15] - m[13] * m[11];
		float c3 = m[9] * m[14] - m[13] * m[10];
		float c2 = m[8] * m[15] - m[12] * m[11];
		float c1 = m[8] * m[14] - m[12] * m[10];
		float c0 = m[8] * m[13] - m[12] * m[9];

		float det = s0 * c5 - s1 * c4 + s2 * c3 + s3 * c2 - s4 * c1 + s5 * c0;
		if (det == 0.0f) {
			System.arraycopy(m, 0, out, 0, 16);
			return;
		}
		float invDet = 1.0f / det;

		// Transposed cofactor/det (row/col swapped vs invert4)
		out[0] = (m[5] * c5 - m[6] * c4 + m[7] * c3) * invDet;
		out[4] = (-m[1] * c5 + m[2] * c4 - m[3] * c3) * invDet;
		out[8] = (m[13] * s5 - m[14] * s4 + m[15] * s3) * invDet;
		out[12] = (-m[9] * s5 + m[10] * s4 - m[11] * s3) * invDet;

		out[1] = (-m[4] * c5 + m[6] * c2 - m[7] * c1) * invDet;
		out[5] = (m[0] * c5 - m[2] * c2 + m[3] * c1) * invDet;
		out[9] = (-m[12] * s5 + m[14] * s2 - m[15] * s1) * invDet;
		out[13] = (m[8] * s5 - m[10] * s2 + m[11] * s1) * invDet;

		out[2] = (m[4] * c4 - m[5] * c2 + m[7] * c0) * invDet;
		out[6] = (-m[0] * c4 + m[1] * c2 - m[3] * c0) * invDet;
		out[10] = (m[12] * s4 - m[13] * s2 + m[15] * s0) * invDet;
		out[14] = (-m[8] * s4 + m[9] * s2 - m[11] * s0) * invDet;

		out[3] = (-m[4] * c3 + m[5] * c1 - m[6] * c0) * invDet;
		out[7] = (m[0] * c3 - m[1] * c1 + m[2] * c0) * invDet;
		out[11] = (-m[12] * s3 + m[13] * s1 - m[14] * s0) * invDet;
		out[15] = (m[8] * s3 - m[9] * s1 + m[10] * s0) * invDet;
	}

	@Override
	public int getUniformLocation(String name) {
		// NB: We pass through calls involving u_ModelViewProjectionMatrix, u_ModelScale, and u_TextureScale, since
		//     currently patched Iris shader programs use those.

		if ("iris_BlockTex".equals(name) || "iris_LightTex".equals(name)) {
			// Not relevant for Iris shader programs
			return -1;
		}

		try {
			return super.getUniformLocation(name);
		} catch (NullPointerException e) {
			// Suppress getUniformLocation
			return -1;
		}
	}
}
