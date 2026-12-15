/*
 * Part of Cornea, based on Iris by IrisShaders. Licensed under the GNU Lesser General Public License v3.0.
 */
package net.coderbot.iris.pipeline.transform;

import io.github.douira.glsl_transformer.ast.node.Identifier;
import io.github.douira.glsl_transformer.ast.node.Profile;
import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.VersionStatement;
import io.github.douira.glsl_transformer.ast.node.declaration.DeclarationMember;
import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;
import io.github.douira.glsl_transformer.ast.node.external_declaration.DeclarationExternalDeclaration;
import io.github.douira.glsl_transformer.ast.node.type.specifier.BuiltinNumericTypeSpecifier;
import io.github.douira.glsl_transformer.ast.node.type.specifier.TypeSpecifier;
import io.github.douira.glsl_transformer.ast.query.Root;
import io.github.douira.glsl_transformer.ast.transform.ASTParser;
import io.github.douira.glsl_transformer.util.Type;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Lets packs use the inputs of the core profile mode that OptiFine and Iris have since Minecraft 1.17, such as
 * {@code vaPosition} and {@code modelViewMatrix}.
 *
 * <p>They are translated to the matching {@code gl_*} builtins, because everything after this step (including
 * {@link CoreProfileTransformer}) is written in terms of those.
 */
class CoreInputTransformer {
	static void transform(ASTParser t, TranslationUnit tree, Root root, PatchShaderType type) {
		VersionStatement version = tree.getVersionStatement();

		if (version == null || !(version.profile == Profile.CORE || version.version.number >= 150 && version.profile == null)) {
			return;
		}

		replaceInput(t, root, "modelViewMatrix", "gl_ModelViewMatrix");
		replaceInput(t, root, "modelViewMatrixInverse", "gl_ModelViewMatrixInverse");
		replaceInput(t, root, "projectionMatrix", "gl_ProjectionMatrix");
		replaceInput(t, root, "projectionMatrixInverse", "gl_ProjectionMatrixInverse");
		replaceInput(t, root, "normalMatrix", "gl_NormalMatrix");
		replaceInput(t, root, "textureMatrix", "gl_TextureMatrix[0]");
		// Chunks are positioned with the model view matrix, or by Pupil's own translation.
		replaceInput(t, root, "chunkOffset", "vec3(0.0)");
		replaceInput(t, root, "alphaTestRef", "iris_ffAlphaTestRef");

		if (type == PatchShaderType.VERTEX) {
			replaceInput(t, root, "vaPosition", "gl_Vertex.xyz");
			replaceInput(t, root, "vaColor", "gl_Color");
			replaceInput(t, root, "vaNormal", "gl_Normal");
			replaceInput(t, root, "vaUV0", "gl_MultiTexCoord0.xy");
			// The overlay is applied through entityColor. (0, 10) means "no overlay".
			replaceInput(t, root, "vaUV1", "vec2(0.0, 10.0)");
			replaceInput(t, root, "vaUV2", "gl_MultiTexCoord2.xy");
		}

		// The next steps skip shaders that are in the core profile. The real profile is set by CoreProfileTransformer.
		version.profile = Profile.COMPATIBILITY;
	}

	private static void replaceInput(ASTParser t, Root root, String name, String expression) {
		List<Identifier> declared = root.identifierIndex.getStream(name)
				.filter(id -> id.getParent() instanceof DeclarationMember)
				.collect(Collectors.toList());
		boolean isInteger = false;
		boolean isInput = false;

		for (Identifier identifier : declared) {
			DeclarationMember member = (DeclarationMember) identifier.getParent();
			TypeAndInitDeclaration declaration = member.getAncestor(TypeAndInitDeclaration.class);
			DeclarationExternalDeclaration external = member.getAncestor(DeclarationExternalDeclaration.class);

			if (external == null || external.getDeclaration() != declaration) {
				// a local variable that happens to have the same name
				return;
			}

			TypeSpecifier specifier = declaration.getType().getTypeSpecifier();
			isInteger |= specifier instanceof BuiltinNumericTypeSpecifier
					&& ((BuiltinNumericTypeSpecifier) specifier).type == Type.I32VEC2;

			if (declaration.getMembers().size() == 1) {
				external.detachAndDelete();
			} else {
				member.detachAndDelete();
			}
			isInput = true;
		}

		if (isInput) {
			root.replaceReferenceExpressions(t, name, isInteger ? "ivec2(" + expression + ")" : expression);
		}
	}
}
