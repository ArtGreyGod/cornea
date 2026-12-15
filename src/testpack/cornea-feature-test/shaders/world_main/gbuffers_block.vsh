#version 410 compatibility
out vec2 vTexcoord;
out vec2 vLmcoord;
out vec4 vColor;

void main() {
	gl_Position = ftransform();
	vTexcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).st;
	vLmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).st;
	vColor = gl_Color;
}
