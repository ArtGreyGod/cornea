package net.coderbot.iris.gui.element;

import com.mojang.blaze3d.vertex.PoseStack;
import net.coderbot.iris.Iris;
import dev.cornea.pupil.client.gui.theme.AnimatedValue;
import dev.cornea.pupil.client.gui.theme.Theme;
import net.coderbot.iris.gui.GuiUtil;
import net.coderbot.iris.gui.PackName;
import net.coderbot.iris.gui.screen.ShaderPackScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;

import java.util.Collection;

public class ShaderPackSelectionList extends IrisObjectSelectionList<ShaderPackSelectionList.BaseEntry> {
	private static final Component PACK_LIST_LABEL = new TranslatableComponent("pack.iris.list.label").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY);

	private final ShaderPackScreen screen;
	private final TopButtonRowEntry topButtonRow;
	private ShaderPackEntry applied = null;

	public ShaderPackSelectionList(ShaderPackScreen screen, Minecraft client, int width, int height, int top, int bottom, int left, int right) {
		super(client, width, height, top, bottom, left, right, 24);

		this.screen = screen;
		this.topButtonRow = new TopButtonRowEntry(this, Iris.getIrisConfig().areShadersEnabled());

		refresh();
	}

	public void refresh() {
		this.clearEntries();

		Collection<String> names;

		try {
			names = Iris.getShaderpacksDirectoryManager().enumerate();
		} catch (Throwable e) {
			Iris.logger.error("Error reading files while constructing selection UI", e);

			// Not translating this since it's going to be seen very rarely,
			// We're just trying to get more information on a seemingly untraceable bug:
			// - https://github.com/IrisShaders/Iris/issues/785
			this.addLabelEntries(
					TextComponent.EMPTY,
					new TextComponent("There was an error reading your shaderpacks directory")
							.withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
					TextComponent.EMPTY,
					new TextComponent("Check your logs for more information."),
					new TextComponent("Please file an issue report including a log file."),
					new TextComponent("If you are able to identify the file causing this, " +
											 "please include it in your report as well."),
					new TextComponent("Note that this might be an issue with folder " +
											 "permissions; ensure those are correct first.")
			);

			return;
		}

		this.addEntry(topButtonRow);

		// Only allow the enable/disable shaders button if the user has
		// added a shader pack. Otherwise, the button will be disabled.
		topButtonRow.allowEnableShadersButton = names.size() > 0;

		int index = 0;

		for (String name : names) {
			index++;
			PackName displayName = PackName.parse(name);
			// For example the same pack as a folder and as a ZIP
			boolean ambiguous = names.stream().filter(other -> PackName.parse(other).toString().equals(displayName.toString())).count() > 1;
			addPackEntry(index, name, ambiguous ? PackName.of(name) : displayName);
		}

		this.addLabelEntries(PACK_LIST_LABEL);
	}

	private void addPackEntry(int index, String name, PackName displayName) {
		ShaderPackEntry entry = new ShaderPackEntry(index, this, name, displayName);

		Iris.getIrisConfig().getShaderPackName().ifPresent(currentPackName -> {
			if (name.equals(currentPackName)) {
				setSelected(entry);
				setApplied(entry);
			}
		});

		this.addEntry(entry);
	}

	public void addLabelEntries(Component ... lines) {
		for (Component text : lines) {
			this.addEntry(new LabelEntry(text));
		}
	}

	public void select(String name) {
		for (int i = 0; i < getItemCount(); i++) {
			BaseEntry entry = getEntry(i);

			if (entry instanceof ShaderPackEntry && ((ShaderPackEntry)entry).packName.equals(name)) {
				setSelected(entry);

				return;
			}
		}
	}

	public void setApplied(ShaderPackEntry entry) {
		this.applied = entry;
	}

	public ShaderPackEntry getApplied() {
		return this.applied;
	}

	public TopButtonRowEntry getTopButtonRow() {
		return topButtonRow;
	}

	public static abstract class BaseEntry extends ObjectSelectionList.Entry<BaseEntry> {
		protected BaseEntry() {}
	}

	public static class ShaderPackEntry extends BaseEntry {
		private static final Component SETTINGS_LABEL = new TranslatableComponent("options.iris.packSettings");
		private static final Component IN_USE_LABEL = new TranslatableComponent("options.iris.packInUse");
		private static final int ROW_HEIGHT = 22;
		private static final int SETTINGS_HEIGHT = 16;

		private final String packName;
		private final PackName displayName;
		private int settingsX, settingsY, settingsWidth;
		private final ShaderPackSelectionList list;
		private final int index;

		public ShaderPackEntry(int index, ShaderPackSelectionList list, String packName, PackName displayName) {
			this.packName = packName;
			this.displayName = displayName;
			this.list = list;
			this.index = index;
		}

		public boolean isApplied() {
			return list.getApplied() == this;
		}

		public boolean isSelected() {
			return list.getSelected() == this;
		}

		public String getPackName() {
			return packName;
		}

		private boolean hasSettingsButton() {
			return this.isSelected() && list.getTopButtonRow().shadersEnabled;
		}

		private boolean isOverSettingsButton(double mouseX, double mouseY) {
			return this.hasSettingsButton() && mouseX >= settingsX && mouseX < settingsX + settingsWidth
					&& mouseY >= settingsY && mouseY < settingsY + SETTINGS_HEIGHT;
		}

		@Override
		public void render(PoseStack poseStack, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
			Font font = Minecraft.getInstance().font;
			boolean shadersEnabled = list.getTopButtonRow().shadersEnabled;
			int right = x + entryWidth;
			int textY = y + 7;

			Theme.rect(poseStack, x, y, right, y + ROW_HEIGHT, Theme.PANEL);

			if (this.isSelected() && shadersEnabled) {
				Theme.highlight(poseStack, x, y, right, y + ROW_HEIGHT, Theme.SHADERS, true);
			} else if (hovered) {
				Theme.highlight(poseStack, x, y, right, y + ROW_HEIGHT, Theme.SHADERS, false);
			}

			int end = right - 6;

			if (this.hasSettingsButton()) {
				this.settingsWidth = font.width(SETTINGS_LABEL) + 10;
				this.settingsX = right - 3 - this.settingsWidth;
				this.settingsY = y + (ROW_HEIGHT - SETTINGS_HEIGHT) / 2;
				Theme.drawButton(poseStack, settingsX, settingsY, settingsWidth, SETTINGS_HEIGHT, 0, true, this.isOverSettingsButton(mouseX, mouseY));
				font.drawShadow(poseStack, SETTINGS_LABEL, settingsX + 5, textY, 0xFFFFFF);
				end = settingsX - 6;
			}

			if (this.isApplied() && shadersEnabled) {
				end -= font.width(IN_USE_LABEL);
				font.drawShadow(poseStack, IN_USE_LABEL, end, textY, 0xFFFFFF);
				end -= 6;
			}

			int textX = x + 9;
			String name = Theme.trim(displayName.getName(), end - textX);
			font.drawShadow(poseStack, name, textX, textY, shadersEnabled || hovered ? Theme.TEXT : Theme.TEXT_DIM);
			textX += font.width(name) + 5;

			if (textX + font.width(displayName.getVersion()) <= end) {
				font.drawShadow(poseStack, displayName.getVersion(), textX, textY, this.isSelected() && shadersEnabled ? 0xFFE6E6F0 : Theme.TEXT_DIM);
			}
		}

		@Override
		public boolean mouseClicked(double mouseX, double mouseY, int button) {
			// Only do anything on left-click
			if (button != 0) {
				return false;
			}

			if (this.isOverSettingsButton(mouseX, mouseY)) {
				GuiUtil.playButtonClickSound();
				this.list.screen.openPackSettings();
				return true;
			}

			boolean didAnything = false;

			// UX: If shaders are disabled, then clicking a shader in the list will also
			//     enable shaders on apply. Previously, it was not possible to select
			//     a pack when shaders were disabled, but this was a source of confusion
			//     - people did not realize that they needed to enable shaders before
			//     selecting a shader pack.
			if (!list.getTopButtonRow().shadersEnabled) {
				list.getTopButtonRow().setShadersEnabled(true);
				didAnything = true;
			}

			if (!this.isSelected()) {
				this.list.select(this.index);
				didAnything = true;
			}

			return didAnything;
		}
	}

	public static class LabelEntry extends BaseEntry {
		private final Component label;

		public LabelEntry(Component label) {
			this.label = label;
		}

		@Override
		public void render(PoseStack poseStack, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
			Font font = Minecraft.getInstance().font;
			font.drawShadow(poseStack, label, x + (entryWidth - font.width(label)) / 2, y + 6, 0xC2C2C2);
		}
	}

	/** Turns shaders on and off. */
	public static class TopButtonRowEntry extends BaseEntry {
		private static final Component REFRESH_SHADER_PACKS_LABEL = new TranslatableComponent("options.iris.refreshShaderPacks");
		private static final Component NONE_PRESENT_LABEL = new TranslatableComponent("options.iris.shaders.nonePresent").withStyle(ChatFormatting.GRAY);
		private static final Component SHADERS_LABEL = new TranslatableComponent("options.iris.shaders");
		private static final int ROW_HEIGHT = 20;
		private static final int REFRESH_BUTTON_WIDTH = 18;

		private final ShaderPackSelectionList list;
		private final AnimatedValue position = new AnimatedValue(Theme.SWITCH_TIME);
		private int refreshX;

		public boolean allowEnableShadersButton = true;
		public boolean shadersEnabled;

		public TopButtonRowEntry(ShaderPackSelectionList list, boolean shadersEnabled) {
			this.list = list;
			this.shadersEnabled = shadersEnabled;
		}

		public void setShadersEnabled(boolean shadersEnabled) {
			this.shadersEnabled = shadersEnabled;
		}

		@Override
		public void render(PoseStack poseStack, int index, int y, int x, int entryWidth, int entryHeight, int mouseX, int mouseY, boolean hovered, float tickDelta) {
			Font font = Minecraft.getInstance().font;
			int right = x + entryWidth - REFRESH_BUTTON_WIDTH - 2;
			this.refreshX = right + 2;
			boolean overRefresh = hovered && mouseX >= refreshX;

			GuiUtil.drawButton(poseStack, x, y, right - x, ROW_HEIGHT, hovered && !overRefresh && allowEnableShadersButton, false);
			font.drawShadow(poseStack, allowEnableShadersButton ? SHADERS_LABEL : NONE_PRESENT_LABEL, x + 9, y + 6, 0xFFFFFF);
			Theme.drawSwitch(poseStack, right - 6 - Theme.SWITCH_WIDTH, y + 5,
					this.position.follow(this.shadersEnabled ? 1 : 0), Theme.SHADERS, allowEnableShadersButton);

			GuiUtil.drawButton(poseStack, refreshX, y, REFRESH_BUTTON_WIDTH, ROW_HEIGHT, overRefresh, false);
			GuiUtil.bindIrisWidgetsTexture();
			GuiUtil.Icon.REFRESH.draw(poseStack, refreshX + 4, y + 5);

			if (overRefresh) {
				ShaderPackScreen.TOP_LAYER_RENDER_QUEUE.add(() ->
						GuiUtil.drawTextPanel(font, poseStack, REFRESH_SHADER_PACKS_LABEL,
								(mouseX - 8) - font.width(REFRESH_SHADER_PACKS_LABEL), mouseY + 10));
			}
		}

		@Override
		public boolean mouseClicked(double mouseX, double mouseY, int button) {
			if (button != 0) {
				return false;
			}

			if (mouseX >= refreshX) {
				this.list.refresh();
			} else if (this.allowEnableShadersButton) {
				this.setShadersEnabled(!this.shadersEnabled);
			} else {
				return false;
			}

			GuiUtil.playButtonClickSound();

			return true;
		}
	}
}
