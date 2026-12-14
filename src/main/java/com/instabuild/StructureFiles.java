package com.instabuild;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public final class StructureFiles {
	private static final String[] EXTENSIONS = {".litematic", ".schem", ".nbt"};

	private StructureFiles() {}

	/** .minecraft/structures */
	public static Path dir() {
		Path d = FabricLoader.getInstance().getGameDir().resolve("structures");
		try {
			Files.createDirectories(d);
		} catch (IOException ignored) {
		}
		return d;
	}

	public static boolean supported(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		for (String e : EXTENSIONS) {
			if (n.endsWith(e)) return true;
		}
		return false;
	}

	public static List<String> list() {
		List<String> out = new ArrayList<>();
		try (Stream<Path> s = Files.list(dir())) {
			s.filter(Files::isRegularFile)
					.map(p -> p.getFileName().toString())
					.filter(StructureFiles::supported)
					.forEach(out::add);
		} catch (IOException ignored) {
		}
		out.sort(String.CASE_INSENSITIVE_ORDER);
		return out;
	}

	/** Resolves a file name inside the structures folder; refuses anything that tries to escape it. */
	public static Path resolve(String name) throws IOException {
		if (name == null || name.isEmpty() || name.contains("/") || name.contains("\\")
				|| name.contains("..") || !supported(name)) {
			throw new IOException("Geçersiz dosya adı");
		}
		Path p = dir().resolve(name);
		if (!Files.isRegularFile(p)) {
			throw new IOException("Dosya bulunamadı: " + name);
		}
		return p;
	}

	/** Copies dropped files into the structures folder. Returns how many were copied. */
	public static int importFiles(List<Path> paths) {
		int count = 0;
		for (Path p : paths) {
			String name = p.getFileName().toString();
			if (!supported(name)) continue;
			try {
				Files.copy(p, dir().resolve(name), StandardCopyOption.REPLACE_EXISTING);
				count++;
			} catch (IOException e) {
				InstaBuildClient.LOGGER.warn("Dosya kopyalanamadı: {}", name, e);
			}
		}
		return count;
	}

	/** Opens the structures folder in the system file manager. */
	public static void openFolder() {
		String dir = dir().toString();
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		try {
			if (os.contains("win")) {
				new ProcessBuilder("explorer.exe", dir).start();
			} else if (os.contains("mac")) {
				new ProcessBuilder("open", dir).start();
			} else {
				new ProcessBuilder("xdg-open", dir).start();
			}
		} catch (IOException e) {
			InstaBuildClient.LOGGER.warn("Klasör açılamadı: {}", dir, e);
		}
	}
}
