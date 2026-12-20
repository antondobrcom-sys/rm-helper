package dev.raidminehelper;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;

import java.util.Locale;

public final class ItemUser {
	private ItemUser() {
	}

	/** Название предмета без цветовых кодов, в нижнем регистре, "ё" -> "е". */
	public static String cleanName(ItemStack stack) {
		String raw = Formatting.strip(stack.getName().getString());
		if (raw == null) {
			return "";
		}
		return cleanName(raw);
	}

	public static String cleanName(String text) {
		return text.toLowerCase(Locale.ROOT).replace('ё', 'е').trim();
	}

	public static boolean matches(ItemStack stack, HelperConfig.Entry entry) {
		if (stack.isEmpty()) {
			return false;
		}

		boolean hasNames = entry.names != null && !entry.names.isEmpty();
		boolean hasItems = entry.items != null && !entry.items.isEmpty();
		if (!hasNames && !hasItems) {
			return false;
		}

		if (hasNames) {
			String name = cleanName(stack);
			boolean ok = false;
			for (String part : entry.names) {
				if (part != null && !part.isBlank() && name.contains(cleanName(part))) {
					ok = true;
					break;
				}
			}
			if (!ok) {
				return false;
			}
		}

		if (hasItems) {
			String id = Registries.ITEM.getId(stack.getItem()).toString();
			for (String item : entry.items) {
				if (item != null && id.equalsIgnoreCase(item.trim())) {
					return true;
				}
			}
			return false;
		}
		return true;
	}

	private static void notice(ClientPlayerEntity player, String text, Formatting color) {
		if (HelperConfig.get().notify) {
			player.sendMessage(Text.literal(text).formatted(color), true);
		}
	}

	public static void use(MinecraftClient mc, HelperConfig.Entry entry) {
		ClientPlayerEntity player = mc.player;
		ClientPlayNetworkHandler net = mc.getNetworkHandler();
		if (player == null || net == null || mc.interactionManager == null || !entry.enabled) {
			return;
		}

		HelperConfig cfg = HelperConfig.get();
		PlayerInventory inv = player.getInventory();

		int found = -1;
		for (int i = 0; i < 9; i++) {
			if (matches(inv.getStack(i), entry)) {
				found = i;
				break;
			}
		}
		if (found < 0 && cfg.searchInventory) {
			for (int i = 9; i < 36; i++) {
				if (matches(inv.getStack(i), entry)) {
					found = i;
					break;
				}
			}
		}

		if (found < 0) {
			notice(player, "Не найдено: " + entry.displayTitle(), Formatting.RED);
			return;
		}

		if (player.getItemCooldownManager().isCoolingDown(inv.getStack(found))) {
			notice(player, "Перезарядка: " + entry.displayTitle(), Formatting.YELLOW);
			return;
		}

		int old = inv.selectedSlot;

		if (found < 9) {
			boolean switched = found != old;
			if (switched) {
				inv.selectedSlot = found;
				net.sendPacket(new UpdateSelectedSlotC2SPacket(found));
			}
			mc.interactionManager.interactItem(player, Hand.MAIN_HAND);
			if (switched && cfg.swapBack) {
				inv.selectedSlot = old;
				net.sendPacket(new UpdateSelectedSlotC2SPacket(old));
			}
		} else {
			int syncId = player.playerScreenHandler.syncId;
			// Слоты основного инвентаря 9..35 в обработчике игрока совпадают с индексами инвентаря.
			mc.interactionManager.clickSlot(syncId, found, old, SlotActionType.SWAP, player);
			mc.interactionManager.interactItem(player, Hand.MAIN_HAND);
			if (cfg.swapBack) {
				mc.interactionManager.clickSlot(syncId, found, old, SlotActionType.SWAP, player);
			}
		}
	}

	public static boolean hasCustomName(ItemStack stack) {
		return !stack.isEmpty() && stack.contains(DataComponentTypes.CUSTOM_NAME);
	}
}
