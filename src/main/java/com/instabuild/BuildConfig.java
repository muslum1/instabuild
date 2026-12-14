package com.instabuild;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class BuildConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static BuildConfig instance;

	/** File name inside the structures folder. */
	public String selectedFile = "";
	/** 0..3 = 0, 90, 180, 270 degrees clockwise. */
	public int rotation = 0;
	public boolean mirror = false;
	public int yOffset = 0;
	/** If true, air blocks of the structure are placed too (clears the area). */
	public boolean placeAir = false;
	/** If true, creative players build for free. */
	public boolean creativeFree = true;

	public static BuildConfig get() {
		if (instance == null) instance = load();
		return instance;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("instabuild.json");
	}

	private static BuildConfig load() {
		Path p = path();
		if (Files.exists(p)) {
			try (Reader r = Files.newBufferedReader(p)) {
				BuildConfig c = GSON.fromJson(r, BuildConfig.class);
				if (c != null) {
					c.rotation &= 3;
					if (c.selectedFile == null) c.selectedFile = "";
					return c;
				}
			} catch (Exception e) {
				InstaBuildClient.LOGGER.warn("Ayar dosyası okunamadı, varsayılanlar kullanılıyor", e);
			}
		}
		return new BuildConfig();
	}

	public void save() {
		try (Writer w = Files.newBufferedWriter(path())) {
			GSON.toJson(this, w);
		} catch (Exception e) {
			InstaBuildClient.LOGGER.warn("Ayar dosyası kaydedilemedi", e);
		}
	}

	public BuildConfig copy() {
		return GSON.fromJson(GSON.toJson(this), BuildConfig.class);
	}
}
