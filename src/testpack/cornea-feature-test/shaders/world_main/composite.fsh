#version 120
#extension GL_ARB_shader_texture_lod : enable

// The gbuffers programs mark what they did in these. This pass finds out which marks are somewhere on the screen. The
// mipmaps make sure that small ones are found, too. It only covers a corner of the screen, see shaders.properties.
/*
const int colortex4Format = RGBA16F;
const int colortex5Format = RGBA16F;
const int colortex6Format = RGBA16F;
const int colortex10Format = RGBA16F;
const vec4 colortex4ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
const vec4 colortex5ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
const vec4 colortex6ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
const vec4 colortex10ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
*/
const bool colortex4MipmapEnabled = true;
const bool colortex5MipmapEnabled = true;
const bool colortex6MipmapEnabled = true;
const bool colortex10MipmapEnabled = true;

uniform sampler2D colortex4;
uniform sampler2D colortex5;
uniform sampler2D colortex6;
uniform sampler2D colortex10;

varying vec2 texcoord;

vec4 marks(sampler2D target) {
	vec4 result = vec4(0.0);
	for (int x = 0; x < 64; x++) {
		for (int y = 0; y < 36; y++) {
			result = max(result, texture2DLod(target, (vec2(x, y) + 0.5) / vec2(64.0, 36.0), 4.0));
		}
	}
	return vec4(greaterThan(result, vec4(0.0)));
}

/* RENDERTARGETS: 12 */
void main() {
	if (texcoord.x < 0.25) gl_FragData[0] = marks(colortex4);
	else if (texcoord.x < 0.5) gl_FragData[0] = marks(colortex5);
	else if (texcoord.x < 0.75) gl_FragData[0] = marks(colortex6);
	else gl_FragData[0] = marks(colortex10);
}
