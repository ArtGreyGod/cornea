#version 410 compatibility
uniform sampler2D gtexture;
uniform sampler2D lightmap;
uniform int blockEntityId;
in vec2 texcoord;
in vec2 lmcoord;
in vec4 color;
in float tessellated;
/* RENDERTARGETS: 0,6 */
layout(location = 0) out vec4 outColor;
layout(location = 1) out vec4 outMark;

void main() {
	outColor = texture(gtexture, texcoord) * texture(lightmap, lmcoord) * color;
	outMark = vec4(0.0, blockEntityId == 2001, tessellated, 1.0);
}
