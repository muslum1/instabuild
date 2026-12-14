package com.instabuild;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;
import java.util.function.Consumer;

public class InstaBuildClient implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("instabuild");

	/** How far (in blocks) the player can aim when placing a structure. */
	private static final double REACH = 64.0;

	private static KeyMapping openKey;
	private static KeyMapping placeKey;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath("instabuild", "main"));

		openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.instabuild.open", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, category));
		placeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.instabuild.place", InputConstants.Type.KEYBOARD, InputConstants.KEY_G, category));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (openKey.consumeClick()) {
				if (mc.player != null) {
					mc.gui.setScreen(new SettingsScreen());
				}
			}
			while (placeKey.consumeClick()) {
				if (mc.player != null) {
					placeSelected();
				}
			}
		});
	}

	/** Places the selected structure at the block the player is looking at. */
	public static void placeSelected() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;

		BuildConfig cfg = BuildConfig.get().copy();
		if (cfg.selectedFile.isEmpty()) {
			say(mc, "Önce B tuşuyla menüyü aç ve bir yapı seç.", ChatFormatting.YELLOW);
			return;
		}

		HitResult hit = mc.player.pick(REACH, 1.0F, false);
		if (!(hit instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
			say(mc, "Yerleştirmek için bir bloğa bak.", ChatFormatting.YELLOW);
			return;
		}
		BlockPos target = bhr.getBlockPos().relative(bhr.getDirection());

		runOnServer(sp -> Placer.place(sp, cfg, target));
	}

	/** Runs something on the integrated server thread with the local player's server-side entity. */
	public static void runOnServer(Consumer<ServerPlayer> action) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;

		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null) {
			say(mc, "Bu mod şu an sadece tek oyunculu dünyada çalışır.", ChatFormatting.RED);
			return;
		}

		UUID id = mc.player.getUUID();
		server.execute(() -> {
			ServerPlayer sp = server.getPlayerList().getPlayer(id);
			if (sp != null) action.accept(sp);
		});
	}

	private static void say(Minecraft mc, String text, ChatFormatting color) {
		if (mc.player != null) {
			mc.player.sendSystemMessage(Component.literal(text).withStyle(color));
		}
	}
}
