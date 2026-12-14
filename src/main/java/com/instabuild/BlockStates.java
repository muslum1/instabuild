package com.instabuild;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class BlockStates {
	private static Map<String, Block> byName;

	private BlockStates() {}

	private static Map<String, Block> names() {
		if (byName == null) {
			Map<String, Block> m = new HashMap<>();
			for (Block b : BuiltInRegistries.BLOCK) {
				m.put(BuiltInRegistries.BLOCK.getKey(b).toString(), b);
			}
			byName = m;
		}
		return byName;
	}

	/** Parses "minecraft:oak_stairs[facing=north,half=bottom]". Returns null for unknown blocks. */
	public static BlockState parse(String full) {
		String name = full;
		Map<String, String> props = new HashMap<>();
		int br = full.indexOf('[');
		if (br >= 0 && full.endsWith("]")) {
			name = full.substring(0, br);
			String inner = full.substring(br + 1, full.length() - 1);
			for (String kv : inner.split(",")) {
				int eq = kv.indexOf('=');
				if (eq > 0) props.put(kv.substring(0, eq).trim(), kv.substring(eq + 1).trim());
			}
		}
		return build(name, props);
	}

	/** Returns null for unknown blocks. */
	public static BlockState build(String name, Map<String, String> props) {
		if (name.indexOf(':') < 0) name = "minecraft:" + name;
		Block block = names().get(name);
		if (block == null) return null;

		BlockState state = block.defaultBlockState();
		for (Property<?> p : block.getStateDefinition().getProperties()) {
			String v = props.get(p.getName());
			if (v != null) state = apply(state, p, v);
		}
		return state;
	}

	private static <T extends Comparable<T>> BlockState apply(BlockState state, Property<T> p, String value) {
		Optional<T> v = p.getValue(value);
		return v.isPresent() ? state.setValue(p, v.get()) : state;
	}
}
