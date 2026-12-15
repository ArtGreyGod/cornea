package net.coderbot.iris.shaderpack;

/** The part of the screen that a composite pass covers. Everything is relative to the size of the screen. */
public final class ViewportData {
	private final float scale;
	private final float viewportX;
	private final float viewportY;

	public ViewportData(float scale, float viewportX, float viewportY) {
		this.scale = scale;
		this.viewportX = viewportX;
		this.viewportY = viewportY;
	}

	public float scale() {
		return scale;
	}

	public float viewportX() {
		return viewportX;
	}

	public float viewportY() {
		return viewportY;
	}

	private static final ViewportData DEFAULT = new ViewportData(1.0f, 0.0f, 0.0f);

	public static ViewportData defaultValue() {
		return DEFAULT;
	}
}
