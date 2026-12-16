package net.coderbot.iris.test.shaderpack;

import net.coderbot.iris.gui.PackName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class PackNameTest {
	private static void check(String fileName, String name, String version) {
		PackName result = PackName.parse(fileName);
		assertEquals(name, result.getName());
		assertEquals(version, result.getVersion());
	}

	@Test
	void splitsNameAndVersion() {
		check("BSL_v10.1.3.zip", "BSL", "v10.1.3");
		check("ComplementaryReimagined_r5.6.1.zip", "Complementary Reimagined", "r5.6.1");
		check("MakeUp-UltraFast-9.3h.zip", "MakeUp UltraFast", "9.3h");
		check("Mellow v3.5.1.zip", "Mellow", "v3.5.1");
		check("Solas_V3.1c.zip", "Solas", "V3.1c");
	}

	@Test
	void keepsWhatItDoesNotUnderstand() {
		check("Sildur's Vibrant Shaders v1.51 High.zip", "Sildur's Vibrant Shaders v1.51 High", "");
		check("my-folder", "my folder", "");
		check("MakeUp", "MakeUp", "");
		check("_.zip", "_.zip", "");
		check("1.0.zip", "1.0", "");
	}
}
