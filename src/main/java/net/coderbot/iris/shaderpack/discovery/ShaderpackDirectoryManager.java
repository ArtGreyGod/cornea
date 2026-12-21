package net.coderbot.iris.shaderpack.discovery;

import net.coderbot.iris.Iris;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ShaderpackDirectoryManager {
	private final Path root;

	public ShaderpackDirectoryManager(Path root) {
		this.root = root;
	}

	public void copyPackIntoDirectory(String name, Path source) throws IOException {
		Path target = root.resolve(name);
		if (target.getFileName() == null || !name.equals(target.getFileName().toString())
				|| name.equals(".") || name.equals("..")) {
			throw new IOException("Invalid shader pack name: " + name);
		}
		Files.createDirectories(root);
		if (Files.exists(target)) {
			throw new FileAlreadyExistsException(target.toString());
		}
		if (Files.isDirectory(source) && root.toRealPath().startsWith(source.toRealPath())) {
			throw new IOException("Cannot import a folder into itself");
		}

		// Files.walk visits parents first. Roll back only entries created by this import.
		Deque<Path> created = new ArrayDeque<>();
		try (Stream<Path> paths = Files.walk(source)) {
			Iterator<Path> entries = paths.iterator();
			while (entries.hasNext()) {
				Path entry = entries.next();
				if (Files.isSymbolicLink(entry)) {
					throw new IOException("Cannot import symbolic link: " + entry);
				}
				Path destination = target.resolve(source.relativize(entry));
				if (Files.isDirectory(entry)) {
					created.push(Files.createDirectory(destination));
				} else {
					// Register the file before writing so a failed transfer is rolled back too.
					try (OutputStream output = Files.newOutputStream(destination, StandardOpenOption.CREATE_NEW)) {
						created.push(destination);
						Files.copy(entry, output);
					}
				}
			}
		} catch (IOException | UncheckedIOException failure) {
			IOException error = failure instanceof UncheckedIOException
				? ((UncheckedIOException) failure).getCause() : (IOException) failure;
			for (Path entry : created) {
				try {
					Files.deleteIfExists(entry);
				} catch (IOException cleanup) {
					error.addSuppressed(cleanup);
				}
			}
			throw error;
		}
	}

	public static boolean isZip(Path pack) {
		return pack.toString().toLowerCase(Locale.ROOT).endsWith(".zip");
	}

	public static Optional<Path> findShaderDirectory(Path root) throws IOException {
		Path direct = root.resolve("shaders");
		if (Files.isDirectory(direct)) {
			return Optional.of(direct);
		}
		try (Stream<Path> paths = Files.walk(root)) {
			return paths.filter(path -> !path.equals(root) && path.endsWith("shaders"))
				.filter(Files::isDirectory).findFirst();
		} catch (UncheckedIOException e) {
			throw e.getCause();
		}
	}

	public Collection<String> enumerate() throws IOException {
		// Make sure the list is sorted since not all OSes sort the list of files in the directory.
		// Case-insensitive sorting is the most intuitive for the user, but we then sort naturally
		// afterwards so that we don't alternate cases weirdly in the sorted list.
		//
		// We also ignore chat formatting characters when sorting - some shader packs include chat
		// formatting in the file name so that they have fancy text when displayed in the shaders list.
		Comparator<String> baseComparator = String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder());
		Comparator<String> comparator = (a, b) -> {
			a = removeFormatting(a);
			b = removeFormatting(b);

			return baseComparator.compare(a, b);
		};

		try (Stream<Path> list = Files.list(root)) {
			return list.filter(Iris::isValidToShowPack)
				.map(path -> path.getFileName().toString())
				.sorted(comparator).collect(Collectors.toList());
		}
	}

	/**
	 * Straightforward method to use section-sign based chat formatting from a String
	 */
	private static String removeFormatting(String formatted) {
		char[] original = formatted.toCharArray();
		char[] cleaned = new char[original.length];
		int c = 0;

		for (int i = 0; i < original.length; i++) {
			// check if it's a section sign
			if (original[i] == '\u00a7') {
				i++;
			} else {
				cleaned[c++] = original[i];
			}
		}

		return new String(cleaned, 0, c);
	}

	public URI getDirectoryUri() {
		return root.toUri();
	}
}
