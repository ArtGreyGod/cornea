/*
 * Part of Cornea, based on Iris by IrisShaders. Licensed under the GNU Lesser General Public License v3.0.
 */
package net.coderbot.iris.gui;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns the file name of a shader pack, such as {@code BSL_v10.1.3.zip}, into something nicer to read. */
public class PackName {
	private static final Pattern VERSION = Pattern.compile("(.+?)[ _-]+([vVrR]?\\.?\\d[\\w.+-]*)");
	private static final Pattern WORDS = Pattern.compile("(?<=\\p{Ll}{3})(?=\\p{Lu}\\p{Ll}{3})");

	private final String name;
	private final String version;

	private PackName(String name, String version) {
		this.name = name;
		this.version = version;
	}

	/** Without any changes. */
	public static PackName of(String name) {
		return new PackName(name, "");
	}

	public static PackName parse(String fileName) {
		String name = fileName.toLowerCase(Locale.ROOT).endsWith(".zip") ? fileName.substring(0, fileName.length() - 4) : fileName;
		String version = "";
		Matcher matcher = VERSION.matcher(name);

		if (matcher.matches()) {
			name = matcher.group(1);
			version = matcher.group(2);
		}

		if (name.matches(".*[ _-].*")) {
			name = name.replaceAll("[ _-]+", " ").trim();
		} else {
			// "ComplementaryReimagined", but not "MakeUp"
			name = WORDS.matcher(name).replaceAll(" ");
		}

		return name.isEmpty() ? of(fileName) : new PackName(name, version);
	}

	public String getName() {
		return name;
	}

	/** Empty if the file name doesn't end with a version. */
	public String getVersion() {
		return version;
	}

	@Override
	public String toString() {
		return version.isEmpty() ? name : name + " " + version;
	}
}
