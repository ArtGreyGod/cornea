package net.coderbot.iris.gl.buffer;

import net.coderbot.iris.shaderpack.IndirectPointer;
import org.jetbrains.annotations.Nullable;

public final class FilledIndirectPointer {
	private final ShaderStorageBuffer buffer;
	private final long offset;

	private FilledIndirectPointer(ShaderStorageBuffer buffer, long offset) {
		this.buffer = buffer;
		this.offset = offset;
	}

	@Nullable
	public static FilledIndirectPointer basedOff(@Nullable ShaderStorageBufferHolder holder, @Nullable IndirectPointer pointer) {
		if (pointer == null || holder == null) {
			return null;
		}

		return new FilledIndirectPointer(holder.getBuffer(pointer.buffer()), pointer.offset());
	}

	public int buffer() {
		return buffer.getId();
	}

	public long offset() {
		return offset;
	}
}
