package dev.raidminehelper;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Меню настроек (открывается на Right Shift).
 */
public class HelperScreen extends Screen {
	private static final int C_DIM = 0x99000000;
	private static final int C_PANEL = 0xF0171720;
	private static final int C_ROW = 0xFF22222E;
	private static final int C_ROW_ALT = 0xFF1C1C27;
	private static final int C_ACCENT = 0xFF8B5CF6;
	private static final int C_BTN = 0xFF2C2C3C;
	private static final int C_BTN_HOVER = 0xFF3C3C56;
	private static final int C_BTN_ACTIVE = 0xFF6D45C9;
	private static final int C_ON = 0xFF1F6B3A;
	private static final int C_OFF = 0xFF5A2A2A;
	private static final int C_DEL = 0xFF7A2E2E;
	private static final int C_DEL_HOVER = 0xFFA33A3A;
	private static final int C_TEXT = 0xFFFFFFFF;
	private static final int C_MUTED = 0xFF9CA3AF;

	private static final int ROW_H = 22;
	private static final int TOGGLE_W = 30;
	private static final int KEY_W = 62;
	private static final int DEL_W = 14;
	private static final int GAP = 4;

	private static class Row {
		HelperConfig.Entry entry;
		TextFieldWidget title;
		TextFieldWidget names;
		TextFieldWidget items;
		int y;
		boolean visible;
	}

	private static class Btn {
		int x, y, w, h;
		Supplier<String> label;
		Runnable action;
		boolean isReset;
		boolean active;
	}

	private final List<Row> rows = new ArrayList<>();
	private final List<Btn> buttons = new ArrayList<>();

	private int scrollRow = 0;
	private int visibleRows = 1;
	private HelperConfig.Entry listening = null;
	private boolean listeningMenu = false;
	private boolean resetArmed = false;

	private int px, py, pw, ph, listTop, listBottom;
	private int colToggleX, colTitleX, colNamesX, colItemsX, colKeyX, colDelX;
	private int titleW, namesW, itemsW;

	public HelperScreen() {
		super(Text.literal("RM Helper"));
	}

	@Override
	protected void init() {
		rebuild();
	}

	private void rebuild() {
		clearChildren();
		rows.clear();
		buttons.clear();

		HelperConfig cfg = HelperConfig.get();

		pw = Math.min(width - 20, 480);
		ph = Math.min(height - 20, 320);
		px = (width - pw) / 2;
		py = (height - ph) / 2;

		listTop = py + 44;
		int avail = (py + ph - 56) - listTop;
		visibleRows = Math.max(1, (avail - 3) / ROW_H);
		listBottom = listTop + 3 + visibleRows * ROW_H;

		int inner = pw - 16 - 6;
		int x0 = px + 8;
		int rem = inner - TOGGLE_W - KEY_W - DEL_W - GAP * 5;
		titleW = (int) (rem * 0.22);
		namesW = (int) (rem * 0.42);
		itemsW = rem - titleW - namesW;
		colToggleX = x0;
		colTitleX = colToggleX + TOGGLE_W + GAP;
		colNamesX = colTitleX + titleW + GAP;
		colItemsX = colNamesX + namesW + GAP;
		colKeyX = colItemsX + itemsW + GAP;
		colDelX = colKeyX + KEY_W + GAP;

		for (HelperConfig.Entry e : cfg.entries) {
			Row r = new Row();
			r.entry = e;
			r.title = field(colTitleX, titleW, e.displayTitle(), 40, s -> e.title = s);
			r.names = field(colNamesX, namesW, String.join(", ", e.names), 160, s -> e.names = split(s));
			r.items = field(colItemsX, itemsW, String.join(", ", e.items), 160, s -> e.items = split(s));
			rows.add(r);
		}

		int maxScroll = Math.max(0, rows.size() - visibleRows);
		scrollRow = Math.max(0, Math.min(scrollRow, maxScroll));

		// Нижние кнопки
		int bh = 18;
		int by1 = py + ph - 48;
		int by2 = py + ph - 26;
		int bw4 = (pw - 16 - GAP * 3) / 4;
		addBtn(x0, by1, bw4, bh, () -> "+ Добавить", this::addEntry, false);
		addBtn(x0 + (bw4 + GAP), by1, bw4, bh, () -> "Инвентарь: " + onOff(cfg.searchInventory),
				() -> cfg.searchInventory = !cfg.searchInventory, false);
		addBtn(x0 + (bw4 + GAP) * 2, by1, bw4, bh, () -> "Слот назад: " + onOff(cfg.swapBack),
				() -> cfg.swapBack = !cfg.swapBack, false);
		addBtn(x0 + (bw4 + GAP) * 3, by1, bw4, bh, () -> "Сообщения: " + onOff(cfg.notify),
				() -> cfg.notify = !cfg.notify, false);

		int bw3 = (pw - 16 - GAP * 2) / 3;
		Btn menuBtn = addBtn(x0, by2, bw3, bh,
				() -> listeningMenu ? "Нажми клавишу..." : "Клавиша меню: " + keyName(cfg.menuKeyObj()),
				() -> {
					listeningMenu = true;
					listening = null;
				}, false);
		menuBtn.active = false;
		addBtn(x0 + bw3 + GAP, by2, bw3, bh, () -> resetArmed ? "Точно сбросить?" : "Сбросить всё", () -> {
			if (resetArmed) {
				resetArmed = false;
				listening = null;
				listeningMenu = false;
				scrollRow = 0;
				HelperConfig.reset();
				rebuild();
			} else {
				resetArmed = true;
			}
		}, true);
		addBtn(x0 + (bw3 + GAP) * 2, by2, bw3, bh, () -> "Готово", this::close, false);
	}

	private TextFieldWidget field(int x, int w, String text, int max, Consumer<String> onChange) {
		TextFieldWidget f = new TextFieldWidget(textRenderer, x, 0, w, 16, Text.empty());
		f.setMaxLength(max);
		f.setText(text);
		f.setChangedListener(onChange);
		addDrawableChild(f);
		return f;
	}

	private Btn addBtn(int x, int y, int w, int h, Supplier<String> label, Runnable action, boolean isReset) {
		Btn b = new Btn();
		b.x = x;
		b.y = y;
		b.w = w;
		b.h = h;
		b.label = label;
		b.action = action;
		b.isReset = isReset;
		buttons.add(b);
		return b;
	}

	private void addEntry() {
		HelperConfig cfg = HelperConfig.get();
		int n = cfg.entries.size() + 1;
		String id = "custom" + n;
		while (HelperConfig.find(id) != null) {
			n++;
			id = "custom" + n;
		}
		HelperConfig.Entry e = new HelperConfig.Entry();
		e.id = id;
		e.title = "Новый предмет";
		cfg.entries.add(e);
		scrollRow = Math.max(0, cfg.entries.size() - visibleRows);
		rebuild();
	}

	private static String onOff(boolean v) {
		return v ? "ВКЛ" : "ВЫКЛ";
	}

	private static List<String> split(String s) {
		List<String> out = new ArrayList<>();
		for (String p : s.split("[,|]")) {
			if (!p.isBlank()) {
				out.add(p.trim());
			}
		}
		return out;
	}

	private String keyName(InputUtil.Key k) {
		if (k.getCode() == GLFW.GLFW_KEY_UNKNOWN) {
			return "-";
		}
		return k.getLocalizedText().getString();
	}

	private static boolean inside(int x, int y, int w, int h, double mx, double my) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private String trim(String s, int w) {
		return textRenderer.getWidth(s) <= w ? s : textRenderer.trimToWidth(s, w);
	}

	private void layoutRows() {
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			r.visible = i >= scrollRow && i < scrollRow + visibleRows;
			r.y = listTop + 3 + (i - scrollRow) * ROW_H;
			r.title.visible = r.visible;
			r.names.visible = r.visible;
			r.items.visible = r.visible;
			r.title.setY(r.y + 2);
			r.names.setY(r.y + 2);
			r.items.setY(r.y + 2);
		}
	}

	// Отрисовка

	@Override
	public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
		// своё затемнение рисуется в render(), стандартный блюр не нужен
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		layoutRows();

		ctx.fill(0, 0, width, height, C_DIM);
		ctx.fill(px, py, px + pw, py + ph, C_PANEL);
		ctx.fill(px, py, px + pw, py + 2, C_ACCENT);

		ctx.drawText(textRenderer, "RM Helper", px + 8, py + 7, C_TEXT, true);
		ctx.drawText(textRenderer,
				trim("Клик по клавише, затем нажми кнопку. Backspace - убрать, Esc/ЛКМ - отмена", pw - 16),
				px + 8, py + 18, C_MUTED, false);

		ctx.drawText(textRenderer, "Вкл", colToggleX + 4, py + 32, C_MUTED, false);
		ctx.drawText(textRenderer, trim("Название", titleW), colTitleX, py + 32, C_MUTED, false);
		ctx.drawText(textRenderer, trim("Имя предмета (через запятую)", namesW), colNamesX, py + 32, C_MUTED, false);
		ctx.drawText(textRenderer, trim("ID (необяз.)", itemsW), colItemsX, py + 32, C_MUTED, false);
		ctx.drawText(textRenderer, trim("Клавиша", KEY_W), colKeyX, py + 32, C_MUTED, false);

		ctx.fill(px + 4, listTop, px + pw - 4, listBottom, 0xFF13131A);

		if (rows.isEmpty()) {
			String empty = "Список пуст. Нажми \"+ Добавить\".";
			ctx.drawText(textRenderer, empty, px + (pw - textRenderer.getWidth(empty)) / 2,
					listTop + 10, C_MUTED, false);
		}

		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			if (!r.visible) {
				continue;
			}
			ctx.fill(px + 6, r.y, px + pw - 10, r.y + ROW_H - 2, (i % 2 == 0) ? C_ROW : C_ROW_ALT);

			// переключатель
			boolean on = r.entry.enabled;
			ctx.fill(colToggleX, r.y + 2, colToggleX + TOGGLE_W, r.y + 18, on ? C_ON : C_OFF);
			drawCentered(ctx, on ? "ВКЛ" : "ВЫКЛ", colToggleX, r.y + 2, TOGGLE_W, 16, C_TEXT);

			// клавиша
			boolean isListening = listening == r.entry;
			boolean keyHover = inside(colKeyX, r.y + 2, KEY_W, 16, mx, my);
			ctx.fill(colKeyX, r.y + 2, colKeyX + KEY_W, r.y + 18,
					isListening ? C_BTN_ACTIVE : (keyHover ? C_BTN_HOVER : C_BTN));
			String kn = isListening ? "..." : trim(keyName(r.entry.keyObj()), KEY_W - 6);
			drawCentered(ctx, kn, colKeyX, r.y + 2, KEY_W, 16, C_TEXT);

			// удалить
			boolean delHover = inside(colDelX, r.y + 2, DEL_W, 16, mx, my);
			ctx.fill(colDelX, r.y + 2, colDelX + DEL_W, r.y + 18, delHover ? C_DEL_HOVER : C_DEL);
			drawCentered(ctx, "x", colDelX, r.y + 2, DEL_W, 16, C_TEXT);
		}

		// полоса прокрутки
		if (rows.size() > visibleRows) {
			int trackH = listBottom - listTop;
			int barH = Math.max(12, trackH * visibleRows / rows.size());
			int maxScroll = rows.size() - visibleRows;
			int barY = listTop + (trackH - barH) * scrollRow / maxScroll;
			ctx.fill(px + pw - 8, listTop, px + pw - 5, listBottom, 0xFF0B0B10);
			ctx.fill(px + pw - 8, barY, px + pw - 5, barY + barH, C_ACCENT);
		}

		// текстовые поля
		super.render(ctx, mx, my, delta);

		// нижние кнопки
		for (Btn b : buttons) {
			boolean hover = inside(b.x, b.y, b.w, b.h, mx, my);
			boolean active = b.active || (b.isReset && resetArmed) || (b.label.get().startsWith("Нажми"));
			ctx.fill(b.x, b.y, b.x + b.w, b.y + b.h, active ? C_BTN_ACTIVE : (hover ? C_BTN_HOVER : C_BTN));
			drawCentered(ctx, trim(b.label.get(), b.w - 6), b.x, b.y, b.w, b.h, C_TEXT);
		}
	}

	private void drawCentered(DrawContext ctx, String s, int x, int y, int w, int h, int color) {
		int tx = x + (w - textRenderer.getWidth(s)) / 2;
		int ty = y + (h - 8) / 2;
		ctx.drawText(textRenderer, s, tx, ty, color, false);
	}

	// Ввод

	private void applyBind(InputUtil.Key key) {
		if (listeningMenu) {
			if (key.getCode() != GLFW.GLFW_KEY_UNKNOWN) {
				HelperConfig.get().menuKey = key.getTranslationKey();
			}
			listeningMenu = false;
		} else if (listening != null) {
			listening.key = key.getTranslationKey();
			listening = null;
		}
	}

	private void cancelListening() {
		listening = null;
		listeningMenu = false;
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (listening != null || listeningMenu) {
			if (button <= 1) {
				cancelListening();
			} else {
				applyBind(InputUtil.Type.MOUSE.createFromCode(button));
			}
			return true;
		}

		if (button == 0) {
			Btn hit = null;
			for (Btn b : buttons) {
				if (inside(b.x, b.y, b.w, b.h, mx, my)) {
					hit = b;
					break;
				}
			}
			if (hit == null || !hit.isReset) {
				resetArmed = false;
			}
			if (hit != null) {
				setFocused(null);
				hit.action.run();
				return true;
			}

			layoutRows();
			for (Row r : rows) {
				if (!r.visible) {
					continue;
				}
				if (inside(colToggleX, r.y + 2, TOGGLE_W, 16, mx, my)) {
					setFocused(null);
					r.entry.enabled = !r.entry.enabled;
					return true;
				}
				if (inside(colKeyX, r.y + 2, KEY_W, 16, mx, my)) {
					setFocused(null);
					listening = r.entry;
					return true;
				}
				if (inside(colDelX, r.y + 2, DEL_W, 16, mx, my)) {
					setFocused(null);
					HelperConfig.get().entries.remove(r.entry);
					rebuild();
					return true;
				}
			}
		}

		boolean handled = super.mouseClicked(mx, my, button);
		if (!handled) {
			setFocused(null);
		}
		return handled;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		int maxScroll = Math.max(0, rows.size() - visibleRows);
		if (verticalAmount > 0) {
			scrollRow = Math.max(0, scrollRow - 1);
		} else if (verticalAmount < 0) {
			scrollRow = Math.min(maxScroll, scrollRow + 1);
		}
		return true;
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (listening != null || listeningMenu) {
			if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
				cancelListening();
			} else if (keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
				if (listening != null) {
					listening.key = HelperConfig.UNKNOWN_KEY;
				}
				cancelListening();
			} else {
				applyBind(InputUtil.fromKeyCode(keyCode, scanCode));
			}
			return true;
		}

		boolean typing = getFocused() instanceof TextFieldWidget;
		InputUtil.Key menuKey = HelperConfig.get().menuKeyObj();
		if (!typing && menuKey.getCategory() == InputUtil.Type.KEYSYM && menuKey.getCode() == keyCode) {
			close();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean shouldPause() {
		return false;
	}

	@Override
	public void removed() {
		HelperConfig.save();
		RaidMineHelperClient.menuSuppress = true;
	}
}
