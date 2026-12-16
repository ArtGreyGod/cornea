package net.coderbot.iris.gui.element;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.cornea.pupil.client.gui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ObjectSelectionList;

public class IrisObjectSelectionList<E extends ObjectSelectionList.Entry<E>> extends ObjectSelectionList<E> {
	private static final int MAX_ROW_WIDTH = 440;
	private static final int SCROLLBAR_SPACE = 4;

	public IrisObjectSelectionList(Minecraft client, int width, int height, int top, int bottom, int left, int right, int itemHeight) {
		super(client, Math.min(MAX_ROW_WIDTH, width - SCROLLBAR_SPACE), height, top, bottom, itemHeight);

		this.x0 = left;
		this.x1 = right;
		this.setRenderSelection(false);
	}

	@Override
	public int getRowWidth() {
		return this.width;
	}

	@Override
	protected int getRowLeft() {
		return this.x0;
	}

	@Override
	protected int getScrollbarPosition() {
		return this.x0 + this.width + 2;
	}

	private double getMaxScrollAmount() {
		return Math.max(0, this.getMaxPosition() - (this.y1 - this.y0 - 4));
	}

	/** Without the dirt background and the black box around the selected entry that vanilla draws. */
	@Override
	public void render(PoseStack poseStack, int mouseX, int mouseY, float tickDelta) {
		Theme.beginScissor(this.x0, this.y0, this.x1, this.y1);
		this.renderList(poseStack, this.getRowLeft(), this.y0 + 4 - (int) this.getScrollAmount(), mouseX, mouseY, tickDelta);
		Theme.endScissor();
		Theme.drawScrollbar(poseStack, this.getScrollbarPosition(), this.y0, this.y1, this.getScrollAmount(), this.getMaxScrollAmount(), Theme.SHADERS);
	}

	public void select(int entry) {
		setSelected(this.getEntry(entry));
	}
}
