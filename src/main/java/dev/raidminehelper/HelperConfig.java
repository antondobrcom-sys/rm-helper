package dev.raidminehelper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.util.InputUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Конфиг: config/raidmine_helper.json (всё можно менять в меню на Right Shift).
 */
public class HelperConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("raidmine_helper.json");
	private static HelperConfig instance = new HelperConfig();

	public static final String UNKNOWN_KEY = "key.keyboard.unknown";

	public static class Entry {
		public String id;
		public String title;
		public boolean enabled = true;
		/** Клавиша в виде translation key, например "key.keyboard.z" или "key.mouse.4". */
		public String key = UNKNOWN_KEY;
		/** Части названия предмета (без цветов и регистра), подходит любая. */
		public List<String> names = new ArrayList<>();
		/** Необязательный фильтр по id предмета, например "minecraft:snowball". */
		public List<String> items = new ArrayList<>();

		public Entry() {
		}

		public Entry(String id, String title, String key, String[] names) {
			this.id = id;
			this.title = title;
			this.key = key;
			this.names = new ArrayList<>(Arrays.asList(names));
		}

		public InputUtil.Key keyObj() {
			return parseKey(key);
		}

		public String displayTitle() {
			return title == null || title.isBlank() ? String.valueOf(id) : title;
		}
	}

	/** Искать предмет и в основном инвентаре, а не только в хотбаре. */
	public boolean searchInventory = true;
	/** Возвращать выбранный слот обратно после использования. */
	public boolean swapBack = true;
	/** Показывать сообщения над хотбаром (предмет не найден, перезарядка). */
	public boolean notify = true;
	/** Клавиша открытия меню. */
	public String menuKey = "key.keyboard.right.shift";
	public List<Entry> entries = new ArrayList<>();

	public InputUtil.Key menuKeyObj() {
		return parseKey(menuKey);
	}

	public static InputUtil.Key parseKey(String translationKey) {
		try {
			return InputUtil.fromTranslationKey(translationKey == null ? UNKNOWN_KEY : translationKey);
		} catch (Exception e) {
			return InputUtil.UNKNOWN_KEY;
		}
	}

	private static HelperConfig defaults() {
		HelperConfig c = new HelperConfig();
		c.entries.add(new Entry("trap", "Трапка", "key.keyboard.z", new String[]{"трапка"}));
		c.entries.add(new Entry("plast", "Пласт", "key.keyboard.x", new String[]{"пласт"}));
		c.entries.add(new Entry("disorient", "Дезориентация", "key.keyboard.c", new String[]{"дезориентация"}));
		c.entries.add(new Entry("dust", "Явная пыль", "key.keyboard.v", new String[]{"явная пыль"}));
		c.entries.add(new Entry("aura", "Божья аура", "key.keyboard.b", new String[]{"божья аура"}));
		c.entries.add(new Entry("tornado", "Огненный смерч", "key.keyboard.n", new String[]{"огненный смерч"}));
		c.entries.add(new Entry("stun", "Стан", "key.keyboard.m", new String[]{"стан"}));
		c.entries.add(new Entry("snow", "Ледяной снежок", "key.keyboard.k", new String[]{"снежок", "снежный ком"}));
		return c;
	}

	public static HelperConfig get() {
		return instance;
	}

	public static void load() {
		try {
			if (Files.exists(PATH)) {
				HelperConfig loaded = GSON.fromJson(Files.readString(PATH, StandardCharsets.UTF_8), HelperConfig.class);
				if (loaded != null && loaded.entries != null) {
					for (Entry e : loaded.entries) {
						if (e.names == null) e.names = new ArrayList<>();
						if (e.items == null) e.items = new ArrayList<>();
						if (e.key == null) e.key = UNKNOWN_KEY;
					}
					if (loaded.menuKey == null) loaded.menuKey = "key.keyboard.right.shift";
					instance = loaded;
					return;
				}
			}
		} catch (Exception e) {
			RaidMineHelperClient.LOGGER.warn("Не удалось прочитать конфиг, использую значения по умолчанию", e);
		}
		instance = defaults();
		save();
	}

	public static void reset() {
		instance = defaults();
		save();
	}

	public static void save() {
		try {
			Files.createDirectories(PATH.getParent());
			Files.writeString(PATH, GSON.toJson(instance), StandardCharsets.UTF_8);
		} catch (IOException e) {
			RaidMineHelperClient.LOGGER.warn("Не удалось сохранить конфиг", e);
		}
	}

	public static Entry find(String id) {
		for (Entry e : instance.entries) {
			if (e.id != null && e.id.equals(id)) {
				return e;
			}
		}
		return null;
	}
}
