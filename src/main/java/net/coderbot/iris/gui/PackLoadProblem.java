/*
 * Part of Cornea, based on Iris by IrisShaders. Licensed under the GNU Lesser General Public License v3.0.
 */
package net.coderbot.iris.gui;

import com.google.common.base.Throwables;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.shader.ShaderCompileException;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import org.apache.commons.lang3.SystemUtils;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** Tells the player why a pack, or some of its settings, couldn't be used. */
public class PackLoadProblem {
	/** What the compiler complains about if a shader wants to write to images or buffers. */
	private static final Pattern IMAGE_OR_BUFFER = Pattern.compile("shader_image|shader_storage|\\b[iu]?image[123]D|compute_shader");

	private final Component title;
	private final String type;
	/** Looked up when it's shown, because translations aren't loaded yet when the game starts. */
	private final Supplier<Component> subject;
	private final Component reason;
	private final String details;

	/**
	 * @param type "options" or "pack"
	 * @param subject what doesn't work
	 */
	private PackLoadProblem(String type, Supplier<Component> subject, Exception error) {
		Throwable cause = Throwables.getRootCause(error);
		ShaderCompileException compileError = cause instanceof ShaderCompileException ? (ShaderCompileException) cause : null;
		boolean unsupported = false;

		if (compileError == null) {
			this.reason = new TranslatableComponent("iris.load.failure.reason.other", String.valueOf(cause.getMessage()));
		} else if (!IrisRenderSystem.supportsImageLoadStore() && IMAGE_OR_BUFFER.matcher(compileError.getLog()).find()) {
			unsupported = true;
			this.reason = new TranslatableComponent(SystemUtils.IS_OS_MAC ? "iris.load.failure.reason.macos" : "iris.load.failure.reason.gpu");
		} else {
			this.reason = new TranslatableComponent("iris.load.failure.reason.shader", compileError.getName());
		}

		this.title = new TranslatableComponent(unsupported ? "iris.load.failure.title.unsupported" : "iris.load.failure.title." + type)
				.withStyle(ChatFormatting.RED);
		this.type = type;
		this.subject = subject;
		this.details = String.valueOf(cause.getMessage());
	}

	public static PackLoadProblem packFailed(String packName, Exception error) {
		return new PackLoadProblem("pack", () -> new TextComponent(packName), error);
	}

	/**
	 * @param options the settings that were left out
	 * @param values the values that they should have had; nothing if it was the default
	 */
	public static PackLoadProblem optionsFailed(List<String> options, Map<String, String> values, Exception error) {
		return new PackLoadProblem("options", () -> describeOptions(options, values), error);
	}

	private static Component describeOptions(List<String> options, Map<String, String> values) {
		MutableComponent list = new TextComponent("");

		for (String option : options) {
			if (!list.getSiblings().isEmpty()) {
				list.append(", ");
			}

			list.append(GuiUtil.translateOrDefault(new TextComponent(option), "option." + option));
			String value = values.get(option);

			if (value != null) {
				list.append(": ").append(value.equals("true") ? new TranslatableComponent("options.on")
						: value.equals("false") ? new TranslatableComponent("options.off")
						: GuiUtil.translateOrDefault(new TextComponent(value), "value." + option + "." + value));
			}
		}

		return list;
	}

	private Component getDescription(String separator) {
		return new TextComponent("").append(subject.get().copy().withStyle(ChatFormatting.YELLOW)).append(separator)
				.append(reason).append(" ").append(new TranslatableComponent("iris.load.failure.result." + type));
	}

	public Screen createScreen(Screen parent) {
		return new FeatureMissingErrorScreen(parent, title, getDescription("\n\n"));
	}

	public Component getChatMessage() {
		return new TextComponent("").append(title).append(": ").append(getDescription("\n")).append(" ")
				.append(new TranslatableComponent("iris.load.failure.copy").withStyle(style -> style
						.applyFormats(ChatFormatting.BLUE, ChatFormatting.UNDERLINE)
						.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, details))));
	}
}
