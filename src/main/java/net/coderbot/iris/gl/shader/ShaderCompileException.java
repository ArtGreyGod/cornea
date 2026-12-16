/*
 * Part of Cornea, based on Iris by IrisShaders. Licensed under the GNU Lesser General Public License v3.0.
 */
package net.coderbot.iris.gl.shader;

/** A shader of a pack didn't compile or link. */
public class ShaderCompileException extends RuntimeException {
	private final String name;
	private final String log;

	public ShaderCompileException(String name, String log) {
		super("Shader compilation failed for " + name + ": " + log);

		this.name = name;
		this.log = log;
	}

	/** The file name of the program, for example {@code gbuffers_basic.fsh}. */
	public String getName() {
		return name;
	}

	public String getLog() {
		return log;
	}
}
