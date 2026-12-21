/*
 * Part of Cornea, based on Iris by IrisShaders. Licensed under the GNU Lesser General Public License v3.0.
 */
package net.coderbot.iris.gl;

import java.util.ArrayList;
import java.util.List;

/**
 * Remembers the OpenGL objects that are created while a pipeline is being built, so that they can be freed if that fails
 * halfway. They include shadow maps and render targets, so leaking them costs hundreds of megabytes each time.
 */
public class ResourceTracker {
	private static List<Runnable> created;

	public static void begin() {
		created = new ArrayList<>();
	}

	/** @param destroy frees the object, or does nothing if that already happened */
	public static void onCreated(Runnable destroy) {
		if (created != null) {
			created.add(destroy);
		}
	}

	/** Everything went well, the new owner is responsible for freeing the objects. */
	public static void commit() {
		created = null;
	}

	public static void destroyAll(Throwable cause) {
		List<Runnable> resources = created;
		created = null;
		// Tear down dependants first and preserve the original shader error.
		for (int i = resources.size() - 1; i >= 0; i--) {
			try {
				resources.get(i).run();
			} catch (RuntimeException cleanupFailure) {
				cause.addSuppressed(cleanupFailure);
			}
		}
	}
}
