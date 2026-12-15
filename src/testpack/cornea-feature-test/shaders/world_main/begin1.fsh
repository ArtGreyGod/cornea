#version 330 core
uniform sampler2D colortex7;
in vec2 texcoord;
/* RENDERTARGETS: 8 */
out vec4 outColor0;

void main() {
	outColor0 = texture(colortex7, texcoord).bgra;
}
