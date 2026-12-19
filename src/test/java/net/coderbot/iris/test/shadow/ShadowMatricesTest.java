package net.coderbot.iris.test.shadow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Matrix4f;
import net.coderbot.iris.shadow.ShadowMatrices;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.nio.FloatBuffer;

/** These were a main method inside ShadowMatrices in Iris. */
public class ShadowMatricesTest {
	@Test
	void testMatrices() {
		// const float shadowDistance = 32.0;
		// /* SHADOWHPL:32.0 */
		float[] expected = new float[] {
				0.03125f, 0f, 0f, 0f,
				0f, 0.03125f, 0f, 0f,
				0f, 0f, -0.007814026437699795f, 0f,
				0f, 0f, -1.000390648841858f, 1f
		};

		assertMatrix("ortho projection hpl=32", expected, ShadowMatrices.createOrthoMatrix(32.0f, 0.05f, 256.0f));

		// const float shadowDistance = 110.0;
		// /* SHADOWHPL:110.0 */
		float[] expected110 = new float[] {
				0.00909090880304575f, 0, 0, 0,
				0, 0.00909090880304575f, 0, 0,
				0, 0, -0.007814026437699795f, 0,
				0, 0, -1.000390648841858f, 1
		};

		assertMatrix("ortho projection hpl=110", expected110, ShadowMatrices.createOrthoMatrix(110.0f, 0.05f, 256.0f));

		float[] expected90Proj = new float[] {
				1.0f, 0.0f, 0.0f, 0.0f,
				0.0f, 1.0f, 0.0f, 0.0f,
				0.0f, 0.0f, -1.0003906f, -1.0f,
				0.0f, 0.0f, -0.10001954f, 1.0f // Iris uses 1 here, a normal perspective matrix has 0
		};

		assertMatrix("perspective projection fov=90", expected90Proj, ShadowMatrices.createPerspectiveMatrix(90.0f));

		float[] expectedModelViewAtDawn = new float[] {
				// column 1
				0.21545040607452393f,
				5.820481518981069E-8f,
				0.9765146970748901f,
				0,
				// column 2
				-0.9765147466795349f,
				1.2841844920785661E-8f,
				0.21545039117336273f,
				0,
				// column 3
				0,
				-0.9999999403953552f,
				5.960464477539063E-8f,
				0,
				// column 4
				0.38002151250839233f,
				1.0264281034469604f,
				-0.4463119506836f, // 100 less before Iris 1.7, which moved the shadow camera to the player
				1
		};

		PoseStack modelView = new PoseStack();

		// NB: At dawn, the shadow angle is NOT zero.
		// When DayTime=0, skyAngle = 282 degrees.
		// Thus, sunAngle = shadowAngle = 0.03451777f
		ShadowMatrices.createModelViewMatrix(modelView, 0.03451777f, 2.0f,
				0.0f, 0.646045982837677f, 82.53274536132812f, -514.0264282226562f);

		assertMatrix("model view at dawn", expectedModelViewAtDawn, toFloatArray(modelView.last().pose()));
	}

	private static float[] toFloatArray(Matrix4f matrix) {
		FloatBuffer buffer = FloatBuffer.allocate(16);
		matrix.store(buffer);

		return buffer.array();
	}

	private static void assertMatrix(String name, float[] expected, float[] created) {
		Assertions.assertArrayEquals(expected, created, 0.0005f, name);
	}
}
