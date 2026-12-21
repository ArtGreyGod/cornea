/*
 * Part of Cornea, based on Iris by IrisShaders. Licensed under the GNU Lesser General Public License v3.0.
 */
package net.coderbot.iris.gl.program;

import dev.cornea.glcore.gl.GlCoreContext;
import dev.cornea.glcore.state.GlCoreState;
import dev.cornea.glcore.state.MatrixStack;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.lwjgl.opengl.GL20C;

import java.util.Arrays;

/**
 * Uploads the emulated fixed-function state to the {@code iris_ff*} uniforms that
 * {@link net.coderbot.iris.pipeline.transform.CoreProfileTransformer} adds to patched shaders.
 *
 * <p>Compatibility contexts do this implicitly on every draw call, so this has to run right before each draw as well.
 */
public final class FixedFunctionUniforms {
	private static final int MAT4 = 16;
	private static final int TEXTURE_MATRICES = 8;

	private static final Int2ObjectMap<FixedFunctionUniforms> BY_PROGRAM = new Int2ObjectOpenHashMap<>();
	private static int lastProgramId = -1;
	private static FixedFunctionUniforms lastUniforms;

	private static final float[] SCRATCH_MVP = new float[MAT4];
	private static final float[] SCRATCH_TEX = new float[MAT4 * TEXTURE_MATRICES];
	private static final float[] SCRATCH_NORMAL = new float[9];
	private static final float[] SCRATCH_DERIVED = new float[MAT4];
	private static final float[] SCRATCH_INV = new float[MAT4];

	private final int modelView;
	private final int modelViewInv;
	private final int modelViewTrans;
	private final int modelViewInvTrans;
	private final int projection;
	private final int projectionInv;
	private final int projectionTrans;
	private final int projectionInvTrans;
	private final int modelViewProjection;
	private final int modelViewProjectionInv;
	private final int modelViewProjectionTrans;
	private final int modelViewProjectionInvTrans;
	private final int normal;
	private final int texture;
	private final int alphaTestFunc;
	private final int alphaTestRef;
	private final int fogColor;
	private final int fogDensity;
	private final int fogStart;
	private final int fogEnd;
	private final int fogScale;
	private final boolean usesMv;
	private final boolean usesProj;
	private final boolean usesMvp;
	private final boolean usesFog;

	// Generation stamps for the values currently stored in this program object.
	private int lastMvGen = -1;
	private int lastProjGen = -1;
	private int lastMvpMvGen = -1;
	private int lastMvpProjGen = -1;
	private int lastNormalGen = -1;
	private final int[] lastTexGen = new int[TEXTURE_MATRICES];

	private final float[] lastAlphaTest = unset(2);
	private final float[] lastFogColor = unset(4);
	private float lastFogDensity = Float.NaN;
	private float lastFogStart = Float.NaN;
	private float lastFogEnd = Float.NaN;
	private float lastFogScale = Float.NaN;

	private FixedFunctionUniforms(int program) {
		Arrays.fill(lastTexGen, -1);
		modelView = GL20C.glGetUniformLocation(program, "iris_ffModelViewMatrix");
		modelViewInv = GL20C.glGetUniformLocation(program, "iris_ffModelViewMatrixInverse");
		modelViewTrans = GL20C.glGetUniformLocation(program, "iris_ffModelViewMatrixTranspose");
		modelViewInvTrans = GL20C.glGetUniformLocation(program, "iris_ffModelViewMatrixInverseTranspose");
		usesMv = modelView != -1 || modelViewInv != -1 || modelViewTrans != -1 || modelViewInvTrans != -1;

		projection = GL20C.glGetUniformLocation(program, "iris_ffProjectionMatrix");
		projectionInv = GL20C.glGetUniformLocation(program, "iris_ffProjectionMatrixInverse");
		projectionTrans = GL20C.glGetUniformLocation(program, "iris_ffProjectionMatrixTranspose");
		projectionInvTrans = GL20C.glGetUniformLocation(program, "iris_ffProjectionMatrixInverseTranspose");
		usesProj = projection != -1 || projectionInv != -1 || projectionTrans != -1 || projectionInvTrans != -1;

		modelViewProjection = GL20C.glGetUniformLocation(program, "iris_ffModelViewProjectionMatrix");
		modelViewProjectionInv = GL20C.glGetUniformLocation(program, "iris_ffModelViewProjectionMatrixInverse");
		modelViewProjectionTrans = GL20C.glGetUniformLocation(program, "iris_ffModelViewProjectionMatrixTranspose");
		modelViewProjectionInvTrans = GL20C.glGetUniformLocation(program, "iris_ffModelViewProjectionMatrixInverseTranspose");
		usesMvp = modelViewProjection != -1 || modelViewProjectionInv != -1 || modelViewProjectionTrans != -1 || modelViewProjectionInvTrans != -1;

		normal = GL20C.glGetUniformLocation(program, "iris_ffNormalMatrix");
		texture = GL20C.glGetUniformLocation(program, "iris_ffTextureMatrix");
		alphaTestFunc = GL20C.glGetUniformLocation(program, "iris_ffAlphaTestFunc");
		alphaTestRef = GL20C.glGetUniformLocation(program, "iris_ffAlphaTestRef");
		fogColor = GL20C.glGetUniformLocation(program, "iris_ffFog.color");
		fogDensity = GL20C.glGetUniformLocation(program, "iris_ffFog.density");
		fogStart = GL20C.glGetUniformLocation(program, "iris_ffFog.start");
		fogEnd = GL20C.glGetUniformLocation(program, "iris_ffFog.end");
		fogScale = GL20C.glGetUniformLocation(program, "iris_ffFog.scale");
		usesFog = fogColor != -1 || fogDensity != -1 || fogStart != -1 || fogEnd != -1 || fogScale != -1;
	}

	/**
	 * Makes every draw that uses a custom program upload the state first.
	 */
	public static void install() {
		GlCoreContext.get().setExternalProgramDrawHook(
				() -> upload(GlCoreContext.get().state().externalProgram));
	}

	/**
	 * Uploads the current state to the given program, which must be the active one.
	 */
	public static void upload(int program) {
		FixedFunctionUniforms uniforms;
		if (program == lastProgramId && lastUniforms != null) {
			uniforms = lastUniforms;
		} else {
			uniforms = BY_PROGRAM.get(program);
			if (uniforms == null) {
				uniforms = new FixedFunctionUniforms(program);
				BY_PROGRAM.put(program, uniforms);
			}
			lastProgramId = program;
			lastUniforms = uniforms;
		}

		uniforms.upload(GlCoreContext.get().state());
	}

	/**
	 * Must be called whenever a program is created or deleted, since OpenGL reuses program names.
	 */
	public static void invalidate(int program) {
		BY_PROGRAM.remove(program);
		if (lastProgramId == program) {
			lastProgramId = -1;
			lastUniforms = null;
		}
		// OpenGL reuses names, so this might be a different program from now on.
		GlCoreContext.get().setUsesTessellation(program, false);
	}

	private void upload(GlCoreState state) {
		int mvGen = state.modelView.generation();
		if (usesMv && lastMvGen != mvGen) {
			lastMvGen = mvGen;
			uploadMatrixVariants(state.modelView.peekCurrent(), modelView, modelViewInv, modelViewTrans, modelViewInvTrans);
		}

		int projGen = state.projection.generation();
		if (usesProj && lastProjGen != projGen) {
			lastProjGen = projGen;
			uploadMatrixVariants(state.projection.peekCurrent(), projection, projectionInv, projectionTrans, projectionInvTrans);
		}

		if (usesMvp && (lastMvpMvGen != mvGen || lastMvpProjGen != projGen)) {
			lastMvpMvGen = mvGen;
			lastMvpProjGen = projGen;
			multiply(state.projection.peekCurrent(), state.modelView.peekCurrent(), SCRATCH_MVP);
			uploadMatrixVariants(SCRATCH_MVP, modelViewProjection, modelViewProjectionInv, modelViewProjectionTrans, modelViewProjectionInvTrans);
		}

		if (normal != -1 && lastNormalGen != mvGen) {
			lastNormalGen = mvGen;
			state.modelView.computeNormalMatrix(SCRATCH_NORMAL);
			GL20C.glUniformMatrix3fv(normal, false, SCRATCH_NORMAL);
		}

		if (texture != -1) {
			boolean texDirty = false;
			for (int unit = 0; unit < TEXTURE_MATRICES; unit++) {
				MatrixStack matrix = state.textureMatrices[unit];
				int gen = matrix.generation();
				if (lastTexGen[unit] != gen) {
					lastTexGen[unit] = gen;
					System.arraycopy(matrix.peekCurrent(), 0, SCRATCH_TEX, unit * MAT4, MAT4);
					texDirty = true;
				}
			}
			if (texDirty) {
				GL20C.glUniformMatrix4fv(texture, false, SCRATCH_TEX);
			}
		}

		if (alphaTestFunc != -1 || alphaTestRef != -1) {
			float func = state.alphaTestEnabled ? state.alphaTestFunc : GlCoreState.GL_ALWAYS;
			float ref = state.alphaTestRef;
			if (Float.floatToRawIntBits(lastAlphaTest[0]) != Float.floatToRawIntBits(func)
					|| Float.floatToRawIntBits(lastAlphaTest[1]) != Float.floatToRawIntBits(ref)) {
				lastAlphaTest[0] = func;
				lastAlphaTest[1] = ref;
				if (alphaTestFunc != -1) {
					GL20C.glUniform1i(alphaTestFunc, (int) func);
				}
				if (alphaTestRef != -1) {
					GL20C.glUniform1f(alphaTestRef, ref);
				}
			}
		}

		if (usesFog) {
			if (fogColor != -1) {
				float[] fc = state.fogColor;
				if (Float.floatToRawIntBits(lastFogColor[0]) != Float.floatToRawIntBits(fc[0])
						|| Float.floatToRawIntBits(lastFogColor[1]) != Float.floatToRawIntBits(fc[1])
						|| Float.floatToRawIntBits(lastFogColor[2]) != Float.floatToRawIntBits(fc[2])
						|| Float.floatToRawIntBits(lastFogColor[3]) != Float.floatToRawIntBits(fc[3])) {
					lastFogColor[0] = fc[0];
					lastFogColor[1] = fc[1];
					lastFogColor[2] = fc[2];
					lastFogColor[3] = fc[3];
					GL20C.glUniform4fv(fogColor, lastFogColor);
				}
			}
			if (fogDensity != -1 && Float.floatToRawIntBits(lastFogDensity) != Float.floatToRawIntBits(state.fogDensity)) {
				lastFogDensity = state.fogDensity;
				GL20C.glUniform1f(fogDensity, lastFogDensity);
			}
			if (fogStart != -1 && Float.floatToRawIntBits(lastFogStart) != Float.floatToRawIntBits(state.fogStart)) {
				lastFogStart = state.fogStart;
				GL20C.glUniform1f(fogStart, lastFogStart);
			}
			if (fogEnd != -1 && Float.floatToRawIntBits(lastFogEnd) != Float.floatToRawIntBits(state.fogEnd)) {
				lastFogEnd = state.fogEnd;
				GL20C.glUniform1f(fogEnd, lastFogEnd);
			}
			if (fogScale != -1) {
				float scale = 1.0f / (state.fogEnd - state.fogStart);
				if (Float.floatToRawIntBits(lastFogScale) != Float.floatToRawIntBits(scale)) {
					lastFogScale = scale;
					GL20C.glUniform1f(fogScale, scale);
				}
			}
		}
	}

	private static void uploadMatrixVariants(float[] m, int loc, int locInv, int locTrans, int locInvTrans) {
		if (loc != -1) {
			GL20C.glUniformMatrix4fv(loc, false, m);
		}
		if (locTrans != -1) {
			transpose4(m, SCRATCH_DERIVED);
			GL20C.glUniformMatrix4fv(locTrans, false, SCRATCH_DERIVED);
		}
		if (locInv != -1 || locInvTrans != -1) {
			invert4(m, SCRATCH_INV);
			if (locInv != -1) {
				GL20C.glUniformMatrix4fv(locInv, false, SCRATCH_INV);
			}
			if (locInvTrans != -1) {
				transpose4(SCRATCH_INV, SCRATCH_DERIVED);
				GL20C.glUniformMatrix4fv(locInvTrans, false, SCRATCH_DERIVED);
			}
		}
	}

	private static void multiply(float[] left, float[] right, float[] out) {
		for (int col = 0; col < 4; col++) {
			int colOff = col * 4;
			float r0 = right[colOff];
			float r1 = right[colOff + 1];
			float r2 = right[colOff + 2];
			float r3 = right[colOff + 3];
			for (int row = 0; row < 4; row++) {
				out[colOff + row] = left[row] * r0
						+ left[4 + row] * r1
						+ left[8 + row] * r2
						+ left[12 + row] * r3;
			}
		}
	}

	private static void transpose4(float[] m, float[] out) {
		out[0] = m[0];  out[1] = m[4];  out[2] = m[8];   out[3] = m[12];
		out[4] = m[1];  out[5] = m[5];  out[6] = m[9];   out[7] = m[13];
		out[8] = m[2];  out[9] = m[6];  out[10] = m[10]; out[11] = m[14];
		out[12] = m[3]; out[13] = m[7]; out[14] = m[11]; out[15] = m[15];
	}

	private static void invert4(float[] m, float[] out) {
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
			System.arraycopy(m, 0, out, 0, MAT4);
			return;
		}
		float invDet = 1.0f / det;

		out[0] = (m[5] * c5 - m[6] * c4 + m[7] * c3) * invDet;
		out[1] = (-m[1] * c5 + m[2] * c4 - m[3] * c3) * invDet;
		out[2] = (m[13] * s5 - m[14] * s4 + m[15] * s3) * invDet;
		out[3] = (-m[9] * s5 + m[10] * s4 - m[11] * s3) * invDet;

		out[4] = (-m[4] * c5 + m[6] * c2 - m[7] * c1) * invDet;
		out[5] = (m[0] * c5 - m[2] * c2 + m[3] * c1) * invDet;
		out[6] = (-m[12] * s5 + m[14] * s2 - m[15] * s1) * invDet;
		out[7] = (m[8] * s5 - m[10] * s2 + m[11] * s1) * invDet;

		out[8] = (m[4] * c4 - m[5] * c2 + m[7] * c0) * invDet;
		out[9] = (-m[0] * c4 + m[1] * c2 - m[3] * c0) * invDet;
		out[10] = (m[12] * s4 - m[13] * s2 + m[15] * s0) * invDet;
		out[11] = (-m[8] * s4 + m[9] * s2 - m[11] * s0) * invDet;

		out[12] = (-m[4] * c3 + m[5] * c1 - m[6] * c0) * invDet;
		out[13] = (m[0] * c3 - m[1] * c1 + m[2] * c0) * invDet;
		out[14] = (-m[12] * s3 + m[13] * s1 - m[14] * s0) * invDet;
		out[15] = (m[8] * s3 - m[9] * s1 + m[10] * s0) * invDet;
	}

	private static float[] unset(int length) {
		float[] values = new float[length];
		Arrays.fill(values, Float.NaN);
		return values;
	}
}
