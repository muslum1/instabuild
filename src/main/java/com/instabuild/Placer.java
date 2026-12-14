package com.instabuild;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Placer {
	private static final int MAIN_SLOTS = 36;
	/** No neighbour updates while building, so attached blocks don't pop off half-built. */
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private static String cacheKey;
	private static Schematic cached;

	private Placer() {}

	// ------------------------------------------------------------------ loading (cached)

	public static synchronized Schematic load(String name) throws IOException {
		Path p = StructureFiles.resolve(name);
		String key = name + "|" + Files.getLastModifiedTime(p).toMillis() + "|" + Files.size(p);
		if (key.equals(cacheKey) && cached != null) return cached;
		Schematic s = SchematicLoader.load(p);
		cacheKey = key;
		cached = s;
		return s;
	}

	// ------------------------------------------------------------------ placement plan

	private interface Visitor {
		void visit(BlockPos pos, BlockState state);
	}

	/** Maps the structure's cells to world positions (rotation, mirror, centred on the target). */
	private static final class Plan {
		final Schematic sch;
		final ServerLevel level;
		final boolean placeAir;
		final int r;
		final boolean m;
		final BlockState[] tp;
		final boolean[] air;
		final int offX;
		final int offZ;
		final int baseY;

		Plan(Schematic sch, BuildConfig cfg, BlockPos target, ServerLevel level) {
			this.sch = sch;
			this.level = level;
			this.placeAir = cfg.placeAir;
			this.r = cfg.rotation & 3;
			this.m = cfg.mirror;

			Rotation rot = switch (r) {
				case 1 -> Rotation.CLOCKWISE_90;
				case 2 -> Rotation.CLOCKWISE_180;
				case 3 -> Rotation.COUNTERCLOCKWISE_90;
				default -> Rotation.NONE;
			};
			Mirror mir = m ? Mirror.FRONT_BACK : Mirror.NONE;

			tp = new BlockState[sch.palette.length];
			air = new boolean[sch.palette.length];
			for (int i = 0; i < tp.length; i++) {
				tp[i] = sch.palette[i].mirror(mir).rotate(rot);
				air[i] = sch.palette[i].isAir();
			}

			int[][] corners = {{0, 0}, {sch.sx - 1, 0}, {0, sch.sz - 1}, {sch.sx - 1, sch.sz - 1}};
			int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
			int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
			for (int[] c : corners) {
				int tx = rx(c[0], c[1], r, m);
				int tz = rz(c[0], c[1], r, m);
				minX = Math.min(minX, tx);
				maxX = Math.max(maxX, tx);
				minZ = Math.min(minZ, tz);
				maxZ = Math.max(maxZ, tz);
			}
			this.offX = target.getX() - Math.floorDiv(minX + maxX, 2);
			this.offZ = target.getZ() - Math.floorDiv(minZ + maxZ, 2);
			this.baseY = target.getY() + cfg.yOffset;
		}

		/** Visits every block that would change, bottom layer first. The BlockPos is reused. */
		void run(Visitor v) {
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			int minY = level.getMinY();
			int maxY = level.getMaxY();
			for (int y = 0; y < sch.sy; y++) {
				int wy = baseY + y;
				for (int z = 0; z < sch.sz; z++) {
					for (int x = 0; x < sch.sx; x++) {
						int pi = sch.data[x + z * sch.sx + y * sch.sx * sch.sz];
						if (air[pi] && !placeAir) continue;
						if (wy < minY || wy > maxY) continue;
						pos.set(offX + rx(x, z, r, m), wy, offZ + rz(x, z, r, m));
						BlockState st = tp[pi];
						if (level.getBlockState(pos) == st) continue;
						v.visit(pos, st);
					}
				}
			}
		}
	}

	private static int rx(int x, int z, int r, boolean mirror) {
		int mx = mirror ? -x : x;
		return switch (r) {
			case 1 -> -z;
			case 2 -> -mx;
			case 3 -> z;
			default -> mx;
		};
	}

	private static int rz(int x, int z, int r, boolean mirror) {
		int mx = mirror ? -x : x;
		return switch (r) {
			case 1 -> mx;
			case 2 -> -z;
			case 3 -> -mx;
			default -> z;
		};
	}

	// ------------------------------------------------------------------ materials

	/** How many items one block state costs. */
	static int cost(BlockState s) {
		if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
				&& s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) return 0;
		if (s.hasProperty(BlockStateProperties.BED_PART)
				&& s.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) return 0;
		if (s.hasProperty(BlockStateProperties.SLAB_TYPE)
				&& s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) return 2;
		if (s.hasProperty(BlockStateProperties.LAYERS)) return s.getValue(BlockStateProperties.LAYERS);
		if (s.hasProperty(BlockStateProperties.CANDLES)) return s.getValue(BlockStateProperties.CANDLES);
		if (s.hasProperty(BlockStateProperties.PICKLES)) return s.getValue(BlockStateProperties.PICKLES);
		if (s.hasProperty(BlockStateProperties.EGGS)) return s.getValue(BlockStateProperties.EGGS);
		return 1;
	}

	private static int count(ServerPlayer player, Item item) {
		Inventory inv = player.getInventory();
		int total = 0;
		int n = Math.min(MAIN_SLOTS, inv.getContainerSize());
		for (int i = 0; i < n; i++) {
			ItemStack st = inv.getItem(i);
			if (!st.isEmpty() && st.is(item)) total += st.getCount();
		}
		return total;
	}

	private static void consume(ServerPlayer player, Map<Item, Integer> need) {
		Inventory inv = player.getInventory();
		int n = Math.min(MAIN_SLOTS, inv.getContainerSize());
		for (Map.Entry<Item, Integer> e : need.entrySet()) {
			int remaining = e.getValue();
			for (int i = 0; i < n && remaining > 0; i++) {
				ItemStack st = inv.getItem(i);
				if (st.isEmpty() || !st.is(e.getKey())) continue;
				int take = Math.min(st.getCount(), remaining);
				st.shrink(take);
				remaining -= take;
			}
		}
		inv.setChanged();
		player.containerMenu.broadcastChanges();
	}

	// ------------------------------------------------------------------ main entry points

	public static void place(ServerPlayer player, BuildConfig cfg, BlockPos target) {
		Schematic sch;
		try {
			sch = load(cfg.selectedFile);
		} catch (Exception e) {
			tell(player, "Yapı yüklenemedi: " + e.getMessage(), ChatFormatting.RED);
			return;
		}

		ServerLevel level = (ServerLevel) player.level();
		boolean free = cfg.creativeFree && player.isCreative();
		Plan plan = new Plan(sch, cfg, target, level);

		// Pass 1: what do we need?
		Map<Item, Integer> need = new LinkedHashMap<>();
		int[] c = new int[2]; // 0 = placeable, 1 = skipped (block has no item)
		plan.run((p, st) -> {
			if (st.isAir() || free) {
				c[0]++;
				return;
			}
			Item it = st.getBlock().asItem();
			if (it == Items.AIR) {
				c[1]++;
				return;
			}
			need.merge(it, cost(st), Integer::sum);
			c[0]++;
		});

		if (c[0] == 0) {
			tell(player, "Yerleştirilecek bir şey yok (her şey zaten yerinde ya da yapı boş).", ChatFormatting.YELLOW);
			return;
		}

		if (!free) {
			record Lack(Item item, int need, int have) {}
			List<Lack> missing = new ArrayList<>();
			for (Map.Entry<Item, Integer> e : need.entrySet()) {
				if (e.getValue() <= 0) continue;
				int have = count(player, e.getKey());
				if (have < e.getValue()) missing.add(new Lack(e.getKey(), e.getValue(), have));
			}
			if (!missing.isEmpty()) {
				missing.sort(Comparator.comparingInt((Lack l) -> l.have() - l.need()));
				tell(player, "Malzeme eksik (" + missing.size() + " tür), yapı kurulmadı:", ChatFormatting.RED);
				int shown = Math.min(8, missing.size());
				for (int i = 0; i < shown; i++) {
					Lack l = missing.get(i);
					MutableComponent line = Component.literal("  " + (l.need() - l.have()) + "× eksik: ")
							.append(new ItemStack(l.item()).getHoverName());
					player.sendSystemMessage(line.withStyle(ChatFormatting.RED));
				}
				if (missing.size() > shown) {
					tell(player, "  ...ve " + (missing.size() - shown) + " tür daha", ChatFormatting.GRAY);
				}
				return;
			}
			consume(player, need);
		}

		// Pass 2: build.
		int[] placed = new int[1];
		plan.run((p, st) -> {
			if (!free && !st.isAir() && st.getBlock().asItem() == Items.AIR) return;
			if (level.setBlock(p, st, FLAGS)) placed[0]++;
		});

		StringBuilder msg = new StringBuilder("Yapı kuruldu: " + placed[0] + " blok.");
		if (c[1] > 0) msg.append(" ").append(c[1]).append(" blok item'ı olmadığı için atlandı.");
		if (!sch.unknown.isEmpty()) msg.append(" Bilinmeyen blok türü: ").append(sch.unknown.size()).append(".");
		tell(player, msg.toString(), ChatFormatting.GREEN);
	}

	/** Prints the full material list of the selected structure with how much the player has. */
	public static void showMaterials(ServerPlayer player, BuildConfig cfg) {
		Schematic sch;
		try {
			sch = load(cfg.selectedFile);
		} catch (Exception e) {
			tell(player, "Yapı yüklenemedi: " + e.getMessage(), ChatFormatting.RED);
			return;
		}

		Map<Item, Integer> need = new HashMap<>();
		int noItem = 0;
		for (int y = 0; y < sch.sy; y++) {
			for (int z = 0; z < sch.sz; z++) {
				for (int x = 0; x < sch.sx; x++) {
					BlockState st = sch.get(x, y, z);
					if (st.isAir()) continue;
					Item it = st.getBlock().asItem();
					if (it == Items.AIR) {
						noItem++;
						continue;
					}
					need.merge(it, cost(st), Integer::sum);
				}
			}
		}

		List<Map.Entry<Item, Integer>> entries = new ArrayList<>(need.entrySet());
		entries.removeIf(e -> e.getValue() <= 0);
		entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

		tell(player, cfg.selectedFile + " için gereken malzemeler (" + entries.size() + " tür):", ChatFormatting.AQUA);
		int shown = Math.min(15, entries.size());
		for (int i = 0; i < shown; i++) {
			Map.Entry<Item, Integer> e = entries.get(i);
			int have = count(player, e.getKey());
			MutableComponent line = Component.literal("  " + e.getValue() + "× ")
					.append(new ItemStack(e.getKey()).getHoverName())
					.append(Component.literal(" (sende: " + have + ")"));
			player.sendSystemMessage(line.withStyle(have >= e.getValue() ? ChatFormatting.GREEN : ChatFormatting.RED));
		}
		if (entries.size() > shown) {
			tell(player, "  ...ve " + (entries.size() - shown) + " tür daha", ChatFormatting.GRAY);
		}
		if (noItem > 0) {
			tell(player, "  " + noItem + " blok item'ı olmadığı için survival'da kurulamaz (su, ateş vb.).", ChatFormatting.GRAY);
		}
	}

	private static void tell(ServerPlayer player, String text, ChatFormatting color) {
		player.sendSystemMessage(Component.literal(text).withStyle(color));
	}
}
