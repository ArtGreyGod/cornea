package net.coderbot.iris.pipeline.transform;

import net.coderbot.iris.gbuffer_overrides.matching.InputAvailability;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.coderbot.iris.gl.blending.AlphaTestOverride;
import net.coderbot.iris.gl.texture.TextureType;
import net.coderbot.iris.helpers.Tri;
import net.coderbot.iris.shaderpack.texture.TextureStage;

class AttributeParameters extends Parameters {
	public final boolean hasGeometry;
	public final boolean hasTessellation;
	public final InputAvailability inputs;

	public AttributeParameters(Patch patch, boolean hasGeometry, boolean hasTessellation, InputAvailability inputs,
							   Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap,
							   AlphaTestOverride alphaTestOverride, boolean allowDynamicAlphaTest) {
		super(patch, TextureStage.GBUFFERS_AND_SHADOW, textureMap, alphaTestOverride, allowDynamicAlphaTest);
		this.hasGeometry = hasGeometry;
		this.hasTessellation = hasTessellation;
		this.inputs = inputs;
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = super.hashCode();
		result = prime * result + (hasGeometry ? 1231 : 1237);
		result = prime * result + (hasTessellation ? 1231 : 1237);
		result = prime * result + ((inputs == null) ? 0 : inputs.hashCode());
		return result;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (!super.equals(obj))
			return false;
		if (getClass() != obj.getClass())
			return false;
		AttributeParameters other = (AttributeParameters) obj;
		if (hasGeometry != other.hasGeometry || hasTessellation != other.hasTessellation)
			return false;
		if (inputs == null) {
			if (other.inputs != null)
				return false;
		} else if (!inputs.equals(other.inputs))
			return false;
		return true;
	}
}
