#version 120
uniform sampler2D texture;
uniform sampler2D lightmap;
uniform int blockEntityId;
varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 color;
/* RENDERTARGETS: 0,6 */
void main() {
	gl_FragData[0] = texture2D(texture, texcoord) * texture2D(lightmap, lmcoord) * color;
	gl_FragData[1] = vec4(0.0, blockEntityId == 2001, 0.0, 1.0);
}
