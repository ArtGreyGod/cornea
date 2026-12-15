#version 120
uniform sampler2D texture;
uniform sampler2D lightmap;
varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 color;
/* RENDERTARGETS: 0,4 */
void main() {
	gl_FragData[0] = texture2D(texture, texcoord) * texture2D(lightmap, lmcoord) * color;
	gl_FragData[1] = vec4(1.0, 0.0, 0.0, 1.0);
}
