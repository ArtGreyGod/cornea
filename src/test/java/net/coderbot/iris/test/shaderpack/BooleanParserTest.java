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

	@Test
	void testDoubleNegation() {
		assertParses(true, "!!true");
		assertParses(false, "!!false");
		assertParses(false, "!!!true");
		assertParses(false, "!!true && false");
		assertParses(false, "!!(true) && false");
		assertParses(true, "!(!!false)");
		assertParses(false, "0 || !!1 && 0");
	}

	@Test
	void testWhitespace() {
		assertParses(true, "\ttrue\r\n");
		assertParses(true, "1\t&&\t1");
		assertParses(true, "1\n||\n0");
		assertParses(false, "!1\r\n");
		assertParses(true, " \t ( 1\r\n&&\t!0 ) \n ");
	}

	@Test
	void testSingleCharOperators() {
		assertParses(false, "true & false");
		assertParses(false, "true&false");
		assertParses(false, "1&0");
		assertParses(true, "1&!0");
		assertParses(true, "false | true");
		assertParses(true, "0|1");
		assertParses(true, "0|!0");
		assertParses(false, "0|1&0");
		assertParses(true, "0&1|1");
	}
}
