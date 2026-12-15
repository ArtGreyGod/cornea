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
	private static final float[] SCRATCH = new float[MAT4 * TEXTURE_MATRICES];
	private static final float[] SCRATCH_PROJECTION = new float[MAT4];

	private final int modelView;
	private final int projection;
	private final int modelViewProjection;
	private final int normal;
	private final int texture;
	private final int alphaTestFunc;
	private final int alphaTestRef;
	private final int fogColor;
	private final int fogDensity;
	private final int fogStart;
	private final int fogEnd;
	private final int fogScale;
	private final boolean usesFog;

	// The values currently stored in the program object.
	private final float[] lastModelView = unset(MAT4);
	private final float[] lastProjection = unset(MAT4);
	private final float[] lastModelViewProjection = unset(MAT4);
	private final float[] lastNormal = unset(9);
	private final float[] lastTexture = unset(MAT4 * TEXTURE_MATRICES);
	private final float[] lastAlphaTest = unset(2);

	private FixedFunctionUniforms(int program) {
		modelView = GL20C.glGetUniformLocation(program, "iris_ffModelViewMatrix");
		projection = GL20C.glGetUniformLocation(program, "iris_ffProjectionMatrix");
		modelViewProjection = GL20C.glGetUniformLocation(program, "iris_ffModelViewProjectionMatrix");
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
		FixedFunctionUniforms uniforms = BY_PROGRAM.get(program);

		if (uniforms == null) {
			uniforms = new FixedFunctionUniforms(program);
			BY_PROGRAM.put(program, uniforms);
		}

		uniforms.upload(GlCoreContext.get().state());
	}

	/**
	 * Must be called whenever a program is created or deleted, since OpenGL reuses program names.
	 */
	public static void invalidate(int program) {
		BY_PROGRAM.remove(program);
		// OpenGL reuses names, so this might be a different program from now on.
		GlCoreContext.get().setUsesTessellation(program, false);
	}

	private void upload(GlCoreState state) {
		if (modelView != -1) {
			state.modelView.readCurrent(SCRATCH);
			uploadMatrices(modelView, MAT4, lastModelView);
		}

		if (projection != -1) {
			state.projection.readCurrent(SCRATCH);
			uploadMatrices(projection, MAT4, lastProjection);
		}

		if (modelViewProjection != -1) {
			state.projection.readCurrent(SCRATCH_PROJECTION);
			float[] modelViewMatrix = state.modelView.copyCurrent();
			multiply(SCRATCH_PROJECTION, modelViewMatrix, SCRATCH);
			uploadMatrices(modelViewProjection, MAT4, lastModelViewProjection);
		}

		if (normal != -1) {
			state.modelView.computeNormalMatrix(SCRATCH);
			if (changed(lastNormal, 9)) {
				GL20C.glUniformMatrix3fv(normal, false, lastNormal);
			}
		}

		if (texture != -1) {
			for (int unit = 0; unit < TEXTURE_MATRICES; unit++) {
				MatrixStack matrix = state.textureMatrices[unit];
				System.arraycopy(matrix.copyCurrent(), 0, SCRATCH, unit * MAT4, MAT4);
			}
			uploadMatrices(texture, MAT4 * TEXTURE_MATRICES, lastTexture);
		}

		if (alphaTestFunc != -1 || alphaTestRef != -1) {
			SCRATCH[0] = state.alphaTestEnabled ? state.alphaTestFunc : GlCoreState.GL_ALWAYS;
			SCRATCH[1] = state.alphaTestRef;
			if (changed(lastAlphaTest, 2)) {
				GL20C.glUniform1i(alphaTestFunc, (int) lastAlphaTest[0]);
				GL20C.glUniform1f(alphaTestRef, lastAlphaTest[1]);
			}
		}

		if (usesFog) {
			GL20C.glUniform4fv(fogColor, state.fogColor);
			GL20C.glUniform1f(fogDensity, state.fogDensity);
			GL20C.glUniform1f(fogStart, state.fogStart);
			GL20C.glUniform1f(fogEnd, state.fogEnd);
			GL20C.glUniform1f(fogScale, 1.0f / (state.fogEnd - state.fogStart));
		}
	}

	private static void uploadMatrices(int location, int length, float[] last) {
		if (changed(last, length)) {
			GL20C.glUniformMatrix4fv(location, false, last);
		}
	}

	/**
	 * Copies the scratch buffer to {@code last} and returns whether that changed anything.
	 */
	private static boolean changed(float[] last, int length) {
		boolean changed = false;

		for (int i = 0; i < length; i++) {
			if (Float.floatToRawIntBits(last[i]) != Float.floatToRawIntBits(SCRATCH[i])) {
				last[i] = SCRATCH[i];
				changed = true;
			}
		}

		return changed;
	}

	private static void multiply(float[] left, float[] right, float[] out) {
		for (int col = 0; col < 4; col++) {
			for (int row = 0; row < 4; row++) {
				float sum = 0.0f;
				for (int k = 0; k < 4; k++) {
					sum += left[k * 4 + row] * right[col * 4 + k];
				}
				out[col * 4 + row] = sum;
			}
		}
	}

	private static float[] unset(int length) {
		float[] values = new float[length];
		Arrays.fill(values, Float.NaN);
		return values;
	}
}
