package net.coderbot.iris.gl.blending;

public class AlphaTest {
	private final AlphaTestFunction function;
	private final float reference;
	// WARNING: adding new fields requires updating hashCode and equals methods!

	public AlphaTest(AlphaTestFunction function, float reference) {
		this.function = function;
		this.reference = reference;
	}

	public AlphaTestFunction getFunction() {
		return function;
	}

	public float getReference() {
		return reference;
	}
}
