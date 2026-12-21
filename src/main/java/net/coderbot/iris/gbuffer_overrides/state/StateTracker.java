package net.coderbot.iris.gbuffer_overrides.state;

import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;

public class StateTracker {
	public static final StateTracker INSTANCE = new StateTracker();

	private static final InputAvailability[] INPUT_AVAILABILITY = new InputAvailability[8];

	static {
		for (int i = 0; i < 8; i++) {
			INPUT_AVAILABILITY[i] = new InputAvailability((i & 4) != 0, (i & 2) != 0, (i & 1) != 0);
		}
	}

	// All textures are disabled by default

	// TextureStateShard / TextureUnit.TERRAIN
	public boolean albedoSampler;
	// LightmapStateShard / TextureUnit.LIGHTMAP
	public boolean lightmapSampler;
	// OverlayStateShard / TextureUnit.OVERLAY
	public boolean overlaySampler;

	public InputAvailability getInputs() {
		int idx = (albedoSampler ? 4 : 0) | (lightmapSampler ? 2 : 0) | (overlaySampler ? 1 : 0);
		return INPUT_AVAILABILITY[idx];
	}
}
