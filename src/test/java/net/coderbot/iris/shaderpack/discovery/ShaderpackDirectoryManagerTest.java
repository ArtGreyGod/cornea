package net.coderbot.iris.shaderpack.discovery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ShaderpackDirectoryManagerTest {
	@TempDir Path temp;

	@Test
	void importsNestedFoldersAndPrefersDirectShaders() throws IOException {
		Path source = temp.resolve("shaders");
		Files.createDirectory(source);
		assertFalse(ShaderpackDirectoryManager.findShaderDirectory(source).isPresent());
		Path nested = Files.createDirectories(source.resolve("src/shaders"));
		Files.write(nested.resolve("final.fsh"), new byte[]{42});
		Path root = temp.resolve("packs");
		ShaderpackDirectoryManager manager = new ShaderpackDirectoryManager(root);
		manager.copyPackIntoDirectory("demo", source);
		Path pack = root.resolve("demo");
		Path shaders = ShaderpackDirectoryManager.findShaderDirectory(pack).get();
		assertEquals(pack.resolve("src/shaders"), shaders);
		assertArrayEquals(new byte[]{42}, Files.readAllBytes(shaders.resolve("final.fsh")));
		assertThrows(FileAlreadyExistsException.class, () -> manager.copyPackIntoDirectory("demo", source));
		Path direct = Files.createDirectory(pack.resolve("shaders"));
		assertEquals(direct, ShaderpackDirectoryManager.findShaderDirectory(pack).get());
	}

	@Test
	void rejectsRecursiveImportsAndEscapingNames() throws IOException {
		Path root = Files.createDirectory(temp.resolve("packs"));
		ShaderpackDirectoryManager manager = new ShaderpackDirectoryManager(root);
		assertThrows(IOException.class, () -> manager.copyPackIntoDirectory("demo", temp));
		assertThrows(IOException.class, () -> manager.copyPackIntoDirectory("../escape", root));
		assertFalse(Files.exists(root.resolve("demo")));
	}

	@Test
	void findsNestedShadersInMixedCaseZip() throws IOException {
		Path zip = temp.resolve("test.ZiP");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
			out.putNextEntry(new ZipEntry("wrapper/shaders/final.fsh"));
			out.closeEntry();
		}
		assertTrue(ShaderpackDirectoryManager.isZip(zip));
		Path root = temp.resolve("packs");
		new ShaderpackDirectoryManager(root).copyPackIntoDirectory("import.ZIP", zip);
		assertArrayEquals(Files.readAllBytes(zip), Files.readAllBytes(root.resolve("import.ZIP")));
		try (FileSystem fs = FileSystems.newFileSystem(zip, getClass().getClassLoader())) {
			assertEquals(fs.getPath("/wrapper/shaders"), ShaderpackDirectoryManager.findShaderDirectory(fs.getPath("/")).get());
		}
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void removesPartialImportsWhenEncounteringALink() throws IOException {
		Path root = temp.resolve("packs");
		Path source = Files.createDirectories(temp.resolve("demo/shaders"));
		Files.createSymbolicLink(source.resolve("loop"), source);
		ShaderpackDirectoryManager manager = new ShaderpackDirectoryManager(root);
		assertThrows(IOException.class, () -> manager.copyPackIntoDirectory("demo", source.getParent()));
		assertFalse(Files.exists(root.resolve("demo")));
		assertTrue(Files.isSymbolicLink(source.resolve("loop")));
	}
}
