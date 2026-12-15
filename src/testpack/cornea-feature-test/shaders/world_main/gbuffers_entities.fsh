#version 120
uniform sampler2D texture;
uniform sampler2D lightmap;
uniform int entityId;
uniform int currentRenderedItemId;
varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 color;
/* RENDERTARGETS: 0,5,6 */
void main() {
	gl_FragData[0] = texture2D(texture, texcoord) * texture2D(lightmap, lmcoord) * color;
	gl_FragData[1] = vec4(entityId == 1001, entityId == 1002, currentRenderedItemId == 3001, 1.0);
	gl_FragData[2] = vec4(currentRenderedItemId == 3002, 0.0, 0.0, 1.0);
}
