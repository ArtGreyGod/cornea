#version 130
#extension GL_ARB_texture_rectangle : enable

const bool shadowcolor1Clear = true;

uniform sampler2D colortex0;
uniform sampler2D shadowcolor1;
uniform sampler2D shadowtex0;

uniform float cfOne;
uniform vec2 cfPair;
uniform int cfBiome;

uniform sampler3D depthtex1;
uniform sampler3D cfVolume;
uniform sampler2DRect cfRect;
uniform sampler1D cfLine;

varying vec2 texcoord;

const int FAIL = 0;
const int PASS = 1;
const int UNSUPPORTED = 2;

bool near(vec3 a, vec3 b) {
	return all(lessThan(abs(a - b), vec3(0.01)));
}

// Matches the contents of the files in tex/
vec3 texel(float x, float y, float z) {
	return (vec3(x, y, z) * 16.0 + 16.0) / 255.0;
}

int check(int tile) {
	bool ok = false;

	if (tile == 0) ok = cfOne == 1.0 && cfPair == vec2(0.5, 3.0);
	if (tile == 1) ok = cfBiome == 7;
	if (tile == 2) ok = near(texture3D(depthtex1, vec3(0.625, 0.375, 0.875)).rgb, texel(2.0, 1.0, 3.0));
	if (tile == 3) ok = near(texture3D(cfVolume, vec3(0.875, 0.125, 0.375)).rgb, texel(3.0, 0.0, 1.0));
	if (tile == 4) ok = near(texture2DRect(cfRect, vec2(1.5, 2.5)).rgb, texel(1.0, 2.0, 0.0));
	if (tile == 5) ok = near(texture1D(cfLine, 0.625).rgb, texel(2.0, 0.0, 0.0));
	// The buffer is cleared to white, so blue alone does not prove that the pass ran
	if (tile == 6) ok = texture2D(shadowcolor1, vec2(0.5)).b > 0.99 && texture2D(shadowcolor1, vec2(0.5)).r < 0.99;
	if (tile == 7) ok = near(texture2D(shadowcolor1, vec2(0.5)).rgb, vec3(0.25, 1.0, 1.0));

	return ok ? PASS : FAIL;
}

void main() {
	const int TILES = 8;
	ivec2 cell = ivec2(floor(vec2(texcoord.x * 16.0, (1.0 - texcoord.y) * 9.0)));
	int tile = cell.x + cell.y * 16;
	vec3 color = texture2D(colortex0, texcoord).rgb;

	// Keeps shadowtex0 active, so that the shadow pass runs
	color += texture2D(shadowtex0, vec2(0.5)).r * 0.0001;

	if (tile < TILES) {
		int result = check(tile);
		color = result == PASS ? vec3(0.0, 1.0, 0.0) : result == FAIL ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 0.0, 1.0);
	}

	gl_FragColor = vec4(color, 1.0);
}
