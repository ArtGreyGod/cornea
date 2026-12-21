package net.coderbot.iris.shaderpack.include;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import net.coderbot.iris.shaderpack.transform.line.LineTransform;

import java.util.Objects;

public class FileNode {
	private final AbsolutePackPath path;
	private final ImmutableList<String> lines;
	private final ImmutableMap<Integer, AbsolutePackPath> includes;

	// NB: The caller is responsible for ensuring that the includes map
	//     is in sync with the lines list.
	private FileNode(AbsolutePackPath path, ImmutableList<String> lines,
					 ImmutableMap<Integer, AbsolutePackPath> includes) {
		this.path = path;
		this.lines = lines;
		this.includes = includes;
	}

	public FileNode(AbsolutePackPath path, ImmutableList<String> lines) {
		this.path = path;
		this.lines = lines;

		AbsolutePackPath currentDirectory = path.parent().orElseThrow(
				() -> new IllegalArgumentException("Not a valid shader file name: " + path));

		this.includes = findIncludes(currentDirectory, lines);
	}

	public AbsolutePackPath getPath() {
		return path;
	}

	public ImmutableList<String> getLines() {
		return lines;
	}

	public ImmutableMap<Integer, AbsolutePackPath> getIncludes() {
		return includes;
	}

	public FileNode map(LineTransform transform) {
		ImmutableList.Builder<String> newLines = ImmutableList.builder();
		int index = 0;

		for (String line : lines) {
			String transformedLine = transform.transform(index, line);

			if (includes.containsKey(index)) {
				if (!Objects.equals(line, transformedLine)) {
					throw new IllegalStateException("Attempted to modify an #include line in LineTransform.");
				}
			}

			newLines.add(transformedLine);
			index += 1;
		}

		return new FileNode(path, newLines.build(), includes);
	}

	private static ImmutableMap<Integer, AbsolutePackPath> findIncludes(AbsolutePackPath currentDirectory,
																		ImmutableList<String> lines) {
		ImmutableMap.Builder<Integer, AbsolutePackPath> foundIncludes = ImmutableMap.builder();

		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i).trim();

			if (!line.startsWith("#include") || line.length() == 8 ||
					(line.charAt(8) != '"' && !Character.isWhitespace(line.charAt(8)))) {
				continue;
			}

			String target = line.substring(8).trim();
			if (target.isEmpty()) {
				continue;
			}
			if (target.startsWith("\"")) {
				int closingQuote = target.indexOf('"', 1);
				if (closingQuote <= 1) {
					continue;
				}
				String trailing = target.substring(closingQuote + 1);
				if (!isCommentOrWhitespaceOnly(trailing)) {
					continue;
				}
				target = target.substring(1, closingQuote);
			} else if (target.indexOf('"') >= 0 || target.chars().anyMatch(Character::isWhitespace)) {
				continue;
			}

			foundIncludes.put(i, currentDirectory.resolve(target));
		}

		return foundIncludes.build();
	}

	private static boolean isCommentOrWhitespaceOnly(String text) {
		int len = text.length();
		int i = 0;
		while (i < len) {
			char c = text.charAt(i);
			if (Character.isWhitespace(c)) {
				i++;
			} else if (c == '/' && i + 1 < len && text.charAt(i + 1) == '/') {
				return true;
			} else if (c == '/' && i + 1 < len && text.charAt(i + 1) == '*') {
				int close = text.indexOf("*/", i + 2);
				if (close < 0) {
					return false;
				}
				i = close + 2;
			} else {
				return false;
			}
		}
		return true;
	}
}
