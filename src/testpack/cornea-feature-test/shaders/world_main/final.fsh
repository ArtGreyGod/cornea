#version 130
#extension GL_ARB_texture_rectangle : enable

const bool shadowcolor1Clear = true;
const bool shadowHardwareFiltering0 = true;

// The gbuffers programs mark what they did in these. The mipmaps make sure that small marks are found, too.
/*
const int colortex4Format = RGBA16F;
const int colortex5Format = RGBA16F;
const int colortex6Format = RGBA16F;
const vec4 colortex4ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
const vec4 colortex5ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
const vec4 colortex6ClearColor = vec4(0.0, 0.0, 0.0, 0.0);
*/
const bool colortex4MipmapEnabled = true;
const bool colortex5MipmapEnabled = true;
const bool colortex6MipmapEnabled = true;

uniform sampler2D colortex0;
uniform sampler2D shadowcolor1;
uniform sampler2D shadowtex0;
uniform sampler2D colortex4;
uniform sampler2D colortex5;
uniform sampler2D colortex6;
uniform sampler2D colortex7;
uniform sampler2D colortex8;
#ifdef IRIS_FEATURE_HIGHER_SHADOWCOLOR
uniform sampler2D shadowcolor5;
#endif
#ifdef IRIS_FEATURE_SEPARATE_HARDWARE_SAMPLERS
uniform sampler2DShadow shadowtex0HW;
#endif

uniform int heightLimit;
uniform ivec3 currentDate;
uniform ivec3 currentTime;
uniform bool is_on_ground;
uniform int cfNewerBiome;
uniform int bedrockLevel;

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

vec4 marks(sampler2D target) {
	vec4 result = vec4(0.0);
	for (int x = 0; x < 64; x++) {
		for (int y = 0; y < 36; y++) {
			result = max(result, texture2DLod(target, (vec2(x, y) + 0.5) / vec2(64.0, 36.0), 4.0));
		}
	}
	return result;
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
	if (tile == 8) {
		#ifdef IS_IRIS
			ok = true;
		#endif
	}
	if (tile == 9) ok = near(texture2D(colortex7, vec2(0.5)).rgb, vec3(0.25, 0.5, 0.75));
	if (tile == 10) ok = near(texture2D(colortex8, vec2(0.5)).rgb, vec3(0.75, 0.5, 0.25));
	if (tile == 11) ok = marks(colortex4).r > 0.0;
	if (tile == 12) ok = marks(colortex4).g > 0.0;
	if (tile == 13) ok = marks(colortex4).b > 0.0;
	if (tile == 14) ok = marks(colortex5).r > 0.0 && marks(colortex5).g > 0.0;
	if (tile == 15) ok = marks(colortex6).g > 0.0;
	if (tile == 16) ok = marks(colortex5).b > 0.0;
	if (tile == 17) ok = marks(colortex6).r > 0.0;
	if (tile == 18) {
		#ifdef IRIS_FEATURE_HIGHER_SHADOWCOLOR
			ok = near(texture2D(shadowcolor5, vec2(0.5)).rgb, vec3(0.75, 0.25, 0.5));
		#endif
	}
	if (tile == 19) {
		#ifdef IRIS_FEATURE_SEPARATE_HARDWARE_SAMPLERS
			float depth = texture2D(shadowtex0, vec2(0.5)).r;
			ok = depth > 0.0 && depth < 1.0 && shadow2D(shadowtex0HW, vec3(0.5, 0.5, 0.0)).r == 1.0
				&& shadow2D(shadowtex0HW, vec3(0.5, 0.5, 1.0)).r == 0.0;
		#endif
	}
	if (tile == 20) ok = heightLimit == 256 && bedrockLevel == 0;

	if (tile == 21) ok = true; // This file is only loaded if dimension.properties works
	if (tile == 22) ok = currentDate.x > 2000 && currentDate.y >= 1 && currentDate.y <= 12 && currentTime.x < 24;
	if (tile == 23) ok = is_on_ground;
	if (tile == 24) ok = cfNewerBiome == 2;

	return ok ? PASS : FAIL;
}

void main() {
	const int TILES = 25;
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
