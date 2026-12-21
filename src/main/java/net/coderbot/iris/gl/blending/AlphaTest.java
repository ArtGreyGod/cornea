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

	@Override
	public int hashCode() {
		return 31 * (function == null ? 0 : function.hashCode()) + Float.floatToIntBits(reference);
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) return true;
		if (!(obj instanceof AlphaTest)) return false;
		AlphaTest other = (AlphaTest) obj;
		return function == other.function && Float.floatToIntBits(reference) == Float.floatToIntBits(other.reference);
	}
}
