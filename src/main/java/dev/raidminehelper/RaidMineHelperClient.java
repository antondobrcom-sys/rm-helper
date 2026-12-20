package dev.raidminehelper;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class RaidMineHelperClient implements ClientModInitializer {
	public static final String MOD_ID = "raidminehelper";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Ставится, когда меню закрыли: ждём, пока клавишу меню отпустят, чтобы оно не открылось снова. */
	public static boolean menuSuppress = false;

	private final Map<HelperConfig.Entry, Boolean> down = new IdentityHashMap<>();
	private boolean menuWasDown = false;

	@Override
	public void onInitializeClient() {
		HelperConfig.load();

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null) {
				return;
			}
			long handle = client.getWindow().getHandle();
			HelperConfig cfg = HelperConfig.get();

			// Меню
			boolean menuNow = isDown(handle, cfg.menuKeyObj());
			if (menuSuppress) {
				if (!menuNow) {
					menuSuppress = false;
				}
			} else if (client.currentScreen == null && menuNow && !menuWasDown) {
				client.setScreen(new HelperScreen());
			}
			menuWasDown = menuNow;

			// Бинды предметов
			for (HelperConfig.Entry e : new ArrayList<>(cfg.entries)) {
				boolean now = isDown(handle, e.keyObj());
				boolean was = down.getOrDefault(e, false);
				down.put(e, now);
				if (now && !was && client.currentScreen == null && e.enabled) {
					ItemUser.use(client, e);
				}
			}
		});

		registerCommands();
	}

	public static boolean isDown(long handle, InputUtil.Key key) {
		if (key == null || key.getCode() == GLFW.GLFW_KEY_UNKNOWN) {
			return false;
		}
		if (key.getCategory() == InputUtil.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(handle, key.getCode()) == GLFW.GLFW_PRESS;
		}
		return InputUtil.isKeyPressed(handle, key.getCode());
	}

	private static int openGui(MinecraftClient mc) {
		// send() кладёт задачу в очередь, чтобы чат не закрыл меню сразу после команды
		mc.send(() -> mc.setScreen(new HelperScreen()));
		return 1;
	}

	private void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(ClientCommandManager.literal("rmh")
						.executes(ctx -> openGui(MinecraftClient.getInstance()))
						.then(ClientCommandManager.literal("gui").executes(ctx -> openGui(MinecraftClient.getInstance())))
						.then(ClientCommandManager.literal("list").executes(ctx -> {
							List<HelperConfig.Entry> entries = HelperConfig.get().entries;
							ctx.getSource().sendFeedback(Text.literal("Предметы RM Helper:").formatted(Formatting.GOLD));
							for (int i = 0; i < entries.size(); i++) {
								HelperConfig.Entry e = entries.get(i);
								ctx.getSource().sendFeedback(Text.literal((i + 1) + ". " + e.displayTitle() + " -> " + e.names
										+ (e.items.isEmpty() ? "" : " + " + e.items)));
							}
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommandManager.literal("reload").executes(ctx -> {
							HelperConfig.load();
							ctx.getSource().sendFeedback(Text.literal("Конфиг перезагружен.").formatted(Formatting.GREEN));
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommandManager.literal("scan").executes(ctx -> {
							MinecraftClient mc = MinecraftClient.getInstance();
							if (mc.player == null) {
								return 0;
							}
							PlayerInventory inv = mc.player.getInventory();
							int shown = 0;
							ctx.getSource().sendFeedback(Text.literal("Предметы с кастомным названием в инвентаре:").formatted(Formatting.GOLD));
							for (int i = 0; i < 36; i++) {
								ItemStack s = inv.getStack(i);
								if (ItemUser.hasCustomName(s)) {
									String clean = Formatting.strip(s.getName().getString());
									ctx.getSource().sendFeedback(Text.literal("[" + i + "] \"" + clean + "\" ("
											+ Registries.ITEM.getId(s.getItem()) + ")"));
									shown++;
								}
							}
							if (shown == 0) {
								ctx.getSource().sendFeedback(Text.literal("Таких предметов нет. Возьми в инвентарь предметы сервера и повтори.")
										.formatted(Formatting.GRAY));
							}
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommandManager.literal("name")
								.then(ClientCommandManager.argument("slot", IntegerArgumentType.integer(1, 999))
										.then(ClientCommandManager.argument("text", StringArgumentType.greedyString())
												.executes(ctx -> {
													int slot = IntegerArgumentType.getInteger(ctx, "slot");
													String text = StringArgumentType.getString(ctx, "text");
													List<HelperConfig.Entry> entries = HelperConfig.get().entries;
													if (slot > entries.size()) {
														ctx.getSource().sendFeedback(Text.literal("Нет записи с номером " + slot)
																.formatted(Formatting.RED));
														return 0;
													}
													HelperConfig.Entry e = entries.get(slot - 1);
													e.names = new ArrayList<>();
													for (String part : text.split("[,|]")) {
														if (!part.isBlank()) {
															e.names.add(part.trim());
														}
													}
													HelperConfig.save();
													ctx.getSource().sendFeedback(Text.literal("Готово: " + e.displayTitle() + " -> " + e.names)
															.formatted(Formatting.GREEN));
													return Command.SINGLE_SUCCESS;
												}))))));
	}
}
