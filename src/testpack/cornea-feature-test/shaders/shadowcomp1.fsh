#version 120
// Reads the buffer it also writes to, which only works if the passes are flipped properly.
uniform sampler2D shadowcolor1;
varying vec2 texcoord;
/* RENDERTARGETS: 1 */
void main() {
	vec4 previous = texture2D(shadowcolor1, texcoord);
	gl_FragData[0] = vec4(previous.r, previous.g * 2.0, 1.0, 1.0);
}
