package net.coderbot.iris.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.cornea.pupil.client.gui.theme.Theme;
import dev.cornea.pupil.client.gui.widgets.FlatButtonWidget;
import dev.cornea.pupil.client.util.Dim2i;
import net.coderbot.iris.gui.screen.HudHideable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;

import java.util.List;

public class FeatureMissingErrorScreen extends Screen implements HudHideable {
	private static final int PADDING = 12;

	private final Screen parent;
	private final FormattedText message;
	private List<FormattedText> wrappedMessage;
	private FlatButtonWidget backButton;
	private Dim2i panel;

	public FeatureMissingErrorScreen(Screen parent, Component title, Component message) {
		super(title);
		this.parent = parent;
		this.message = message;
	}

	@Override
	protected void init() {
		super.init();

		int panelWidth = Math.min(300, this.width - 20);
		this.wrappedMessage = this.font.split(message, panelWidth - 2 * PADDING);
		int panelHeight = 2 * PADDING + 9 + 8 + 10 * this.wrappedMessage.size() + 10 + 20;
		this.panel = new Dim2i((this.width - panelWidth) / 2, (this.height - panelHeight) / 2, panelWidth, panelHeight);
		this.backButton = new FlatButtonWidget(new Dim2i(this.width / 2 - 50, this.panel.getLimitY() - PADDING - 20, 100, 20),
				CommonComponents.GUI_BACK.getString(), Theme.SHADERS, this::onClose);
		this.children.add(this.backButton);
	}

	@Override
	public void render(PoseStack poseStack, int mouseX, int mouseY, float delta) {
		Theme.drawBackdrop(this, poseStack);
		GuiUtil.drawPanel(poseStack, this.panel.getOriginX(), this.panel.getOriginY(), this.panel.getWidth(), this.panel.getHeight());

		int y = this.panel.getOriginY() + PADDING;
		this.font.drawShadow(poseStack, this.title, (this.width - this.font.width(this.title)) / 2, y, 0xFFFFFF);
		y += 17;

		for (FormattedText line : wrappedMessage) {
			this.font.drawShadow(poseStack, line, (this.width - this.font.width(line)) / 2, y, 0xFFFFFF);
			y += 10;
		}

		this.backButton.render(poseStack, mouseX, mouseY, delta);
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(parent);
	}
}
