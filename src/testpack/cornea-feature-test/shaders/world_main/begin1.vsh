#version 330 core
in vec3 vaPosition;
in vec2 vaUV0;
uniform mat4 modelViewMatrix;
uniform mat4 projectionMatrix;
out vec2 texcoord;

void main() {
	gl_Position = projectionMatrix * modelViewMatrix * vec4(vaPosition, 1.0);
	texcoord = vaUV0;
}
