/*
 * Part of Cornea, based on Iris by IrisShaders. Licensed under the GNU Lesser General Public License v3.0.
 */
package net.coderbot.iris.pipeline.transform;

import io.github.douira.glsl_transformer.ast.node.Identifier;
import io.github.douira.glsl_transformer.ast.node.Profile;
import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.Version;
import io.github.douira.glsl_transformer.ast.node.VersionStatement;
import io.github.douira.glsl_transformer.ast.node.basic.ASTNode;
import io.github.douira.glsl_transformer.ast.node.declaration.DeclarationMember;
import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;
import io.github.douira.glsl_transformer.ast.node.expression.Expression;
import io.github.douira.glsl_transformer.ast.node.expression.LiteralExpression;
import io.github.douira.glsl_transformer.ast.node.expression.ReferenceExpression;
import io.github.douira.glsl_transformer.ast.node.expression.binary.ArrayAccessExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.FunctionCallExpression;
import io.github.douira.glsl_transformer.ast.node.external_declaration.DeclarationExternalDeclaration;
import io.github.douira.glsl_transformer.ast.node.external_declaration.ExtensionStatement;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.LayoutQualifier;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.LayoutQualifierPart;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.NamedLayoutQualifierPart;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.StorageQualifier;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.StorageQualifier.StorageType;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.TypeQualifier;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.TypeQualifierPart;
import io.github.douira.glsl_transformer.ast.node.type.specifier.BuiltinNumericTypeSpecifier;
import io.github.douira.glsl_transformer.ast.node.type.specifier.FunctionPrototype;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.ASTParser;
import io.github.douira.glsl_transformer.util.Type;
import net.coderbot.iris.gl.blending.AlphaTest;
import net.coderbot.iris.gl.blending.AlphaTestFunction;
import net.coderbot.iris.gl.blending.AlphaTestOverride;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Rewrites compatibility-profile shaders to {@code #version 410 core}, because Cornea always runs on a core context.
 *
 * <p>This is the last step of shader patching. Fixed-function inputs become explicit {@code iris_ff*} uniforms and
 * attributes. The uniforms are uploaded by {@link net.coderbot.iris.gl.program.FixedFunctionUniforms}; the attribute
 * locations match the ones used by {@code cornea-glcore}'s {@code CoreDrawEngine}.
 */
public class CoreProfileTransformer {
	private static final Logger LOGGER = LogManager.getLogger(CoreProfileTransformer.class);

	private static final String RENAMED_PREFIX = "iris_renamed_";

	/**
	 * Extensions whose functionality is part of GLSL 4.10 core (or is translated below). Core drivers may not list them
	 * any more, in which case requiring them is a compile error.
	 */
	private static final Set<String> CORE_EXTENSIONS = new HashSet<>(Arrays.asList(
			"GL_ARB_shader_texture_lod", "GL_EXT_gpu_shader4", "GL_ARB_texture_rectangle", "GL_ARB_draw_buffers",
			"GL_ARB_explicit_attrib_location", "GL_ARB_uniform_buffer_object", "GL_ARB_shader_bit_encoding",
			"GL_ARB_gpu_shader5", "GL_ARB_gpu_shader_fp64", "GL_ARB_texture_gather", "GL_ARB_texture_query_lod",
			"GL_ARB_geometry_shader4", "GL_EXT_geometry_shader4", "GL_ARB_fragment_coord_conventions",
			"GL_ARB_tessellation_shader", "GL_ARB_texture_cube_map_array", "GL_ARB_sample_shading",
			"GL_ARB_separate_shader_objects", "GL_ARB_vertex_attrib_64bit", "GL_EXT_texture_array",
			"GL_ARB_texture_multisample", "GL_ARB_shader_precision", "GL_ARB_viewport_array"));

	/** Words that are legal identifiers in old GLSL versions but reserved in 4.10. */
	private static final String[] RESERVED_WORDS = {
			"sample", "patch", "subroutine", "precise", "smooth", "flat", "noperspective", "layout", "centroid",
			"invariant", "uint", "common", "partition", "active", "filter", "resource", "coherent", "restrict",
			"readonly", "writeonly", "volatile", "atomic_uint", "shared", "buffer", "asm", "class", "union", "enum",
			"typedef", "template", "this", "goto", "inline", "noinline", "public", "static", "extern", "external",
			"interface", "long", "short", "half", "fixed", "unsigned", "superp", "input", "output", "sizeof", "cast",
			"namespace", "using", "lowp", "mediump", "highp", "precision", "double", "case", "default", "switch"
	};

	private static final Map<String, String> TEXTURE_FUNCTIONS = new HashMap<>();
	/** Same as {@link #TEXTURE_FUNCTIONS}, but the legacy function returned a vec4 where the new one returns a float. */
	private static final Map<String, String> SHADOW_FUNCTIONS = new HashMap<>();

	static {
		for (String dim : new String[] {"1D", "2D", "3D", "Cube", "2DRect", "1DArray", "2DArray"}) {
			TEXTURE_FUNCTIONS.put("texture" + dim, "texture");
			TEXTURE_FUNCTIONS.put("texture" + dim + "Proj", "textureProj");
			TEXTURE_FUNCTIONS.put("textureSize" + dim, "textureSize");
			TEXTURE_FUNCTIONS.put("texelFetch" + dim, "texelFetch");
			for (String suffix : new String[] {"", "ARB", "EXT"}) {
				TEXTURE_FUNCTIONS.put("texture" + dim + "Lod" + suffix, "textureLod");
				TEXTURE_FUNCTIONS.put("texture" + dim + "ProjLod" + suffix, "textureProjLod");
				TEXTURE_FUNCTIONS.put("texture" + dim + "Grad" + suffix, "textureGrad");
				TEXTURE_FUNCTIONS.put("texture" + dim + "ProjGrad" + suffix, "textureProjGrad");
			}

			SHADOW_FUNCTIONS.put("shadow" + dim, "texture");
			SHADOW_FUNCTIONS.put("shadow" + dim + "Proj", "textureProj");
			for (String suffix : new String[] {"", "ARB", "EXT"}) {
				SHADOW_FUNCTIONS.put("shadow" + dim + "Lod" + suffix, "textureLod");
				SHADOW_FUNCTIONS.put("shadow" + dim + "ProjLod" + suffix, "textureProjLod");
				SHADOW_FUNCTIONS.put("shadow" + dim + "Grad" + suffix, "textureGrad");
				SHADOW_FUNCTIONS.put("shadow" + dim + "ProjGrad" + suffix, "textureProjGrad");
			}
		}
	}

	/** A varying that the compatibility profile declares implicitly. */
	private static final class BuiltinVarying {
		final String type;
		final String name;
		final String arraySuffix;
		/** What the vertex stage calls it. */
		final String vertexName;
		/** What the fragment stage calls it. */
		final String fragmentName;
		final String initializer;

		BuiltinVarying(String type, String name, String arraySuffix, String vertexName, String fragmentName, String initializer) {
			this.type = type;
			this.name = name;
			this.arraySuffix = arraySuffix;
			this.vertexName = vertexName;
			this.fragmentName = fragmentName;
			this.initializer = initializer;
		}
	}

	private static final String ZERO = "vec4(0.0)";
	private static final BuiltinVarying[] BUILTIN_VARYINGS = {
			new BuiltinVarying("float", "iris_ffFogFragCoord", "", "gl_FogFragCoord", "gl_FogFragCoord", "0.0"),
			new BuiltinVarying("vec4", "iris_ffFrontColor", "", "gl_FrontColor", "gl_Color", "vec4(1.0)"),
			new BuiltinVarying("vec4", "iris_ffFrontSecondaryColor", "", "gl_FrontSecondaryColor", "gl_SecondaryColor", ZERO),
			new BuiltinVarying("vec4", "iris_ffTexCoord", "[8]", "gl_TexCoord", "gl_TexCoord", "vec4[8]("
					+ ZERO + "," + ZERO + "," + ZERO + "," + ZERO + "," + ZERO + "," + ZERO + "," + ZERO + "," + ZERO + ")"),
	};

	public static void transform(ASTParser t, Map<PatchShaderType, TranslationUnit> trees, Parameters parameters) {
		Set<BuiltinVarying> usedVaryings = new HashSet<>();
		for (BuiltinVarying varying : BUILTIN_VARYINGS) {
			if (has(trees.get(PatchShaderType.VERTEX), varying.vertexName)
					|| has(trees.get(PatchShaderType.FRAGMENT), varying.fragmentName)) {
				usedVaryings.add(varying);
			}
		}

		if (!usedVaryings.isEmpty() && (trees.get(PatchShaderType.GEOMETRY) != null || trees.get(PatchShaderType.TESS_EVAL) != null)) {
			LOGGER.warn("A geometry or tessellation shader is used together with built-in varyings such as gl_FogFragCoord; "
					+ "these can't be passed through it and will be missing in the fragment shader.");
		}

		boolean hasGeometry = trees.get(PatchShaderType.GEOMETRY) != null;
		boolean hasTessellation = trees.get(PatchShaderType.TESS_EVAL) != null;
		Set<Integer> compactTexCoords = (!hasGeometry && !hasTessellation && usedVaryings.contains(BUILTIN_VARYINGS[3]))
				? collectConstantTexCoordIndices(trees.get(PatchShaderType.VERTEX), trees.get(PatchShaderType.FRAGMENT))
				: null;
		boolean usesEntityIds = trees.values().stream()
				.anyMatch(tree -> Arrays.stream(ENTITY_IDS).anyMatch(name -> has(tree, name)));

		trees.forEach((type, tree) -> {
			if (tree != null) {
				Root.indexBuildSession(tree, () -> transformStage(t, tree, tree.getRoot(), type, parameters, usedVaryings, compactTexCoords, hasGeometry, hasTessellation, usesEntityIds));
			}
		});
	}

	private static boolean has(TranslationUnit tree, String identifier) {
		return tree != null && tree.getRoot().identifierIndex.has(identifier);
	}

	private static void transformStage(ASTParser t, TranslationUnit tree, Root root, PatchShaderType type,
									   Parameters parameters, Set<BuiltinVarying> usedVaryings, Set<Integer> compactTexCoords,
									   boolean hasGeometry, boolean hasTessellation, boolean usesEntityIds) {
		upgradeVersion(tree);
		removeCoreExtensions(root);
		renameReservedWords(root);
		upgradeStorageQualifiers(root, type);
		upgradeTextureFunctions(root);

		if (parameters.patch == Patch.ATTRIBUTES) {
			replaceEntityIds(t, tree, root, type, hasGeometry, hasTessellation, usesEntityIds);
		}

		switch (type) {
			case VERTEX:
				replaceVertexInputs(t, tree, root);
				break;
			case FRAGMENT:
				assignOutputLocations(t, tree, root);
				// Must run before the varyings are replaced, since it wraps main().
				replaceFragmentOutputs(t, tree, root, parameters);
				break;
			default:
				break;
		}

		replaceBuiltinVaryings(t, tree, root, type, usedVaryings, compactTexCoords);
		replaceUniforms(t, tree, root);
		declareMissingUniforms(t, tree, root);

		// Packs can do the alpha test by themselves with this uniform.
		if (snapshot(root, "alphaTestRef").stream().anyMatch(id -> id.getParent() instanceof DeclarationMember)) {
			removeGlobalDeclaration(root, "alphaTestRef");
			root.rename("alphaTestRef", "iris_ffAlphaTestRef");
		}

		if (root.identifierIndex.has("iris_ffAlphaTestRef")) {
			declareOnce(t, tree, root, "iris_ffAlphaTestRef", "uniform float iris_ffAlphaTestRef;");
		}
	}

	/** Uniforms that every pack can use, by type. */
	private static final Map<String, String> STANDARD_UNIFORMS = new HashMap<>();

	static {
		String[] uniforms = {
				"int worldTime worldDay moonPhase frameCounter isEyeInWater heldItemId heldItemId2 heldBlockLightValue "
						+ "heldBlockLightValue2 hideGUI",
				"float frameTime frameTimeCounter sunAngle shadowAngle rainStrength aspectRatio viewWidth viewHeight near far "
						+ "wetness eyeAltitude nightVision blindness screenBrightness playerMood",
				"vec3 sunPosition moonPosition shadowLightPosition upPosition cameraPosition previousCameraPosition fogColor "
						+ "skyColor",
				"ivec2 eyeBrightness eyeBrightnessSmooth atlasSize",
				"mat4 gbufferModelView gbufferModelViewInverse gbufferPreviousModelView gbufferProjection "
						+ "gbufferProjectionInverse gbufferPreviousProjection shadowProjection shadowProjectionInverse "
						+ "shadowModelView shadowModelViewInverse"
		};

		for (String line : uniforms) {
			String[] words = line.split(" ");
			for (int i = 1; i < words.length; i++) {
				STANDARD_UNIFORMS.put(words[i], words[0]);
			}
		}
	}

	/**
	 * Some packs forget to declare a uniform if one setting is on and another one is off. For example, Solas needs
	 * {@code worldDay} for its aurora, but only declares it for its cloud shadows.
	 */
	private static void declareMissingUniforms(ASTParser t, TranslationUnit tree, Root root) {
		STANDARD_UNIFORMS.forEach((name, type) -> {
			List<Identifier> uses = snapshot(root, name);

			if (!uses.isEmpty() && uses.stream().allMatch(use -> use.getParent() instanceof ReferenceExpression)) {
				inject(t, tree, "uniform " + type + " " + name + ";");
			}
		});
	}

	/** The uniforms that hold IDs of the rendered thing, in the order that they have in {@code iris_Entity}. */
	private static final String[] ENTITY_IDS = {"entityId", "blockEntityId", "currentRenderedItemId"};

	/**
	 * Reads the IDs from a vertex attribute, so that entities with different IDs can be drawn at once. Vertex formats
	 * without this attribute leave it at 0.
	 */
	private static void replaceEntityIds(ASTParser t, TranslationUnit tree, Root root, PatchShaderType type,
										 boolean hasGeometry, boolean hasTessellation, boolean usesEntityIds) {
		if (!usesEntityIds) {
			return;
		}

		// What the previous stage calls it. Every stage passes it on, and flat values come from a single vertex.
		String afterVertex = hasTessellation ? "iris_entityInfoTES" : "iris_entityInfo";
		String info;

		switch (type) {
			case TESS_CONTROL:
				info = "iris_entityInfo[0]";
				break;
			case TESS_EVAL:
				info = "iris_entityInfoTCS";
				break;
			case GEOMETRY:
				info = afterVertex + "[0]";
				break;
			case FRAGMENT:
				info = hasGeometry ? "iris_entityInfoGS" : afterVertex;
				break;
			default:
				info = "iris_entityInfo";
				break;
		}

		for (int i = 0; i < ENTITY_IDS.length; i++) {
			removeGlobalDeclaration(root, ENTITY_IDS[i]);
			root.replaceReferenceExpressions(t, ENTITY_IDS[i], info + "." + "xyz".charAt(i));
		}

		switch (type) {
			case VERTEX:
				inject(t, tree, "flat out ivec3 iris_entityInfo;");
				// SYNC: IrisVertexFormats.ENTITY_ID_LOCATION
				inject(t, tree, "layout(location = 10) in vec3 iris_Entity;");
				tree.prependMain(t, "iris_entityInfo = ivec3(iris_Entity);");
				break;
			case TESS_CONTROL:
				inject(t, tree, "patch out ivec3 iris_entityInfoTCS;");
				inject(t, tree, "flat in ivec3 iris_entityInfo[];");
				tree.prependMain(t, "iris_entityInfoTCS = iris_entityInfo[0];");
				break;
			case TESS_EVAL:
				inject(t, tree, "flat out ivec3 iris_entityInfoTES;");
				inject(t, tree, "patch in ivec3 iris_entityInfoTCS;");
				tree.prependMain(t, "iris_entityInfoTES = iris_entityInfoTCS;");
				break;
			case GEOMETRY:
				inject(t, tree, "flat out ivec3 iris_entityInfoGS;");
				inject(t, tree, "flat in ivec3 " + afterVertex + "[];");
				tree.prependMain(t, "iris_entityInfoGS = " + afterVertex + "[0];");
				break;
			case FRAGMENT:
				inject(t, tree, "flat in ivec3 " + info + ";");
				break;
			default:
				break;
		}
	}

	private static void removeGlobalDeclaration(Root root, String name) {
		for (Identifier identifier : snapshot(root, name)) {
			if (!(identifier.getParent() instanceof DeclarationMember)) {
				continue;
			}

			DeclarationMember member = (DeclarationMember) identifier.getParent();
			TypeAndInitDeclaration declaration = member.getAncestor(TypeAndInitDeclaration.class);
			DeclarationExternalDeclaration external = member.getAncestor(DeclarationExternalDeclaration.class);

			if (external != null && external.getDeclaration() == declaration) {
				if (declaration.getMembers().size() == 1) {
					external.detachAndDelete();
				} else {
					member.detachAndDelete();
				}
			}
		}
	}

	/**
	 * Outputs called {@code outColor0} to {@code outColor7} go to the draw buffer with that number, even if the pack
	 * didn't specify a location.
	 */
	private static void assignOutputLocations(ASTParser t, TranslationUnit tree, Root root) {
		for (int location = 0; location < 8; location++) {
			String name = "outColor" + location;

			for (Identifier identifier : snapshot(root, name)) {
				if (!(identifier.getParent() instanceof DeclarationMember)) {
					continue;
				}

				TypeAndInitDeclaration declaration = identifier.getAncestor(TypeAndInitDeclaration.class);
				DeclarationExternalDeclaration external = identifier.getAncestor(DeclarationExternalDeclaration.class);

				if (external == null || external.getDeclaration() != declaration
						|| !(declaration.getType().getTypeSpecifier() instanceof BuiltinNumericTypeSpecifier)) {
					continue;
				}

				TypeQualifier qualifier = declaration.getType().getTypeQualifier();
				if (qualifier == null || !hasStorage(qualifier, StorageType.OUT)
						|| qualifier.getParts().stream().anyMatch(part -> part instanceof LayoutQualifier)) {
					continue;
				}

				String type = ((BuiltinNumericTypeSpecifier) declaration.getType().getTypeSpecifier()).type.getMostCompactName();
				removeGlobalDeclaration(root, name);
				inject(t, tree, "layout(location = " + location + ") out " + type + " " + name + ";");
			}
		}
	}

	private static int maxVersion = Integer.MAX_VALUE;

	/**
	 * @param version the newest GLSL version that the driver supports, for example 410
	 */
	public static void setMaxVersion(int version) {
		maxVersion = version;
	}

	private static void upgradeVersion(TranslationUnit tree) {
		VersionStatement statement = tree.getVersionStatement();
		// Some packs ask for a newer version than they need. macOS doesn't go beyond 4.10, so just try it with that.
		if (statement.version.number < 410 || statement.version.number > maxVersion) {
			statement.version = Version.GLSL41;
		}
		statement.profile = Profile.CORE;
	}

	private static void removeCoreExtensions(Root root) {
		for (ExtensionStatement extension : snapshot(root, ExtensionStatement.class)) {
			if (CORE_EXTENSIONS.contains(extension.name)) {
				extension.detachAndDelete();
			}
		}
	}

	private static void renameReservedWords(Root root) {
		for (String word : RESERVED_WORDS) {
			if (root.identifierIndex.has(word)) {
				root.rename(word, RENAMED_PREFIX + word);
			}
		}
	}

	private static void upgradeStorageQualifiers(Root root, PatchShaderType type) {
		for (StorageQualifier qualifier : snapshot(root, StorageQualifier.class)) {
			if (qualifier.storageType == StorageType.ATTRIBUTE) {
				qualifier.storageType = StorageType.IN;
			} else if (qualifier.storageType == StorageType.VARYING) {
				TypeQualifier parent = (TypeQualifier) qualifier.getParent();
				if (hasStorage(parent, StorageType.IN) || hasStorage(parent, StorageType.OUT)) {
					// "varying in" / "varying out" from the geometry shader extensions
					qualifier.detachAndDelete();
				} else {
					qualifier.storageType = type == PatchShaderType.FRAGMENT ? StorageType.IN : StorageType.OUT;
				}
			}
		}
	}

	private static boolean hasStorage(TypeQualifier qualifier, StorageType storageType) {
		for (TypeQualifierPart part : qualifier.getParts()) {
			if (part instanceof StorageQualifier && ((StorageQualifier) part).storageType == storageType) {
				return true;
			}
		}
		return false;
	}

	private static void upgradeTextureFunctions(Root root) {
		Set<String> userFunctions = root.nodeIndex.getStream(FunctionPrototype.class)
				.map(prototype -> prototype.getName().getName())
				.collect(Collectors.toSet());

		// Packs commonly call the albedo sampler "texture", which would hide the builtin function of the same name.
		if (root.identifierIndex.has("texture")) {
			if (userFunctions.contains("texture")) {
				root.rename("texture", RENAMED_PREFIX + "texture");
			} else {
				String newName = RENAMED_PREFIX + "texture";
				for (String alias : new String[] {"gtexture", "tex"}) {
					// These are the other names that Iris provides the albedo sampler under.
					if (!root.identifierIndex.has(alias)) {
						newName = alias;
						break;
					}
				}
				for (Identifier identifier : snapshot(root, "texture")) {
					if (!(identifier.getParent() instanceof FunctionCallExpression)) {
						identifier.setName(newName);
					}
				}
			}
		}

		for (FunctionCallExpression call : snapshot(root, FunctionCallExpression.class)) {
			Identifier name = call.getFunctionName();
			if (name == null || userFunctions.contains(name.getName())) {
				continue;
			}

			String newName = TEXTURE_FUNCTIONS.get(name.getName());
			if (newName != null) {
				name.setName(newName);
				continue;
			}

			newName = SHADOW_FUNCTIONS.get(name.getName());
			if (newName != null) {
				name.setName(newName);
				FunctionCallExpression conversion = Root.indexNodes(root,
						(Supplier<FunctionCallExpression>) () -> new FunctionCallExpression(new Identifier("vec4")));
				call.replaceBy(conversion);
				conversion.getParameters().add(call);
			}
		}
	}

	private static void replaceVertexInputs(ASTParser t, TranslationUnit tree, Root root) {
		// SYNC: the locations are defined by CoreShaderManager.ATTR_* in cornea-glcore.
		replaceAttribute(t, tree, root, "gl_Vertex", 0, "vec4", "iris_ffVertex");
		replaceAttribute(t, tree, root, "gl_Color", 1, "vec4", "iris_ffColor");
		replaceAttribute(t, tree, root, "gl_MultiTexCoord0", 2, "vec4", "iris_ffMultiTexCoord0");
		replaceAttribute(t, tree, root, "gl_MultiTexCoord1", 3, "vec4", "iris_ffMultiTexCoord1");
		replaceAttribute(t, tree, root, "gl_MultiTexCoord2", 4, "vec4", "iris_ffMultiTexCoord2");
		replaceAttribute(t, tree, root, "gl_Normal", 5, "vec3", "iris_ffNormal");

		root.replaceReferenceExpressions(t, "gl_SecondaryColor", "vec4(0.0, 0.0, 0.0, 1.0)");
		root.replaceReferenceExpressions(t, "gl_FogCoord", "0.0");
		for (int unit = 3; unit < 8; unit++) {
			root.replaceReferenceExpressions(t, "gl_MultiTexCoord" + unit, "vec4(0.0, 0.0, 0.0, 1.0)");
		}

		// Nothing enables user clip planes, so the values written here were never used.
		boolean usesFtransform = false;
		for (Identifier identifier : snapshot(root, "ftransform")) {
			if (identifier.getParent() instanceof FunctionCallExpression) {
				identifier.getParent().replaceByAndDelete(
						t.parseExpression(tree, "(gl_ModelViewProjectionMatrix * iris_ffVertex)"));
				usesFtransform = true;
			}
		}
		if (usesFtransform) {
			declareOnce(t, tree, root, "iris_ffVertex", "layout(location = 0) in vec4 iris_ffVertex;");
		}

		declareGlobalFor(t, tree, root, "gl_ClipVertex", "iris_ffClipVertex");
		declareGlobalFor(t, tree, root, "gl_BackColor", "iris_ffBackColor");
		declareGlobalFor(t, tree, root, "gl_BackSecondaryColor", "iris_ffBackSecondaryColor");
	}

	private static void replaceAttribute(ASTParser t, TranslationUnit tree, Root root, String builtin, int location,
										 String type, String name) {
		if (root.identifierIndex.has(builtin)) {
			root.rename(builtin, name);
			declareOnce(t, tree, root, name, "layout(location = " + location + ") in " + type + " " + name + ";");
		}
	}

	private static void declareOnce(ASTParser t, TranslationUnit tree, Root root, String name, String declaration) {
		boolean declared = root.identifierIndex.getStream(name).anyMatch(id -> id.getParent() instanceof DeclarationMember);
		if (!declared) {
			inject(t, tree, declaration);
		}
	}

	private static void declareGlobalFor(ASTParser t, TranslationUnit tree, Root root, String builtin, String name) {
		if (root.identifierIndex.has(builtin)) {
			root.rename(builtin, name);
			inject(t, tree, "vec4 " + name + ";");
		}
	}

	private static void replaceFragmentOutputs(ASTParser t, TranslationUnit tree, Root root, Parameters parameters) {
		String firstOutput = replaceFragData(t, tree, root);
		if (firstOutput == null) {
			firstOutput = findFirstUserOutput(root);
		}

		// Fullscreen passes are always drawn with the alpha test off.
		if (firstOutput == null || parameters.patch == Patch.COMPOSITE) {
			return;
		}

		AlphaTestOverride override = parameters.alphaTestOverride;
		if (override != null) {
			AlphaTest alphaTest = override.getAlphaTest();
			if (alphaTest == null || alphaTest.getFunction() == AlphaTestFunction.ALWAYS) {
				return;
			}
			float ref = alphaTest.getReference();
			if (Float.isFinite(ref)) {
				String check = constantAlphaTestCheck(alphaTest.getFunction(), ref);
				if (check != null) {
					root.rename("main", "irisMain");
					tree.parseAndInjectNode(t, ASTInjectionPoint.END, "void main() {"
							+ "irisMain();"
							+ "float iris_alpha = " + firstOutput + ".a;"
							+ check
							+ "}");
					return;
				}
			}
		} else if (!parameters.allowDynamicAlphaTest) {
			return;
		}

		// main() might return early, so wrap it instead of appending to it.
		root.rename("main", "irisMain");
		inject(t, tree, "uniform int iris_ffAlphaTestFunc;");
		inject(t, tree, "uniform float iris_ffAlphaTestRef;");
		tree.parseAndInjectNode(t, ASTInjectionPoint.END, "void main() {"
				+ "irisMain();"
				+ "float iris_alpha = " + firstOutput + ".a;"
				+ "bool iris_pass = true;"
				+ "if (iris_ffAlphaTestFunc == 516) { iris_pass = iris_alpha > iris_ffAlphaTestRef; }"
				+ "else if (iris_ffAlphaTestFunc == 518) { iris_pass = iris_alpha >= iris_ffAlphaTestRef; }"
				+ "else if (iris_ffAlphaTestFunc == 513) { iris_pass = iris_alpha < iris_ffAlphaTestRef; }"
				+ "else if (iris_ffAlphaTestFunc == 515) { iris_pass = iris_alpha <= iris_ffAlphaTestRef; }"
				+ "else if (iris_ffAlphaTestFunc == 514) { iris_pass = iris_alpha == iris_ffAlphaTestRef; }"
				+ "else if (iris_ffAlphaTestFunc == 517) { iris_pass = iris_alpha != iris_ffAlphaTestRef; }"
				+ "else if (iris_ffAlphaTestFunc == 512) { iris_pass = false; }"
				+ "if (!iris_pass) { discard; }"
				+ "}");
	}

	private static String constantAlphaTestCheck(AlphaTestFunction fn, float ref) {
		switch (fn) {
			case NEVER: return "discard;";
			case LESS: return "if (!(iris_alpha < " + ref + ")) { discard; }";
			case EQUAL: return "if (!(iris_alpha == " + ref + ")) { discard; }";
			case LEQUAL: return "if (!(iris_alpha <= " + ref + ")) { discard; }";
			case GREATER: return "if (!(iris_alpha > " + ref + ")) { discard; }";
			case NOTEQUAL: return "if (!(iris_alpha != " + ref + ")) { discard; }";
			case GEQUAL: return "if (!(iris_alpha >= " + ref + ")) { discard; }";
			default: return null;
		}
	}

	/**
	 * @return the name of the variable that holds the color of the first draw buffer, or null if there is none
	 */
	private static String replaceFragData(ASTParser t, TranslationUnit tree, Root root) {
		Set<Integer> outputs = new TreeSet<>();

		if (root.identifierIndex.has("gl_FragColor")) {
			root.rename("gl_FragColor", "iris_FragData0");
			outputs.add(0);
		}

		List<Identifier> references = snapshot(root, "gl_FragData");
		boolean allConstant = references.stream().allMatch(id -> constantIndex(id) >= 0);

		if (!allConstant) {
			root.rename("gl_FragData", "iris_FragData");
			inject(t, tree, "layout(location = 0) out vec4 iris_FragData[8];");
			return "iris_FragData[0]";
		}

		for (Identifier identifier : references) {
			int index = constantIndex(identifier);
			outputs.add(index);
			identifier.getParent().getParent().replaceByAndDelete(t.parseExpression(tree, "iris_FragData" + index));
		}

		for (int index : outputs) {
			inject(t, tree, "layout(location = " + index + ") out vec4 iris_FragData" + index + ";");
		}

		return outputs.contains(0) ? "iris_FragData0" : null;
	}

	private static int constantIndex(Identifier identifier) {
		ASTNode reference = identifier.getParent();
		if (reference instanceof ReferenceExpression && reference.getParent() instanceof ArrayAccessExpression) {
			Expression index = ((ArrayAccessExpression) reference.getParent()).getRight();
			if (index instanceof LiteralExpression && ((LiteralExpression) index).isInteger()) {
				return (int) ((LiteralExpression) index).getInteger();
			}
		}
		return -1;
	}

	private static String findFirstUserOutput(Root root) {
		List<String> unlocated = new ArrayList<>();

		for (DeclarationExternalDeclaration external : snapshot(root, DeclarationExternalDeclaration.class)) {
			if (!(external.getDeclaration() instanceof TypeAndInitDeclaration)) {
				continue;
			}
			TypeAndInitDeclaration declaration = (TypeAndInitDeclaration) external.getDeclaration();
			TypeQualifier qualifier = declaration.getType().getTypeQualifier();
			if (qualifier == null || !hasStorage(qualifier, StorageType.OUT) || declaration.getMembers().isEmpty()) {
				continue;
			}

			boolean isVec4 = declaration.getType().getTypeSpecifier() instanceof BuiltinNumericTypeSpecifier
					&& ((BuiltinNumericTypeSpecifier) declaration.getType().getTypeSpecifier()).type == Type.F32VEC4;
			int location = layoutLocation(qualifier);

			if (location == 0) {
				return isVec4 ? declaration.getMembers().get(0).getName().getName() : null;
			} else if (location < 0) {
				for (DeclarationMember member : declaration.getMembers()) {
					unlocated.add(isVec4 ? member.getName().getName() : null);
				}
			}
		}

		// With several outputs and no explicit locations, the linker decides which one comes first.
		return unlocated.size() == 1 ? unlocated.get(0) : null;
	}

	private static int layoutLocation(TypeQualifier qualifier) {
		for (TypeQualifierPart part : qualifier.getParts()) {
			if (!(part instanceof LayoutQualifier)) {
				continue;
			}
			for (LayoutQualifierPart layoutPart : ((LayoutQualifier) part).getParts()) {
				if (layoutPart instanceof NamedLayoutQualifierPart) {
					NamedLayoutQualifierPart named = (NamedLayoutQualifierPart) layoutPart;
					if (named.getName().getName().equals("location") && named.getExpression() instanceof LiteralExpression) {
						return (int) ((LiteralExpression) named.getExpression()).getInteger();
					}
				}
			}
		}
		return -1;
	}

	private static Set<Integer> collectConstantTexCoordIndices(TranslationUnit vertex, TranslationUnit fragment) {
		Set<Integer> indices = new TreeSet<>();
		for (TranslationUnit tu : new TranslationUnit[] {vertex, fragment}) {
			if (tu == null) {
				continue;
			}
			Root r = tu.getRoot();
			for (Identifier id : snapshot(r, "gl_TexCoord")) {
				if (id.getParent() instanceof DeclarationMember) {
					continue;
				}
				int idx = constantIndex(id);
				if (idx < 0 || idx >= 8) {
					return null;
				}
				indices.add(idx);
			}
		}
		return indices;
	}

	private static void replaceBuiltinVaryings(ASTParser t, TranslationUnit tree, Root root, PatchShaderType type,
											   Set<BuiltinVarying> usedVaryings, Set<Integer> compactTexCoords) {
		if (type != PatchShaderType.VERTEX && type != PatchShaderType.FRAGMENT) {
			return;
		}

		boolean vertex = type == PatchShaderType.VERTEX;
		for (BuiltinVarying varying : usedVaryings) {
			String builtin = vertex ? varying.vertexName : varying.fragmentName;

			// Packs may redeclare these to give gl_TexCoord a size.
			for (Identifier identifier : snapshot(root, builtin)) {
				if (identifier.getParent() instanceof DeclarationMember) {
					DeclarationExternalDeclaration external = identifier.getAncestor(DeclarationExternalDeclaration.class);
					if (external != null) {
						external.detachAndDelete();
					}
				}
			}

			if (varying == BUILTIN_VARYINGS[3] && compactTexCoords != null) {
				for (Identifier identifier : snapshot(root, builtin)) {
					int index = constantIndex(identifier);
					identifier.getParent().getParent().replaceByAndDelete(
							t.parseExpression(tree, "iris_ffTexCoord" + index));
				}
				for (int index : compactTexCoords) {
					inject(t, tree, (vertex ? "out " : "in ") + "vec4 iris_ffTexCoord" + index + ";");
					if (vertex) {
						tree.prependMain(t, "iris_ffTexCoord" + index + " = vec4(0.0);");
					}
				}
				continue;
			}

			root.rename(builtin, varying.name);
			inject(t, tree, (vertex ? "out " : "in ") + varying.type + " " + varying.name + varying.arraySuffix + ";");
			if (vertex) {
				tree.prependMain(t, varying.name + " = " + varying.initializer + ";");
			}
		}
	}

	private static void replaceUniforms(ASTParser t, TranslationUnit tree, Root root) {
		for (String matrix : new String[] {"ModelView", "Projection", "ModelViewProjection"}) {
			String builtin = "gl_" + matrix + "Matrix";
			replaceUniform(t, tree, root, builtin + "InverseTranspose", "mat4", "iris_ff" + matrix + "MatrixInverseTranspose", "");
			replaceUniform(t, tree, root, builtin + "Inverse", "mat4", "iris_ff" + matrix + "MatrixInverse", "");
			replaceUniform(t, tree, root, builtin + "Transpose", "mat4", "iris_ff" + matrix + "MatrixTranspose", "");
			replaceUniform(t, tree, root, builtin, "mat4", "iris_ff" + matrix + "Matrix", "");
		}
		replaceUniform(t, tree, root, "gl_NormalMatrix", "mat3", "iris_ffNormalMatrix", "");
		replaceUniform(t, tree, root, "gl_TextureMatrix", "mat4", "iris_ffTextureMatrix", "[8]");

		if (root.identifierIndex.has("gl_Fog")) {
			root.rename("gl_Fog", "iris_ffFog");
			// Injected in reverse, each one lands before the previous one.
			inject(t, tree, "uniform iris_FogParameters iris_ffFog;");
			inject(t, tree, "struct iris_FogParameters { vec4 color; float density; float start; float end; float scale; };");
		}
	}

	private static void replaceUniform(ASTParser t, TranslationUnit tree, Root root, String builtin, String type,
									   String name, String arraySuffix) {
		if (root.identifierIndex.has(builtin)) {
			root.rename(builtin, name);
			inject(t, tree, "uniform " + type + " " + name + arraySuffix + ";");
		}
	}

	private static void inject(ASTParser t, TranslationUnit tree, String declaration) {
		tree.parseAndInjectNode(t, ASTInjectionPoint.BEFORE_DECLARATIONS, declaration);
	}

	private static <T extends ASTNode> List<T> snapshot(Root root, Class<T> type) {
		return root.nodeIndex.getStream(type).collect(Collectors.toList());
	}

	private static List<Identifier> snapshot(Root root, String identifier) {
		return root.identifierIndex.getStream(identifier).collect(Collectors.toList());
	}
}
