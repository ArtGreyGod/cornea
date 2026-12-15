package net.coderbot.iris.shaderpack;

public final class IndirectPointer {
	private final int buffer;
	private final long offset;

	public IndirectPointer(int buffer, long offset) {
		this.buffer = buffer;
		this.offset = offset;
	}

	public int buffer() {
		return buffer;
	}

	public long offset() {
		return offset;
	}

}
