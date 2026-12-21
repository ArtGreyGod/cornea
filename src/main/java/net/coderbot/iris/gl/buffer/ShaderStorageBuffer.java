package net.coderbot.iris.gl.buffer;

import net.coderbot.iris.gl.ResourceTracker;
import com.mojang.blaze3d.platform.GlStateManager;
import net.coderbot.iris.gl.IrisRenderSystem;
import org.lwjgl.opengl.GL43C;

// Resizing immutable storage replaces the GL name but keeps this object alive.
public class ShaderStorageBuffer {
	protected int id;
	protected final int index;
	protected final ShaderStorageInfo info;

	public ShaderStorageBuffer(int index, ShaderStorageInfo info, int width, int height) {
		this.index = index;
		this.info = info;
		allocate(width, height);
		ResourceTracker.onCreated(this::destroy);
	}

	public final int getIndex() {
		return index;
	}

	public final long getSize() {
		return info.size();
	}

	protected void destroy() {
		IrisRenderSystem.bindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, index, 0);
		// DO NOT use the GlStateManager version here! On Linux, it will attempt to clear the data using BufferData and cause GL errors.
		IrisRenderSystem.deleteBuffers(id);
	}

	public void bind() {
		IrisRenderSystem.bindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, index, id);
	}

	public void resizeIfRelative(int width, int height) {
		if (info.relative()) {
			allocate(width, height);
			GlStateManager._glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, 0);
		}
	}

	private void allocate(int width, int height) {
		long size = info.allocationSize(width, height);
		if (size > IrisRenderSystem.getVRAM()) {
			throw new IllegalArgumentException("SSBO " + index + " requests " + size + " bytes, exceeding available video memory");
		}
		int replacement = GlStateManager._glGenBuffers();
		try {
			GlStateManager._glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, replacement);
			IrisRenderSystem.bufferStorage(GL43C.GL_SHADER_STORAGE_BUFFER, size, 0);
			IrisRenderSystem.clearBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, GL43C.GL_R8, 0, size,
				GL43C.GL_RED, GL43C.GL_BYTE, new int[] {0});
			IrisRenderSystem.bindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, index, replacement);
		} catch (RuntimeException e) {
			IrisRenderSystem.deleteBuffers(replacement);
			throw e;
		}
		if (id != 0) {
			IrisRenderSystem.deleteBuffers(id);
		}
		id = replacement;
	}

	public int getId() {
		return id;
	}
}
