#version 330 core
uniform sampler2D gtexture;
uniform sampler2D lightmap;
uniform float alphaTestRef;

in vec2 texcoord;
in vec2 lmcoord;
in vec4 color;
flat in vec2 blockInfo;

/* RENDERTARGETS: 0,4,10 */
// No locations on purpose: the number at the end of the name is the draw buffer
out vec4 outColor1;
out vec4 outColor0;
out vec4 outColor2;

void main() {
	outColor0 = texture(gtexture, texcoord) * texture(lightmap, lmcoord) * color;
	if (outColor0.a < alphaTestRef) discard;
	outColor1 = vec4(0.0, 1.0, 0.0, 1.0);
	outColor2 = vec4(blockInfo, 0.0, 1.0);
}
