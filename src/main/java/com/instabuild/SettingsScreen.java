package com.instabuild;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.List;

public class SettingsScreen extends Screen {
	private static final int PER_PAGE = 4;

	private final BuildConfig cfg = BuildConfig.get();
	private List<String> files = List.of();
	private int page = 0;

	public SettingsScreen() {
		super(Component.literal("InstaBuild"));
	}

	@Override
	protected void init() {
		files = StructureFiles.list();
		int pages = Math.max(1, (files.size() + PER_PAGE - 1) / PER_PAGE);
		page = Math.max(0, Math.min(page, pages - 1));

		int cx = this.width / 2;
		int left = cx - 154;
		int wide = 308;
		int col = 152;
		int right = cx + 2;

		// Title + info
		addRenderableWidget(new StringWidget(left, 5, wide, 12,
				Component.literal("InstaBuild - Yapı Ayarları"), this.font));
		addRenderableWidget(new StringWidget(left, 19, wide, 12, infoText(), this.font));

		// File list (one button per file)
		int listY = 34;
		if (files.isEmpty()) {
			addRenderableWidget(new StringWidget(left, listY + 34, wide, 12,
					Component.literal("Klasör boş. Yapı dosyalarını bu pencereye sürükleyip bırak."), this.font));
		}
		int from = page * PER_PAGE;
		int to = Math.min(files.size(), from + PER_PAGE);
		for (int i = from; i < to; i++) {
			String f = files.get(i);
			boolean selected = f.equals(cfg.selectedFile);
			addRenderableWidget(Button.builder(Component.literal((selected ? "» " : "") + f), b -> {
				cfg.selectedFile = f;
				cfg.save();
				rebuildWidgets();
			}).bounds(left, listY + (i - from) * 22, wide, 20).build());
		}

		// Pager
		int pagerY = 122;
		Button prev = Button.builder(Component.literal("<"), b -> {
			page--;
			rebuildWidgets();
		}).bounds(left, pagerY, 40, 16).build();
		prev.active = page > 0;
		addRenderableWidget(prev);

		addRenderableWidget(new StringWidget(cx - 50, pagerY + 2, 100, 12,
				Component.literal("Sayfa " + (page + 1) + "/" + pages), this.font));

		Button next = Button.builder(Component.literal(">"), b -> {
			page++;
			rebuildWidgets();
		}).bounds(left + wide - 40, pagerY, 40, 16).build();
		next.active = page < pages - 1;
		addRenderableWidget(next);

		// Options
		int y = 142;
		addRenderableWidget(Button.builder(Component.literal("Döndür: " + (cfg.rotation * 90) + "°"),
				b -> change(() -> cfg.rotation = (cfg.rotation + 1) & 3)).bounds(left, y, col, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Ayna: " + onOff(cfg.mirror)),
				b -> change(() -> cfg.mirror = !cfg.mirror)).bounds(right, y, col, 20).build());

		y += 21;
		addRenderableWidget(Button.builder(Component.literal("Alanı temizle: " + onOff(cfg.placeAir)),
						b -> change(() -> cfg.placeAir = !cfg.placeAir))
				.tooltip(Tooltip.create(Component.literal(
						"Açıkken yapıdaki boş (hava) alanlar da yerleştirilir; yapının kapladığı alandaki arazi silinir.")))
				.bounds(left, y, col, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Creative'de bedava: " + onOff(cfg.creativeFree)),
						b -> change(() -> cfg.creativeFree = !cfg.creativeFree))
				.tooltip(Tooltip.create(Component.literal(
						"Açıkken creative modda malzeme gerekmez. Survival'da her zaman malzeme gerekir.")))
				.bounds(right, y, col, 20).build());

		y += 21;
		addRenderableWidget(Button.builder(Component.literal("-"),
				b -> change(() -> cfg.yOffset--)).bounds(cx - 74, y, 20, 20).build());
		addRenderableWidget(new StringWidget(cx - 52, y + 4, 104, 12,
				Component.literal("Yükseklik: " + cfg.yOffset), this.font));
		addRenderableWidget(Button.builder(Component.literal("+"),
				b -> change(() -> cfg.yOffset++)).bounds(cx + 54, y, 20, 20).build());

		// Actions
		y += 21;
		addRenderableWidget(Button.builder(Component.literal("Yerleştir (G)"), b -> {
			onClose();
			InstaBuildClient.placeSelected();
		}).bounds(left, y, col, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Malzeme listesi"), b -> {
			onClose();
			if (cfg.selectedFile.isEmpty()) return;
			BuildConfig snapshot = cfg.copy();
			InstaBuildClient.runOnServer(sp -> Placer.showMaterials(sp, snapshot));
		}).bounds(right, y, col, 20).build());

		y += 21;
		addRenderableWidget(Button.builder(Component.literal("Klasörü aç"),
				b -> Util.getPlatform().openPath(StructureFiles.dir())).bounds(left, y, col, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Bitti"), b -> onClose())
				.bounds(right, y, col, 20).build());
	}

	/** Drag and drop: copies supported files into the structures folder. */
	@Override
	public void onFilesDrop(List<Path> paths) {
		if (StructureFiles.importFiles(paths) > 0) {
			rebuildWidgets();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void change(Runnable r) {
		r.run();
		cfg.save();
		rebuildWidgets();
	}

	private static String onOff(boolean v) {
		return v ? "Açık" : "Kapalı";
	}

	private Component infoText() {
		if (cfg.selectedFile.isEmpty()) {
			return Component.literal("Bir yapı seç (dosya yoksa pencereye sürükleyip bırak)");
		}
		try {
			Schematic s = Placer.load(cfg.selectedFile);
			String text = s.sx + "×" + s.sy + "×" + s.sz;
			if (!s.unknown.isEmpty()) text += "  |  bilinmeyen blok türü: " + s.unknown.size();
			return Component.literal(text);
		} catch (Exception e) {
			return Component.literal("Okunamadı: " + e.getMessage()).withStyle(ChatFormatting.RED);
		}
	}
}
