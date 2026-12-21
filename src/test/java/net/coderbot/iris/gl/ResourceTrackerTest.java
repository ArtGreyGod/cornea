package net.coderbot.iris.gl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResourceTrackerTest {
	@Test
	void failedBuildUnwindsAllResourcesWithoutMaskingCause() {
		StringBuilder order = new StringBuilder();
		ResourceTracker.begin();
		ResourceTracker.onCreated(() -> order.append('a'));
		ResourceTracker.onCreated(() -> { throw new IllegalStateException("cleanup"); });
		ResourceTracker.onCreated(() -> order.append('b'));
		Exception cause = new Exception("pack failure");
		ResourceTracker.destroyAll(cause);
		assertEquals("ba", order.toString());
		assertEquals("cleanup", cause.getSuppressed()[0].getMessage());
	}

	@Test
	void committedResourcesSurviveSubsequentFailures() {
		ResourceTracker.begin();
		ResourceTracker.onCreated(() -> fail("already transferred ownership"));
		ResourceTracker.commit();
		ResourceTracker.begin();
		ResourceTracker.destroyAll(new Exception());
	}
}
