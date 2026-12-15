package net.coderbot.iris.test.shaderpack;

import net.coderbot.iris.shaderpack.parsing.BooleanParser;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class BooleanParserTest {
	private static void assertParses(boolean expected, String expression) {
		Assertions.assertEquals(expected, BooleanParser.parse(expression, null), expression);
	}

	@Test
	void testOperators() {
		assertParses(true, "true");
		assertParses(false, "!1");
		assertParses(true, "1 && !0");
		assertParses(false, "1 && 0");
		assertParses(true, "0 || 1");
	}

	@Test
	void testAndBindsTighterThanOr() {
		assertParses(true, "1 || 0 && 0");
		assertParses(true, "0 && 0 || 1");
	}

	@Test
	void testBrackets() {
		assertParses(false, "(1 || 0) && 0");
		assertParses(true, "1 && !(0 || false)");
		assertParses(false, "!1 || (1 && 0)");
	}
}
