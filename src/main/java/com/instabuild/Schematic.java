package com.instabuild;

import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/**
 * A loaded structure. Palette index 0 is always air.
 * Block index = x + z * sx + y * sx * sz.
 */
public final class Schematic {
	public final int sx;
	public final int sy;
	public final int sz;
	public final BlockState[] palette;
	public final int[] data;
	/** Block names from the file that don't exist in this game (replaced by air). */
	public final Set<String> unknown;

	public Schematic(int sx, int sy, int sz, BlockState[] palette, int[] data, Set<String> unknown) {
		this.sx = sx;
		this.sy = sy;
		this.sz = sz;
		this.palette = palette;
		this.data = data;
		this.unknown = unknown;
	}

	public BlockState get(int x, int y, int z) {
		return palette[data[x + z * sx + y * sx * sz]];
	}
}
