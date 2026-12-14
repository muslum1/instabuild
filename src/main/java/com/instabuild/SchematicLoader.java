package com.instabuild;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class SchematicLoader {
	public static final long MAX_VOLUME = 16_000_000L;

	private SchematicLoader() {}

	public static Schematic load(Path path) throws IOException {
		String n = path.getFileName().toString().toLowerCase(Locale.ROOT);
		CompoundTag root = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
		if (n.endsWith(".litematic")) return litematic(root);
		if (n.endsWith(".schem")) return sponge(root);
		if (n.endsWith(".nbt")) return vanilla(root);
		throw new IOException("Desteklenmeyen dosya türü");
	}

	// ------------------------------------------------------------------ helpers

	/** Palette under construction. Index 0 is always air. */
	private static final class Pal {
		final List<BlockState> states = new ArrayList<>();
		final Set<String> unknown = new TreeSet<>();

		Pal() {
			states.add(Blocks.AIR.defaultBlockState());
		}

		int add(BlockState s, String name) {
			if (s == null) {
				unknown.add(name);
				return 0;
			}
			if (s.isAir() || s.is(Blocks.STRUCTURE_VOID)) return 0;
			states.add(s);
			return states.size() - 1;
		}

		Schematic build(int sx, int sy, int sz, int[] data) {
			return new Schematic(sx, sy, sz, states.toArray(new BlockState[0]), data, unknown);
		}
	}

	private static void checkSize(int sx, int sy, int sz) throws IOException {
		if (sx <= 0 || sy <= 0 || sz <= 0) throw new IOException("Geçersiz yapı boyutu");
		if ((long) sx * sy * sz > MAX_VOLUME) {
			throw new IOException("Yapı çok büyük (" + sx + "×" + sy + "×" + sz + ")");
		}
	}

	private static Map<String, String> props(CompoundTag t) {
		Map<String, String> m = new HashMap<>();
		for (String k : t.keySet()) m.put(k, t.getStringOr(k, ""));
		return m;
	}

	// ------------------------------------------------------------------ vanilla .nbt

	private static Schematic vanilla(CompoundTag root) throws IOException {
		ListTag size = root.getListOrEmpty("size");
		int sx = size.getIntOr(0, 0);
		int sy = size.getIntOr(1, 0);
		int sz = size.getIntOr(2, 0);
		checkSize(sx, sy, sz);

		ListTag paletteTag = root.getListOrEmpty("palette");
		if (paletteTag.isEmpty()) {
			ListTag palettes = root.getListOrEmpty("palettes");
			if (!palettes.isEmpty()) paletteTag = palettes.getListOrEmpty(0);
		}

		Pal pal = new Pal();
		int[] map = new int[paletteTag.size()];
		for (int i = 0; i < map.length; i++) {
			CompoundTag e = paletteTag.getCompoundOrEmpty(i);
			String name = e.getStringOr("Name", "minecraft:air");
			map[i] = pal.add(BlockStates.build(name, props(e.getCompoundOrEmpty("Properties"))), name);
		}

		int[] data = new int[sx * sy * sz];
		ListTag blocks = root.getListOrEmpty("blocks");
		for (int i = 0; i < blocks.size(); i++) {
			CompoundTag b = blocks.getCompoundOrEmpty(i);
			ListTag pos = b.getListOrEmpty("pos");
			int x = pos.getIntOr(0, 0);
			int y = pos.getIntOr(1, 0);
			int z = pos.getIntOr(2, 0);
			int st = b.getIntOr("state", 0);
			if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz) continue;
			if (st < 0 || st >= map.length) continue;
			data[x + z * sx + y * sx * sz] = map[st];
		}
		return pal.build(sx, sy, sz, data);
	}

	// ------------------------------------------------------------------ Sponge .schem (v2 + v3)

	private static Schematic sponge(CompoundTag root) throws IOException {
		CompoundTag s = root.contains("Schematic") ? root.getCompoundOrEmpty("Schematic") : root;
		int version = s.getIntOr("Version", 2);
		int sx = s.getShortOr("Width", (short) 0) & 0xFFFF;
		int sy = s.getShortOr("Height", (short) 0) & 0xFFFF;
		int sz = s.getShortOr("Length", (short) 0) & 0xFFFF;
		checkSize(sx, sy, sz);

		CompoundTag palTag;
		byte[] bytes;
		if (version >= 3) {
			CompoundTag blocks = s.getCompoundOrEmpty("Blocks");
			palTag = blocks.getCompoundOrEmpty("Palette");
			bytes = blocks.getByteArray("Data").orElse(new byte[0]);
		} else {
			palTag = s.getCompoundOrEmpty("Palette");
			bytes = s.getByteArray("BlockData").orElse(new byte[0]);
		}

		int max = 0;
		for (String k : palTag.keySet()) max = Math.max(max, palTag.getIntOr(k, 0));

		Pal pal = new Pal();
		int[] map = new int[max + 1];
		for (String k : palTag.keySet()) {
			map[palTag.getIntOr(k, 0)] = pal.add(BlockStates.parse(k), k);
		}

		int volume = sx * sy * sz;
		int[] data = new int[volume];
		int idx = 0;
		int i = 0;
		while (i < bytes.length && idx < volume) {
			int value = 0;
			int shift = 0;
			while (i < bytes.length) {
				byte b = bytes[i++];
				value |= (b & 0x7F) << shift;
				if ((b & 0x80) == 0) break;
				shift += 7;
			}
			data[idx++] = (value >= 0 && value < map.length) ? map[value] : 0;
		}
		return pal.build(sx, sy, sz, data);
	}

	// ------------------------------------------------------------------ Litematica .litematic

	private static Schematic litematic(CompoundTag root) throws IOException {
		CompoundTag regions = root.getCompoundOrEmpty("Regions");
		if (regions.keySet().isEmpty()) throw new IOException("Dosyada bölge bulunamadı");

		// Pass 1: overall bounds of all regions.
		int gx0 = Integer.MAX_VALUE, gy0 = Integer.MAX_VALUE, gz0 = Integer.MAX_VALUE;
		int gx1 = Integer.MIN_VALUE, gy1 = Integer.MIN_VALUE, gz1 = Integer.MIN_VALUE;
		for (String name : regions.keySet()) {
			CompoundTag r = regions.getCompoundOrEmpty(name);
			CompoundTag p = r.getCompoundOrEmpty("Position");
			CompoundTag sz = r.getCompoundOrEmpty("Size");
			int w = sz.getIntOr("x", 0), h = sz.getIntOr("y", 0), l = sz.getIntOr("z", 0);
			if (w == 0 || h == 0 || l == 0) continue;
			int minX = p.getIntOr("x", 0) + (w < 0 ? w + 1 : 0);
			int minY = p.getIntOr("y", 0) + (h < 0 ? h + 1 : 0);
			int minZ = p.getIntOr("z", 0) + (l < 0 ? l + 1 : 0);
			gx0 = Math.min(gx0, minX);
			gy0 = Math.min(gy0, minY);
			gz0 = Math.min(gz0, minZ);
			gx1 = Math.max(gx1, minX + Math.abs(w) - 1);
			gy1 = Math.max(gy1, minY + Math.abs(h) - 1);
			gz1 = Math.max(gz1, minZ + Math.abs(l) - 1);
		}
		if (gx0 == Integer.MAX_VALUE) throw new IOException("Dosyadaki bölgeler boş");

		int sx = gx1 - gx0 + 1;
		int sy = gy1 - gy0 + 1;
		int sz = gz1 - gz0 + 1;
		checkSize(sx, sy, sz);

		Pal pal = new Pal();
		int[] data = new int[sx * sy * sz];

		// Pass 2: fill blocks.
		for (String name : regions.keySet()) {
			CompoundTag r = regions.getCompoundOrEmpty(name);
			CompoundTag p = r.getCompoundOrEmpty("Position");
			CompoundTag s = r.getCompoundOrEmpty("Size");
			int w = s.getIntOr("x", 0), h = s.getIntOr("y", 0), l = s.getIntOr("z", 0);
			if (w == 0 || h == 0 || l == 0) continue;
			int aw = Math.abs(w), ah = Math.abs(h), al = Math.abs(l);
			int minX = p.getIntOr("x", 0) + (w < 0 ? w + 1 : 0);
			int minY = p.getIntOr("y", 0) + (h < 0 ? h + 1 : 0);
			int minZ = p.getIntOr("z", 0) + (l < 0 ? l + 1 : 0);

			ListTag palTag = r.getListOrEmpty("BlockStatePalette");
			int[] map = new int[palTag.size()];
			for (int i = 0; i < map.length; i++) {
				CompoundTag e = palTag.getCompoundOrEmpty(i);
				String bn = e.getStringOr("Name", "minecraft:air");
				map[i] = pal.add(BlockStates.build(bn, props(e.getCompoundOrEmpty("Properties"))), bn);
			}
			if (map.length == 0) continue;

			long[] states = r.getLongArray("BlockStates").orElse(new long[0]);
			int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(map.length - 1));
			long mask = (1L << bits) - 1L;

			for (int y = 0; y < ah; y++) {
				for (int z = 0; z < al; z++) {
					for (int x = 0; x < aw; x++) {
						int index = (y * al + z) * aw + x;
						int local = readBits(states, index, bits, mask);
						if (local < 0 || local >= map.length) continue;
						int g = map[local];
						if (g == 0) continue;
						int gx = minX - gx0 + x;
						int gy = minY - gy0 + y;
						int gz = minZ - gz0 + z;
						data[gx + gz * sx + gy * sx * sz] = g;
					}
				}
			}
		}
		return pal.build(sx, sy, sz, data);
	}

	/** Reads one packed value; entries may span two longs (Litematica style). */
	private static int readBits(long[] arr, long index, int bits, long mask) {
		long startOffset = index * bits;
		int startArr = (int) (startOffset >> 6);
		int endArr = (int) (((index + 1) * bits - 1) >> 6);
		int startBit = (int) (startOffset & 63L);
		if (startArr >= arr.length) return 0;
		if (startArr == endArr) {
			return (int) ((arr[startArr] >>> startBit) & mask);
		}
		if (endArr >= arr.length) return 0;
		int endOffset = 64 - startBit;
		return (int) (((arr[startArr] >>> startBit) | (arr[endArr] << endOffset)) & mask);
	}
}
