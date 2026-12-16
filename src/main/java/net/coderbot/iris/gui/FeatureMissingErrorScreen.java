package net.coderbot.iris.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;

import java.util.List;

public class FeatureMissingErrorScreen extends Screen {
	private final Screen parent;
	private final FormattedText message;
	private List<FormattedText> wrappedMessage;

	public FeatureMissingErrorScreen(Screen parent, Component title, Component message) {
		super(title);
		this.parent = parent;
		this.message = message;
	}

	@Override
	protected void init() {
		super.init();
		this.wrappedMessage = this.font.split(message, this.width - 50);
		this.addButton(new Button(this.width / 2 - 100, Math.max(140, 125 + 9 * this.wrappedMessage.size()), 200, 20, CommonComponents.GUI_BACK, arg -> this.minecraft.setScreen(parent)));
	}

	@Override
	public void render(PoseStack poseStack, int mouseX, int mouseY, float delta) {
		this.renderBackground(poseStack);
		this.font.drawShadow(poseStack, this.title, this.width / 2 - this.font.width(this.title) / 2, 90, 0xFFFFFF);
		int y = 110;
		for (FormattedText line : wrappedMessage) {
			this.font.drawShadow(poseStack, line, this.width / 2 - this.font.width(line) / 2, y, 0xFFFFFF);
			y += 9;
		}
		super.render(poseStack, mouseX, mouseY, delta);
	}
}
