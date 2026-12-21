package net.coderbot.iris.gl.buffer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShaderStorageInfoTest {
	@Test
	void scalesEachDimensionBeforeMultiplyingByBytesPerPixel() {
		ShaderStorageInfo relative = new ShaderStorageInfo(16, true, .5f, .25f);
		assertEquals(16L * 960 * 270, relative.allocationSize(1921, 1081));
		assertEquals(16L, relative.allocationSize(1, 1));
		assertEquals(48L, new ShaderStorageInfo(48, false, 0, 0).allocationSize(1920, 1080));
	}

	@Test
	void rejectsInvalidAndOverflowingRequests() {
		assertThrows(IllegalArgumentException.class, () -> new ShaderStorageInfo(-1, false, 0, 0).allocationSize(1, 1));
		assertThrows(IllegalArgumentException.class, () -> new ShaderStorageInfo(1, true, Float.NaN, 1).allocationSize(1, 1));
		assertThrows(ArithmeticException.class, () -> new ShaderStorageInfo(Long.MAX_VALUE, true, 1, 1).allocationSize(2, 2));
	}
}
