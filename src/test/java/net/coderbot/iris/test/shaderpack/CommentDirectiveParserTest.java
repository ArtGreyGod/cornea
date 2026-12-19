package net.coderbot.iris.test.shaderpack;

import net.coderbot.iris.shaderpack.CommentDirective;
import net.coderbot.iris.shaderpack.CommentDirectiveParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Optional;

/** These were a main method inside CommentDirectiveParser in Iris. */
public class CommentDirectiveParserTest {
	private static void assertDirective(Optional<String> expected, CommentDirective.Type type, String source) {
		Assertions.assertEquals(expected, CommentDirectiveParser.findDirective(source, type).map(CommentDirective::getDirective));
	}

	@Test
	void testNormalText() {
		assertDirective(Optional.empty(), CommentDirective.Type.DRAWBUFFERS,
				"Some normal text that doesn't contain a DRAWBUFFERS directive of any sort");
	}

	@Test
	void testPartialDirective() {
		assertDirective(Optional.empty(), CommentDirective.Type.DRAWBUFFERS,
				"Some normal text that doesn't contain a /* DRAWBUFFERS: directive of any sort");
	}

	@Test
	void testBadSpacing() {
		assertDirective(Optional.of("321"), CommentDirective.Type.DRAWBUFFERS,
				"/*DRAWBUFFERS:321*/ OptiFine will detect this directive, but ShadersMod will not...");
	}

	@Test
	void testMatchAtEnd() {
		assertDirective(Optional.of("321"), CommentDirective.Type.DRAWBUFFERS,
				"A line containing a drawbuffers directive: /* DRAWBUFFERS:321 */");
	}

	@Test
	void testMatchAtStart() {
		assertDirective(Optional.of("31"), CommentDirective.Type.DRAWBUFFERS,
				"/* DRAWBUFFERS:31 */ This is a line containing a drawbuffers directive");
	}

	@Test
	void testMatchInMiddle() {
		assertDirective(Optional.of("31"), CommentDirective.Type.DRAWBUFFERS,
				"This is a line /* DRAWBUFFERS:31 */ containing a drawbuffers directive");
	}

	@Test
	void testEmptyMatch() {
		assertDirective(Optional.of(""), CommentDirective.Type.DRAWBUFFERS,
				"/* DRAWBUFFERS: */ This is a line containing an invalid but still matching drawbuffers directive");
	}

	@Test
	void testDuplicates() {
		assertDirective(Optional.of("3"), CommentDirective.Type.DRAWBUFFERS,
				"/* DRAWBUFFERS:2 */ This line contains multiple directives, the last one should be used /* DRAWBUFFERS:3 */");
	}

	@Test
	void testMultiLine() {
		assertDirective(Optional.of("It works"), CommentDirective.Type.RENDERTARGETS,
				"/* Here's a random comment line */\n" +
				"/* RENDERTARGETS:Duplicate handling? */\n" +
				"uniform sampler2D test;\n" +
				"/* RENDERTARGETS:Duplicate handling within a line? */ Let's see /* RENDERTARGETS:It works */\n");
	}

	@Test
	void testBadSpacingFromBSLComposite6() {
		// OptiFine finds this directive, but ShadersMod does not...
		assertDirective(Optional.of("12"), CommentDirective.Type.DRAWBUFFERS,
				"    /*DRAWBUFFERS:12*/");
	}
}
