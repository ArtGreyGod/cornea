package net.coderbot.iris.gl.blending;

public class AlphaTestOverride {
	public static final AlphaTestOverride OFF = new AlphaTestOverride(null);

	private final AlphaTest alphaTest;

	public AlphaTestOverride(AlphaTest alphaTest) {
		this.alphaTest = alphaTest;
	}

	public AlphaTest getAlphaTest() {
		return this.alphaTest;
	}

	public void apply() {
		AlphaTestStorage.overrideAlphaTest(this.alphaTest);
	}

	public static void restore() {
		AlphaTestStorage.restoreAlphaTest();
	}

	@Override
	public int hashCode() {
		return alphaTest == null ? 0 : alphaTest.hashCode();
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) return true;
		if (!(obj instanceof AlphaTestOverride)) return false;
		AlphaTestOverride other = (AlphaTestOverride) obj;
		return alphaTest == null ? other.alphaTest == null : alphaTest.equals(other.alphaTest);
	}
}
