package net.coderbot.iris.vertices;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NormalHelperTest {
	private static TriView tri(float[] x, float[] y, float[] z, float[] u, float[] v) {
		return new TriView() {
			@Override public float x(int i) { return x[i]; }
			@Override public float y(int i) { return y[i]; }
			@Override public float z(int i) { return z[i]; }
			@Override public float u(int i) { return u[i]; }
			@Override public float v(int i) { return v[i]; }
		};
	}

	private static int referenceTangent(float nx, float ny, float nz, TriView t, boolean smooth) {
		float x0 = t.x(0), y0 = t.y(0), z0 = t.z(0);
		float x1 = t.x(1), y1 = t.y(1), z1 = t.z(1);
		float x2 = t.x(2), y2 = t.y(2), z2 = t.z(2);
		if (smooth) {
			float d0 = x0 * nx + y0 * ny + z0 * nz;
			float d1 = x1 * nx + y1 * ny + z1 * nz;
			float d2 = x2 * nx + y2 * ny + z2 * nz;
			x0 -= d0 * nx; y0 -= d0 * ny; z0 -= d0 * nz;
			x1 -= d1 * nx; y1 -= d1 * ny; z1 -= d1 * nz;
			x2 -= d2 * nx; y2 -= d2 * ny; z2 -= d2 * nz;
		}
		float e1x = x1 - x0, e1y = y1 - y0, e1z = z1 - z0;
		float e2x = x2 - x0, e2y = y2 - y0, e2z = z2 - z0;
		float du1 = t.u(1) - t.u(0), dv1 = t.v(1) - t.v(0);
		float du2 = t.u(2) - t.u(0), dv2 = t.v(2) - t.v(0);
		float d = du1 * dv2 - du2 * dv1;
		float f = d == 0.0f ? 1.0f : 1.0f / d;
		float tx = f * (dv2 * e1x - dv1 * e2x);
		float ty = f * (dv2 * e1y - dv1 * e2y);
		float tz = f * (dv2 * e1z - dv1 * e2z);
		float tl = tx * tx + ty * ty + tz * tz;
		float tc = tl == 0.0f ? 1.0f : (float) (1.0 / Math.sqrt(tl));
		tx *= tc; ty *= tc; tz *= tc;
		float bx = f * (-du2 * e1x + du1 * e2x);
		float by = f * (-du2 * e1y + du1 * e2y);
		float bz = f * (-du2 * e1z + du1 * e2z);
		float bl = bx * bx + by * by + bz * bz;
		float bc = bl == 0.0f ? 1.0f : (float) (1.0 / Math.sqrt(bl));
		bx *= bc; by *= bc; bz *= bc;
		float px = ty * nz - tz * ny;
		float py = tz * nx - tx * nz;
		float pz = tx * ny - ty * nx;
		float dot = bx * px + by * py + bz * pz;
		return NormI8.pack(tx, ty, tz, dot < 0 ? -1.0f : 1.0f);
	}

	@Test
	void matchesNormalizedBitangentReference() {
		TriView rightHanded = tri(
			new float[] {0, 1, 0},
			new float[] {0, 0, 1},
			new float[] {0, 0, 0},
			new float[] {0, 1, 0},
			new float[] {0, 0, 1});
		assertEquals(referenceTangent(0, 0, 1, rightHanded, false), NormalHelper.computeTangent(0, 0, 1, rightHanded));
		assertEquals(referenceTangent(0, 0, 1, rightHanded, true), NormalHelper.computeTangentSmooth(0, 0, 1, rightHanded));

		TriView mirrored = tri(
			new float[] {0, 2, 0.5f},
			new float[] {0, 0, 3},
			new float[] {0, 0.2f, -0.4f},
			new float[] {0, 0.001f, 0},
			new float[] {0, 0, -0.002f});
		assertEquals(referenceTangent(0, 0, 1, mirrored, false), NormalHelper.computeTangent(0, 0, 1, mirrored));
		assertEquals(referenceTangent(0, 0, 1, mirrored, true), NormalHelper.computeTangentSmooth(0, 0, 1, mirrored));

		TriView degenerate = tri(
			new float[] {0, 1, 1},
			new float[] {0, 0, 0},
			new float[] {0, 0, 0},
			new float[] {0, 0, 0},
			new float[] {0, 0, 0});
		assertEquals(referenceTangent(0, 1, 0, degenerate, false), NormalHelper.computeTangent(0, 1, 0, degenerate));
	}
}
