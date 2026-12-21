package net.coderbot.iris.pipeline;

import net.coderbot.iris.vendored.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ClearPassInformationTest {
	@Test
	void groupsMatchingClearTargetsAndKeepsFogAndSizesSeparate() {
		Set<ClearPassInformation> groups = new HashSet<>();
		for (int i = 0; i < 8; i++) {
			groups.add(new ClearPassInformation(new Vector4f(0f), 1280, 720));
			groups.add(new ClearPassInformation(new Vector4f(0f), 640, 360));
			groups.add(new ClearPassInformation(null, 1280, 720));
		}
		assertEquals(3, groups.size());
	}
}
