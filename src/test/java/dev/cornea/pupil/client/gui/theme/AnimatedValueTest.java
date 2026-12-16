package dev.cornea.pupil.client.gui.theme;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AnimatedValueTest {
	private static final long MS = 1_000_000L;

	@Test
	void startsWithoutMoving() {
		assertEquals(1.0F, new AnimatedValue(160).follow(1, 1000 * MS));
	}

	@Test
	void glidesToTheTarget() {
		AnimatedValue value = new AnimatedValue(160);
		value.follow(0, 1000 * MS);

		float previous = 0;
		for (int time = 16; time <= 160; time += 16) {
			float current = value.follow(1, (1000 + time) * MS);
			assertTrue(current > previous && current < 1, "at " + time + " ms: " + current);
			previous = current;
		}

		assertEquals(0.95F, previous, 0.01F);
	}

	@Test
	void doesNotDependOnTheFrameRate() {
		AnimatedValue slow = new AnimatedValue(160);
		AnimatedValue fast = new AnimatedValue(160);
		slow.follow(0, 1000 * MS);
		fast.follow(0, 1000 * MS);
		float last = 0;

		for (int time = 4; time <= 80; time += 4) {
			last = fast.follow(1, (1000 + time) * MS);
		}

		assertEquals(slow.follow(1, 1080 * MS), last, 0.001F);
	}

	@Test
	void jumpsIfItWasNotOnTheScreen() {
		AnimatedValue value = new AnimatedValue(160);
		value.follow(0, 1000 * MS);
		assertEquals(1.0F, value.follow(1, 5000 * MS));
	}
}
