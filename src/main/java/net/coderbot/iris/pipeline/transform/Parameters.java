package net.coderbot.iris.pipeline.transform;

import io.github.douira.glsl_transformer.job_parameter.JobParameters;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.coderbot.iris.gl.blending.AlphaTestOverride;
import net.coderbot.iris.gl.texture.TextureType;
import net.coderbot.iris.helpers.Tri;
import net.coderbot.iris.shaderpack.texture.TextureStage;
import java.util.Objects;

class Parameters extends JobParameters {
	public final Patch patch;
	public PatchShaderType type;

	/** The stage that custom textures are looked up for. */
	public final TextureStage stage;
	/** Maps samplers with a particular type to the names of the custom textures that replace them. */
	public final Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap;
	/** Explicit pack alpha-test override, or null to follow vanilla/dynamic state when allowed. */
	public final AlphaTestOverride alphaTestOverride;
	/** Whether dynamic fixed-function alpha testing should be emitted when no explicit override exists. */
	public final boolean allowDynamicAlphaTest;

	public Parameters(Patch patch, TextureStage stage, Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap) {
		this(patch, stage, textureMap, null, true);
	}

	public Parameters(Patch patch, TextureStage stage, Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> textureMap,
					  AlphaTestOverride alphaTestOverride, boolean allowDynamicAlphaTest) {
		this.patch = patch;
		this.stage = stage;
		this.textureMap = textureMap;
		this.alphaTestOverride = alphaTestOverride;
		this.allowDynamicAlphaTest = allowDynamicAlphaTest;
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = 1;
		result = prime * result + ((patch == null) ? 0 : patch.hashCode());
		result = prime * result + ((type == null) ? 0 : type.hashCode());
		result = prime * result + stage.hashCode();
		result = prime * result + textureMap.hashCode();
		result = prime * result + Objects.hashCode(alphaTestOverride);
		result = prime * result + (allowDynamicAlphaTest ? 1231 : 1237);
		return result;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null)
			return false;
		if (getClass() != obj.getClass())
			return false;
		Parameters other = (Parameters) obj;
		if (patch != other.patch)
			return false;
		if (type != other.type)
			return false;
		if (stage != other.stage || !textureMap.equals(other.textureMap))
			return false;
		if (allowDynamicAlphaTest != other.allowDynamicAlphaTest || !Objects.equals(alphaTestOverride, other.alphaTestOverride))
			return false;
		return true;
	}
}
