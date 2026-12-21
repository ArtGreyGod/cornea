package net.coderbot.iris.gl.buffer;

public final class ShaderStorageInfo {
	private final long size;
	private final boolean relative;
	private final float scaleX;
	private final float scaleY;

	public ShaderStorageInfo(long size, boolean relative, float scaleX, float scaleY) {
		this.size = size;
		this.relative = relative;
		this.scaleX = scaleX;
		this.scaleY = scaleY;
	}

	/** Relative sizes are bytes per scaled pixel. Validate before allocating or replacing a GL name. */
	long allocationSize(int width, int height) {
		if (size <= 0) {
			throw new IllegalArgumentException("Buffer size must be positive");
		}
		if (!relative) {
			return size;
		}
		if (!Float.isFinite(scaleX) || !Float.isFinite(scaleY) || scaleX <= 0 || scaleY <= 0) {
			throw new IllegalArgumentException("Relative buffer scales must be finite and positive");
		}
		long scaledWidth = Math.max(1L, (long) (width * scaleX));
		long scaledHeight = Math.max(1L, (long) (height * scaleY));
		return Math.multiplyExact(Math.multiplyExact(scaledWidth, scaledHeight), size);
	}

	public long size() {
		return size;
	}

	public boolean relative() {
		return relative;
	}

	public float scaleX() {
		return scaleX;
	}

	public float scaleY() {
		return scaleY;
	}

}
