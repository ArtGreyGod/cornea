package net.coderbot.iris.gui.element.widget;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.cornea.pupil.client.gui.theme.AnimatedValue;
import dev.cornea.pupil.client.gui.theme.Theme;
import net.coderbot.iris.gui.GuiUtil;
import net.coderbot.iris.shaderpack.option.menu.OptionMenuStringOptionElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

public class SliderElementWidget extends StringElementWidget {
	private static final int MARGIN = 7;

	private final AnimatedValue thumb = new AnimatedValue(Theme.SLIDER_TIME);
	private boolean mouseDown = false;

	public SliderElementWidget(OptionMenuStringOptionElement element) {
		super(element);
	}

	@Override
	public void render(PoseStack poseStack, int x, int y, int width, int height, int mouseX, int mouseY, float tickDelta, boolean hovered) {
		this.updateRenderParams(width, 0);

		Font font = Minecraft.getInstance().font;

		// The slider is below the text, where it has the whole width.
		this.renderLabel(poseStack, x, y, width, height, hovered, y + 4);
		font.drawShadow(poseStack, this.valueLabel, x + width - 6 - font.width(this.valueLabel), y + 4, VALUE_COLOR);
		Theme.drawSlider(poseStack, x + MARGIN, y + height - 5, width - 2 * MARGIN,
				this.thumb.follow(Math.max(valueIndex, 0) / (double) Math.max(valueCount - 1, 1)), Theme.SHADERS, true, hovered || this.mouseDown);

		this.tryRenderTooltip(poseStack, mouseX, mouseY, hovered);

		if (this.mouseDown) {
			// Release if the mouse went off the slider
			if (!hovered) {
				this.onReleased();
				return;
			}

			whileDragging(x, width, mouseX);
		}
	}

	private void whileDragging(int x, int width, int mouseX) {
		float mousePositionAcrossWidget = Mth.clamp((float)(mouseX - (x + MARGIN)) / (width - 2 * MARGIN), 0, 1);

		int newValueIndex = Math.min(valueCount - 1, (int)(mousePositionAcrossWidget * valueCount));

		if (valueIndex != newValueIndex) {
			this.valueIndex = newValueIndex;

			this.updateLabels();
		}
	}

	private void onReleased() {
		mouseDown = false;

		this.queue();
		this.navigation.refresh();

		GuiUtil.playButtonClickSound();
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (button == GLFW.GLFW_MOUSE_BUTTON_1) {
			if (Screen.hasShiftDown()) {
				if (this.applyOriginalValue()) {
					this.navigation.refresh();
				}
				GuiUtil.playButtonClickSound();

				return true;
			}

			mouseDown = true;
			GuiUtil.playButtonClickSound();

			return true;
		}

		// Do not use base widget's button click behavior
		return false;
	}

	@Override
	public boolean mouseReleased(double mx, double my, int button) {
		if (button == GLFW.GLFW_MOUSE_BUTTON_1 && this.mouseDown) {
			this.onReleased();

			return true;
		}
		return super.mouseReleased(mx, my, button);
	}
}
