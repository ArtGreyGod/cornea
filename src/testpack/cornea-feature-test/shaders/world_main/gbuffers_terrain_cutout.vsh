#version 330 core
// Core profile inputs, as documented by OptiFine for Minecraft 1.17 and newer
in vec3 vaPosition;
in vec4 vaColor;
in vec2 vaUV0;
in ivec2 vaUV2;

uniform mat4 modelViewMatrix;
uniform mat4 projectionMatrix;
uniform vec3 chunkOffset;

out vec2 texcoord;
out vec2 lmcoord;
out vec4 color;

void main() {
	gl_Position = projectionMatrix * modelViewMatrix * vec4(vaPosition + chunkOffset, 1.0);
	texcoord = vaUV0;
	lmcoord = vaUV2 / 256.0 + 1.0 / 32.0;
	color = vaColor;
}
