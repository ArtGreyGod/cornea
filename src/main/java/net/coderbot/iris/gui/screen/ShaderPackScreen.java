package net.coderbot.iris.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.cornea.pupil.client.gui.SodiumOptionsGUI;
import dev.cornea.pupil.client.gui.options.OptionPage;
import dev.cornea.pupil.client.gui.theme.SettingsSidebar;
import dev.cornea.pupil.client.gui.theme.Theme;
import dev.cornea.pupil.client.gui.widgets.FlatButtonWidget;
import dev.cornea.pupil.client.util.Dim2i;
import net.coderbot.iris.Iris;
import net.coderbot.iris.config.CorneaRuntimeSettings;
import net.coderbot.iris.gui.GuiUtil;
import net.coderbot.iris.gui.NavigationController;
import net.coderbot.iris.gui.element.ShaderPackOptionList;
import net.coderbot.iris.gui.element.ShaderPackSelectionList;
import net.coderbot.iris.gui.element.widget.AbstractElementWidget;
import net.coderbot.iris.gui.element.widget.CommentedElementWidget;
import net.coderbot.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.network.chat.FormattedText;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

public class ShaderPackScreen extends Screen implements HudHideable {
	/**
	 * Queue rendering to happen on top of all elements. Useful for tooltips or dialogs.
	 */
	public static final Set<Runnable> TOP_LAYER_RENDER_QUEUE = new HashSet<>();

	private static final int COMMENT_PANEL_WIDTH = 314;

	private static final int MARGIN = 6;
	private static final int TOP = 20;
	private static final int BUTTON_WIDTH = 42;

	/** The screen that is shown when the settings are closed. */
	private final Screen parent;
	/** The other tabs, or null if Pupil is turned off. */
	private final @Nullable SodiumOptionsGUI videoSettings;

	private ShaderPackSelectionList shaderPackList;

	private @Nullable ShaderPackOptionList shaderOptionList = null;
	private @Nullable NavigationController navigation = null;

	private SettingsSidebar sidebar;
	private FlatButtonWidget undoButton;
	private FlatButtonWidget applyButton;

	private Component notificationDialog = null;
	private int notificationDialogTimer = 0;

	private @Nullable AbstractElementWidget<?> hoveredElement = null;
	private Optional<Component> hoveredElementCommentTitle = Optional.empty();
	private List<FormattedText> hoveredElementCommentBody = new ArrayList<>();
	private int hoveredElementCommentTimer = 0;

	private boolean optionMenuOpen = false;
	private boolean guiHidden = false;

	public ShaderPackScreen(Screen parent) {
		super(new TranslatableComponent("options.iris.shaderPackSelection.title"));

		if (parent instanceof SodiumOptionsGUI) {
			this.videoSettings = (SodiumOptionsGUI) parent;
			this.parent = this.videoSettings.getPreviousScreen();
		} else {
			this.videoSettings = CorneaRuntimeSettings.isPupilRendererEnabled() ? new SodiumOptionsGUI(parent) : null;
			this.parent = parent;
		}

		refreshForChangedPack();
	}

	private int getContentX() {
		return SettingsSidebar.WIDTH + MARGIN;
	}

	private int getContentWidth() {
		return this.width - this.getContentX() - MARGIN;
	}

	@Override
	public void render(PoseStack poseStack, int mouseX, int mouseY, float delta) {
		if (Screen.hasControlDown() && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_KEY_D)) {
			Minecraft.getInstance().setScreen(new ConfirmScreen((option) -> {
				Iris.setDebug(option);
				Minecraft.getInstance().setScreen(this);
			}, new TextComponent("Shader debug mode toggle"),
				new TextComponent("Debug mode helps investigate problems and shows shader errors. Would you like to enable it?"),
				new TextComponent("Yes"),
				new TextComponent("No")));
		}

		if (!this.guiHidden) {
			Theme.drawBackdrop(this, poseStack);
			this.sidebar.render(poseStack, this.height, mouseX, mouseY);

			boolean notify = notificationDialog != null && notificationDialogTimer > 0;
			this.font.drawShadow(poseStack, notify ? notificationDialog : this.title, this.getContentX(), 10, notify ? 0xFFFFFF : Theme.SHADERS);

			(optionMenuOpen && this.shaderOptionList != null ? this.shaderOptionList : this.shaderPackList)
					.render(poseStack, mouseX, mouseY, delta);

			boolean hasChanges = this.hasPendingChanges();
			this.applyButton.setEnabled(hasChanges);
			this.undoButton.setVisible(hasChanges);
		}

		for (GuiEventListener child : this.children) {
			if (child instanceof FlatButtonWidget) {
				((FlatButtonWidget) child).render(poseStack, mouseX, mouseY, delta);
			}
		}

		if (!this.guiHidden && this.isDisplayingComment()) {
			this.renderComment(poseStack, mouseY);
		}

		// Render everything queued to render last
		for (Runnable render : TOP_LAYER_RENDER_QUEUE) {
			render.run();
		}
		TOP_LAYER_RENDER_QUEUE.clear();
	}

	private void renderComment(PoseStack poseStack, int mouseY) {
		int panelHeight = 20 + this.hoveredElementCommentBody.size() * 10;
		int panelWidth = Math.min(COMMENT_PANEL_WIDTH, this.getContentWidth());
		int x = this.getContentX() + (this.getContentWidth() - panelWidth) / 2;
		// Not on top of the option that it's about
		int y = mouseY > this.height / 2 ? 4 : this.height - panelHeight - 4;

		GuiUtil.drawPanel(poseStack, x, y, panelWidth, panelHeight);
		this.font.drawShadow(poseStack, this.hoveredElementCommentTitle.orElse(TextComponent.EMPTY), x + 6, y + 5, 0xFFFFFF);
		for (int i = 0; i < this.hoveredElementCommentBody.size(); i++) {
			this.font.drawShadow(poseStack, this.hoveredElementCommentBody.get(i), x + 6, (y + 17) + (i * 10), 0xC8C8D4);
		}
	}

	@Override
	protected void init() {
		super.init();

		// Keep what was chosen if the window is resized
		String selectedPack = null;
		boolean shadersEnabled = Iris.getIrisConfig().areShadersEnabled();

		if (this.shaderPackList != null) {
			shadersEnabled = this.shaderPackList.getTopButtonRow().shadersEnabled;

			if (this.shaderPackList.getSelected() instanceof ShaderPackSelectionList.ShaderPackEntry) {
				selectedPack = ((ShaderPackSelectionList.ShaderPackEntry) this.shaderPackList.getSelected()).getPackName();
			}
		}

		this.children.clear();

		int x = this.getContentX();
		int right = this.width - MARGIN;
		int bottom = this.height - 32;
		int buttonY = this.height - 26;

		this.shaderPackList = new ShaderPackSelectionList(this, this.minecraft, right - x, this.height, TOP, bottom, x, right);
		this.shaderPackList.getTopButtonRow().setShadersEnabled(shadersEnabled);

		if (selectedPack != null) {
			this.shaderPackList.select(selectedPack);
		}

		if (Iris.getCurrentPack().isPresent() && this.navigation != null) {
			ShaderPack currentPack = Iris.getCurrentPack().get();

			this.shaderOptionList = new ShaderPackOptionList(this, this.navigation, currentPack, this.minecraft, right - x, this.height, TOP, bottom, x, right);
			this.navigation.setActiveOptionList(this.shaderOptionList);

			this.shaderOptionList.rebuild();
		} else {
			optionMenuOpen = false;
			this.shaderOptionList = null;
		}

		this.sidebar = this.createSidebar();

		boolean inWorld = this.minecraft.level != null;

		if (this.guiHidden) {
			this.children.add(new FlatButtonWidget(new Dim2i(MARGIN, buttonY, SettingsSidebar.WIDTH - 2 * MARGIN, 20),
				I18n.get("options.iris.gui.show"), 0, () -> this.setGuiHidden(false)));
		} else {
			this.children.add(optionMenuOpen ? this.shaderOptionList : this.shaderPackList);

			if (inWorld) {
				this.children.add(new FlatButtonWidget(new Dim2i(MARGIN, buttonY, SettingsSidebar.WIDTH - 2 * MARGIN, 20),
					I18n.get("options.iris.gui.hide"), 0, () -> this.setGuiHidden(true)));
			}

			this.children.add(new FlatButtonWidget(new Dim2i(x, buttonY, 72, 20),
				I18n.get(optionMenuOpen ? "options.iris.packList" : "options.iris.packFolder"), 0,
				optionMenuOpen ? this::openPackList : this::openShaderPackFolder));

			this.children.add(new FlatButtonWidget(new Dim2i(right - BUTTON_WIDTH, buttonY, BUTTON_WIDTH, 20),
				CommonComponents.GUI_DONE.getString(), Theme.SHADERS, this::onClose));
			this.applyButton = new FlatButtonWidget(new Dim2i(right - 2 * BUTTON_WIDTH - 4, buttonY, BUTTON_WIDTH, 20),
				I18n.get("options.iris.apply"), 0, this::applyChanges);
			this.undoButton = new FlatButtonWidget(new Dim2i(right - 3 * BUTTON_WIDTH - 8, buttonY, BUTTON_WIDTH, 20),
				I18n.get("options.iris.undo"), 0, this::undoChanges);
			this.children.add(this.applyButton);
			this.children.add(this.undoButton);
		}

		// NB: Don't let comment remain when exiting options screen
		// https://github.com/IrisShaders/Iris/issues/1494
		this.hoveredElement = null;
		this.hoveredElementCommentTimer = 0;
	}

	private SettingsSidebar createSidebar() {
		SettingsSidebar sidebar = new SettingsSidebar();

		if (this.videoSettings == null) {
			sidebar.addTab(this.title.getString(), Theme.SHADERS, true, this::openPackList);
			return sidebar;
		}

		for (OptionPage page : this.videoSettings.getPages()) {
			// The page without options is the one for shader packs.
			boolean shaderPacks = page.getOptions().isEmpty();
			sidebar.addTab(page.getName(), page.getAccent(), shaderPacks, shaderPacks ? this::openPackList : () -> this.openVideoSettings(page));
		}

		return sidebar;
	}

	private void openVideoSettings(OptionPage page) {
		this.applyChanges();

		// Unless a message about the changes is shown.
		if (this.minecraft.screen == this) {
			SodiumOptionsGUI screen = this.videoSettings;
			int index = screen.getPages().indexOf(page);

			// Some options depend on whether shaders are on, so get new ones unless that would lose changes.
			if (!screen.hasPendingChanges()) {
				screen = new SodiumOptionsGUI(this.parent);
			}

			screen.setPage(screen.getPages().get(index));
			this.minecraft.setScreen(screen);
		}
	}

	private void openPackList() {
		this.optionMenuOpen = false;
		this.init();
	}

	/** Opens the settings of the selected pack. It has to be loaded for that, so this applies the selection. */
	public void openPackSettings() {
		this.optionMenuOpen = true;
		this.applyChanges();
		this.init();
	}

	private void setGuiHidden(boolean hidden) {
		this.guiHidden = hidden;
		this.init();
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!this.guiHidden && this.sidebar.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}

		return super.mouseClicked(mouseX, mouseY, button);
	}

	public void refreshForChangedPack() {
		if (Iris.getCurrentPack().isPresent()) {
			ShaderPack currentPack = Iris.getCurrentPack().get();

			this.navigation = new NavigationController(currentPack.getMenuContainer());

			if (this.shaderOptionList != null) {
				this.shaderOptionList.applyShaderPack(currentPack);
				this.shaderOptionList.rebuild();
			}
		} else {
			this.navigation = null;
		}
	}

	@Override
	public void tick() {
		super.tick();

		if (this.notificationDialogTimer > 0) {
			this.notificationDialogTimer--;
		}

		if (this.hoveredElement != null) {
			this.hoveredElementCommentTimer++;
		} else {
			this.hoveredElementCommentTimer = 0;
		}
	}

	@Override
	public boolean keyPressed(int key, int j, int k) {
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			if (this.guiHidden) {
				this.guiHidden = false;
				this.init();

				return true;
			} else if (this.navigation != null && this.navigation.hasHistory()) {
				this.navigation.back();

				return true;
			} else if (this.optionMenuOpen) {
				this.optionMenuOpen = false;
				this.init();

				return true;
			}
		}

		return this.guiHidden || super.keyPressed(key, j, k);
	}

	@Override
	public void onFilesDrop(List<Path> paths) {
		if (this.optionMenuOpen) {
			onOptionMenuFilesDrop(paths);
		} else {
			onPackListFilesDrop(paths);
		}
	}

	public void onPackListFilesDrop(List<Path> paths) {
		List<Path> packs = paths.stream().filter(Iris::isValidShaderpack).collect(Collectors.toList());

		for (Path pack : packs) {
			String fileName = pack.getFileName().toString();

			try {
				Iris.getShaderpacksDirectoryManager().copyPackIntoDirectory(fileName, pack);
			} catch (FileAlreadyExistsException e) {
				this.notificationDialog = new TranslatableComponent(
						"options.iris.shaderPackSelection.copyErrorAlreadyExists",
						fileName
				).withStyle(ChatFormatting.ITALIC, ChatFormatting.RED);

				this.notificationDialogTimer = 100;
				this.shaderPackList.refresh();

				return;
			} catch (IOException e) {
				Iris.logger.warn("Error copying dragged shader pack", e);

				this.notificationDialog = new TranslatableComponent(
						"options.iris.shaderPackSelection.copyError",
						fileName
				).withStyle(ChatFormatting.ITALIC, ChatFormatting.RED);

				this.notificationDialogTimer = 100;
				this.shaderPackList.refresh();

				return;
			}
		}

		// After copying the relevant files over to the folder, make sure to refresh the shader pack list.
		this.shaderPackList.refresh();

		if (packs.size() == 0) {
			// If zero packs were added, then notify the user that the files that they added weren't actually shader
			// packs.

			if (paths.size() == 1) {
				// If a single pack could not be added, provide a message with that pack in the file name
				String fileName = paths.get(0).getFileName().toString();

				this.notificationDialog = new TranslatableComponent(
					"options.iris.shaderPackSelection.failedAddSingle",
					fileName
				).withStyle(ChatFormatting.ITALIC, ChatFormatting.RED);
			} else {
				// Otherwise, show a generic message.

				this.notificationDialog = new TranslatableComponent(
					"options.iris.shaderPackSelection.failedAdd"
				).withStyle(ChatFormatting.ITALIC, ChatFormatting.RED);
			}

		} else if (packs.size() == 1) {
			// In most cases, users will drag a single pack into the selection menu. So, let's special case it.
			String packName = packs.get(0).getFileName().toString();

			this.notificationDialog = new TranslatableComponent(
					"options.iris.shaderPackSelection.addedPack",
					packName
			).withStyle(ChatFormatting.ITALIC, ChatFormatting.YELLOW);

			// Select the pack that the user just added, since if a user just dragged a pack in, they'll probably want
			// to actually use that pack afterwards.
			this.shaderPackList.select(packName);
		} else {
			// We also support multiple packs being dragged and dropped at a time. Just show a generic success message
			// in that case.
			this.notificationDialog = new TranslatableComponent(
					"options.iris.shaderPackSelection.addedPacks",
					packs.size()
			).withStyle(ChatFormatting.ITALIC, ChatFormatting.YELLOW);
		}

		// Show the relevant message for 5 seconds (100 ticks)
		this.notificationDialogTimer = 100;
	}

	public void displayNotification(Component component) {
		this.notificationDialog = component;
		this.notificationDialogTimer = 100;
	}

	public void onOptionMenuFilesDrop(List<Path> paths) {
		// If more than one option file has been dragged, display an error
		// as only one option file should be imported at a time
		if (paths.size() != 1) {
			this.notificationDialog = new TranslatableComponent(
					"options.iris.shaderPackOptions.tooManyFiles"
			).withStyle(ChatFormatting.ITALIC, ChatFormatting.RED);
			this.notificationDialogTimer = 100; // 5 seconds (100 ticks)

			return;
		}

		this.importPackOptions(paths.get(0));
	}

	public void importPackOptions(Path settingFile) {
		try (InputStream in = Files.newInputStream(settingFile)) {
			Properties properties = new Properties();
			properties.load(in);

			Iris.queueShaderPackOptionsFromProperties(properties);

			this.notificationDialog = new TranslatableComponent(
					"options.iris.shaderPackOptions.importedSettings",
					settingFile.getFileName().toString()
			).withStyle(ChatFormatting.ITALIC, ChatFormatting.YELLOW);
			this.notificationDialogTimer = 100; // 5 seconds (100 ticks)

			if (this.navigation != null) {
				this.navigation.refresh();
			}
		} catch (Exception e) {
			// If the file could not be properly parsed or loaded,
			// log the error and display a message to the user
			Iris.logger.error("Error importing shader settings file \""+ settingFile.toString() +"\"", e);

			this.notificationDialog = new TranslatableComponent(
					"options.iris.shaderPackOptions.failedImport",
					settingFile.getFileName().toString()
			).withStyle(ChatFormatting.ITALIC, ChatFormatting.RED);
			this.notificationDialogTimer = 100; // 5 seconds (100 ticks)
		}
	}

	/** Saves the changes, too. */
	@Override
	public void onClose() {
		applyChanges();

		if (this.videoSettings != null && this.videoSettings.hasPendingChanges()) {
			this.videoSettings.applyChanges();
		}

		// Unless a message about the changes is shown. Afterwards the player is back here.
		if (this.minecraft.screen == this) {
			this.minecraft.setScreen(parent);
		}
	}

	private boolean hasPendingChanges() {
		ShaderPackSelectionList.BaseEntry selected = this.shaderPackList.getSelected();

		return !Iris.getShaderPackOptionQueue().isEmpty()
				|| this.shaderPackList.getTopButtonRow().shadersEnabled != Iris.getIrisConfig().areShadersEnabled()
				|| selected instanceof ShaderPackSelectionList.ShaderPackEntry && !((ShaderPackSelectionList.ShaderPackEntry) selected).isApplied();
	}

	private void undoChanges() {
		Iris.clearShaderPackOptionQueue();
		this.shaderPackList.getTopButtonRow().setShadersEnabled(Iris.getIrisConfig().areShadersEnabled());
		this.shaderPackList.setSelected(this.shaderPackList.getApplied());

		if (this.navigation != null) {
			this.navigation.refresh();
		}
	}

	public void applyChanges() {
		ShaderPackSelectionList.BaseEntry base = this.shaderPackList.getSelected();

		if (!(base instanceof ShaderPackSelectionList.ShaderPackEntry)) {
			return;
		}

		ShaderPackSelectionList.ShaderPackEntry entry = (ShaderPackSelectionList.ShaderPackEntry)base;
		this.shaderPackList.setApplied(entry);

		String name = entry.getPackName();

		// If the pack is being changed, clear pending options from the previous pack to
		// avoid possible undefined behavior from applying one pack's options to another pack
		if (!name.equals(Iris.getCurrentPackName())) {
			Iris.clearShaderPackOptionQueue();
		}

		boolean enabled = this.shaderPackList.getTopButtonRow().shadersEnabled;

		String previousPackName = Iris.getIrisConfig().getShaderPackName().orElse(null);
		boolean previousShadersEnabled = Iris.getIrisConfig().areShadersEnabled();

		boolean reloaded = false;

		// Only reload if the pack would be different from before, or shaders were toggled, or options were changed, or if we're about to reset options.
		if (!name.equals(previousPackName) || enabled != previousShadersEnabled || !Iris.getShaderPackOptionQueue().isEmpty() || Iris.shouldResetShaderPackOptionsOnNextReload()) {
			Iris.getIrisConfig().setShaderPackName(name);
			IrisApi.getInstance().getConfig().setShadersEnabledAndApply(enabled);
			reloaded = true;
		}

		refreshForChangedPack();

		if (reloaded) {
			Iris.takeLoadProblem().ifPresent(problem -> this.minecraft.setScreen(problem.createScreen(this)));
		}
	}

	private void openShaderPackFolder() {
		CompletableFuture.runAsync(() -> {
			Util.getPlatform().openUri(Iris.getShaderpacksDirectoryManager().getDirectoryUri());
		});
	}

	// Let the screen know if an element is hovered or not, allowing for accurately updating which element is hovered
	public void setElementHoveredStatus(AbstractElementWidget<?> widget, boolean hovered) {
		if (hovered && widget != this.hoveredElement) {
			this.hoveredElement = widget;

			if (widget instanceof CommentedElementWidget) {
				this.hoveredElementCommentTitle = ((CommentedElementWidget<?>) widget).getCommentTitle();

				Optional<Component> commentBody = ((CommentedElementWidget<?>) widget).getCommentBody();
				if (!commentBody.isPresent()) {
					this.hoveredElementCommentBody.clear();
				} else {
					String rawCommentBody = commentBody.get().getString();

					// Strip any trailing "."s
					if (rawCommentBody.endsWith(".")) {
						rawCommentBody = rawCommentBody.substring(0, rawCommentBody.length() - 1);
					}
					// Split comment body into lines by separator ". "
					List<MutableComponent> splitByPeriods = Arrays.stream(rawCommentBody.split("\\. [ ]*")).map(TextComponent::new).collect(Collectors.toList());
					// Line wrap
					this.hoveredElementCommentBody = new ArrayList<>();
					for (MutableComponent text : splitByPeriods) {
						this.hoveredElementCommentBody.addAll(this.font.split(text, Math.min(COMMENT_PANEL_WIDTH, this.getContentWidth()) - 12));
					}
				}
			} else {
				this.hoveredElementCommentTitle = Optional.empty();
				this.hoveredElementCommentBody.clear();
			}

			this.hoveredElementCommentTimer = 0;
		} else if (!hovered && widget == this.hoveredElement) {
			this.hoveredElement = null;
			this.hoveredElementCommentTitle = Optional.empty();
			this.hoveredElementCommentBody.clear();
			this.hoveredElementCommentTimer = 0;
		}
	}

	public boolean isDisplayingComment() {
		return this.hoveredElementCommentTimer > 20 &&
				this.hoveredElementCommentTitle.isPresent() &&
				!this.hoveredElementCommentBody.isEmpty();
	}
}
