package net.coderbot.iris.test.shaderpack;

import net.coderbot.iris.shaderpack.preprocessor.PropertiesPreprocessor;
import net.coderbot.iris.test.IrisTests;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.Properties;

public class PreprocessorTest {
	/**
	 * The preprocessor leaves line continuations alone, since the properties loader that runs after it handles them.
	 */
	private static String loadProperty(String source) {
		Properties properties = new Properties();

		try {
			properties.load(new StringReader(PropertiesPreprocessor.preprocessSource(source, IrisTests.TEST_ENVIRONMENT_DEFINES)));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		return properties.getProperty("key");
	}

	@Test
	void testWeirdPropertiesLineContinuation() {
		// This weirdness shows up in Voyager Shaders.
		Assertions.assertEquals("value", loadProperty("key=\\\t\t   \nvalue"));
	}

	@Test
	void testNormalPropertiesLineContinuation() {
		Assertions.assertEquals("one two", loadProperty("key=one \\\ntwo"));
	}

	@Test
	void testWeirdHashComment() {
		String line = "test= <empty> #[Comment]";

		// This needs to be handled properly for Oceano shaders to work right
		// NB: since Iris 1.6.5, hash characters are dropped, because other lines are preprocessed, too.
		Assertions.assertEquals("test= <empty> [Comment]\n", PropertiesPreprocessor.preprocessSource(line,
			IrisTests.TEST_ENVIRONMENT_DEFINES));
	}

	@Test
	void testHashComment() {
		// Note: Verify that this does not spam the log by inspecting manually.
		String line =
			"# Test\n" +
			"#test comment\n" +
			"#1xxx\n";

		Assertions.assertEquals("", PropertiesPreprocessor.preprocessSource(line,
			IrisTests.TEST_ENVIRONMENT_DEFINES).trim());
	}

	@Test
	void testPreprocessorDirectives() {
		String line =
			"#if MC_VERSION >= 11300\n" +
			"block.1=minecraft:grass_block\n" +
			"#else\n" +
			"block.1=minecraft:grass\n" +
			"#endif\n";

		Assertions.assertEquals("block.1=minecraft:grass_block", PropertiesPreprocessor.preprocessSource(line,
			IrisTests.TEST_ENVIRONMENT_DEFINES).trim());
	}

	@Test
	void testWeirdDefineDoesNotCrash() {
		String line = "# define TEST";

		Assertions.assertEquals("", PropertiesPreprocessor.preprocessSource(line,
			IrisTests.TEST_ENVIRONMENT_DEFINES).trim());
	}
}
