package net.mctiers.mod.client.gui;

import net.mctiers.mod.model.GameMode;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class TierTestScreen extends Screen {
    private static final float OPEN_DURATION = 0.34f;
    private static final float CLOSE_DURATION = 0.18f;

    private final List<ButtonWidget> modeButtons = new ArrayList<>();
    private final List<ButtonWidget> actionButtons = new ArrayList<>();
    private final float[] modeHover = new float[GameMode.values().length];
    private final float[] actionHover = new float[4];

    private long openedAtNanos;
    private long lastFrameNanos;
    private long closingAtNanos = -1L;
    private float closeProgress = 0f;
    private boolean practiceMode = false;
    private float modeSwitchAnim = 0f;
    private int currentAccent = 0xFF38BDF8;
    private int hoveredModeIndex = 0;

    private int panelX, panelY, panelW, panelH;

    public TierTestScreen() {
        super(Text.literal("MC Tiers — Тир Тесты (1.21.11)"));
    }

    @Override
    protected void init() {
        if (openedAtNanos == 0L) {
            openedAtNanos = System.nanoTime();
            lastFrameNanos = openedAtNanos;
        }

        modeButtons.clear();
        actionButtons.clear();

        GameMode[] modes = GameMode.values();
        int cols = 5;
        int rows = 2;
        int cardW = 86;
        int cardH = 54;
        int gap = 8;
        int gridW = cols * cardW + (cols - 1) * gap;
        int gridH = rows * cardH + (rows - 1) * gap;

        panelW = gridW + 32;
        panelH = gridH + 104;
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        int gridStartX = panelX + 16;
        int gridStartY = panelY + 46;

        // addSelectableChild сохраняет клики/клавиатуру/звуки 1.21.11 без серых ванильных кнопок
        for (int i = 0; i < modes.length; i++) {
            final GameMode mode = modes[i];
            int col = i % cols;
            int row = i / cols;
            int bx = gridStartX + col * (cardW + gap);
            int by = gridStartY + row * (cardH + gap);

            ButtonWidget btn = ButtonWidget.builder(Text.literal(mode.displayName()), b -> {
                String cmd = practiceMode ? "mctiers duel " + mode.id() : "mctiers test " + mode.id();
                runCommandAndClose(cmd);
            }).dimensions(bx, by, cardW, cardH).build();

            modeButtons.add(btn);
            addSelectableChild(btn);
        }

        int bottomY = panelY + panelH - 34;
        int actGap = 8;
        int actW = (gridW - actGap * 3) / 4;

        String[] labels = {
            practiceMode ? "Режим: Дуэль" : "Режим: Тест",
            "Лидерборд",
            "Спавн",
            "Закрыть"
        };

        ButtonWidget toggleBtn = ButtonWidget.builder(Text.literal(labels[0]), b -> {
            practiceMode = !practiceMode;
        }).dimensions(gridStartX, bottomY, actW, 22).build();
        actionButtons.add(toggleBtn);
        addSelectableChild(toggleBtn);

        ButtonWidget topBtn = ButtonWidget.builder(Text.literal(labels[1]), b -> {
            runCommandAndClose("mctiers top");
        }).dimensions(gridStartX + (actW + actGap), bottomY, actW, 22).build();
        actionButtons.add(topBtn);
        addSelectableChild(topBtn);

        ButtonWidget spawnBtn = ButtonWidget.builder(Text.literal(labels[2]), b -> {
            runCommandAndClose("spawn");
        }).dimensions(gridStartX + 2 * (actW + actGap), bottomY, actW, 22).build();
        actionButtons.add(spawnBtn);
        addSelectableChild(spawnBtn);

        ButtonWidget closeBtn = ButtonWidget.builder(Text.literal(labels[3]), b -> {
            startClosing();
        }).dimensions(gridStartX + 3 * (actW + actGap), bottomY, actW, 22).build();
        actionButtons.add(closeBtn);
        addSelectableChild(closeBtn);
    }

    private void runCommandAndClose(String cmd) {
        if (closingAtNanos >= 0L) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.getNetworkHandler() != null) {
            client.getNetworkHandler().sendChatCommand(cmd);
        }
        startClosing();
    }

    private void startClosing() {
        if (closingAtNanos < 0L) {
            closingAtNanos = System.nanoTime();
        }
    }

    @Override
    public void close() {
        startClosing();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameNanos) / 1_000_000_000f));
        lastFrameNanos = now;

        float openElapsed = (now - openedAtNanos) / 1_000_000_000f;
        float openT = easeOutCubic(clamp01(openElapsed / OPEN_DURATION));

        if (closingAtNanos >= 0L) {
            float closeElapsed = (now - closingAtNanos) / 1_000_000_000f;
            closeProgress = clamp01(closeElapsed / CLOSE_DURATION);
            if (closeProgress >= 1f) {
                super.close();
                return;
            }
        }

        float vis = openT * (1f - easeOutCubic(closeProgress));
        float panelSlide = (1f - easeOutBack(openT)) * 18f + easeOutCubic(closeProgress) * 14f;

        // Плавное затемнение фона
        int bgAlpha = (int) (188 * vis);
        context.fill(0, 0, this.width, this.height, (bgAlpha << 24) | 0x07070A);

        int py = panelY + Math.round(panelSlide);

        // Внешняя мягкая тень панели
        int shadowAlpha = (int) (120 * vis);
        fillRounded(context, panelX - 6, py - 4, panelW + 12, panelH + 10, (shadowAlpha << 24) | 0x000000);

        // Основная тёмная стеклянная панель
        int panelAlpha = (int) (238 * vis);
        fillRounded(context, panelX, py, panelW, panelH, (panelAlpha << 24) | 0x121217);
        drawOutline(context, panelX, py, panelW, panelH, withAlpha(0xFFFFFF, (int) (30 * vis)));

        // Определяем активный цвет по карточке под курсором
        GameMode[] modes = GameMode.values();
        int targetAccent = accentColor(modes[hoveredModeIndex]);
        currentAccent = lerpColor(currentAccent, targetAccent, Math.min(1f, dt * 8f));

        // Переливающаяся линия-шиммер сверху панели
        float shimmerCycle = ((now / 1_000_000_000f) % 3.2f) / 3.2f;
        int shimmerW = panelW / 2;
        int shimmerX = panelX - shimmerW + (int) ((panelW + shimmerW * 2) * shimmerCycle);
        int barLeft = Math.max(panelX + 1, shimmerX);
        int barRight = Math.min(panelX + panelW - 1, shimmerX + shimmerW);
        if (barRight > barLeft) {
            context.fill(barLeft, py + 1, barRight, py + 3, withAlpha(currentAccent, (int) (220 * vis)));
        }

        // Заголовок полного меню MC Tiers + ник игрока с лучшим тиром
        modeSwitchAnim += ((practiceMode ? 1f : 0f) - modeSwitchAnim) * Math.min(1f, dt * 10f);
        int textAlpha = (int) (255 * vis);
        if (textAlpha > 8) {
            MinecraftClient mc = MinecraftClient.getInstance();
            String playerNick = mc.player != null ? mc.player.getName().getString() : "Player";
            net.mctiers.mod.model.TierRank bestRank = net.mctiers.mod.data.LeaderboardStore.getBestTier(playerNick);

            context.drawTextWithShadow(
                this.textRenderer,
                Text.literal("MCTIERS HUB"),
                panelX + 16,
                py + 14,
                withAlpha(0xFFFFFF, textAlpha)
            );
            String badge = practiceMode ? "ТРЕНИРОВКА" : "ТИР-ТЕСТ";
            int badgeColor = practiceMode ? 0x38BDF8 : 0xFBBF24;
            int badgeX = panelX + 86;
            fillRounded(context, badgeX, py + 12, 72, 13, withAlpha(badgeColor, (int) (45 * vis)));
            drawOutline(context, badgeX, py + 12, 72, 13, withAlpha(badgeColor, (int) (130 * vis)));
            context.drawCenteredTextWithShadow(
                this.textRenderer,
                Text.literal(badge),
                badgeX + 36,
                py + 15,
                withAlpha(badgeColor, textAlpha)
            );

            String nickLabel = bestRank != null ? playerNick + " [" + bestRank.code() + "]" : playerNick;
            int nickW = this.textRenderer.getWidth(nickLabel);
            context.drawTextWithShadow(
                this.textRenderer,
                Text.literal(nickLabel),
                panelX + panelW - 16 - nickW,
                py + 14,
                withAlpha(bestRank != null ? bestRank.colorHex() : 0xE2E8F0, textAlpha)
            );

            String hint = practiceMode
                ? "Полное меню MC Tiers · нажми на режим для тренировки LT5–HT1"
                : "Полное меню MC Tiers · выбери режим → тестер пришлёт дуэль в чат";
            context.drawTextWithShadow(
                this.textRenderer,
                Text.literal(hint),
                panelX + 16,
                py + 29,
                withAlpha(0x94A3B8, textAlpha)
            );
        }

        // Рендер 10 карточек режимов с каскадной (stagger) анимацией и плавным подъёмом при наведении
        for (int i = 0; i < modeButtons.size(); i++) {
            ButtonWidget btn = modeButtons.get(i);
            GameMode mode = modes[i];
            int accent = accentColor(mode);

            float staggerDelay = 0.03f * i;
            float cardT = easeOutCubic(clamp01((openElapsed - staggerDelay) / 0.28f));
            float cardVis = cardT * (1f - easeOutCubic(closeProgress));

            boolean hovered = btn.isMouseOver(mouseX, mouseY) || btn.isFocused();
            if (hovered) hoveredModeIndex = i;

            float targetHover = hovered ? 1f : 0f;
            modeHover[i] += (targetHover - modeHover[i]) * Math.min(1f, dt * 13f);
            float h = modeHover[i];

            int cardX = btn.getX();
            int cardY = btn.getY() + Math.round((1f - cardT) * 14f + panelSlide - h * 3f);
            int cardW = btn.getWidth();
            int cardH = btn.getHeight();

            int cardBg = lerpColor(0x1C1C24, 0x262632, h);
            fillRounded(context, cardX, cardY, cardW, cardH, withAlpha(cardBg, (int) (235 * cardVis)));

            // Мягкая верхняя подсветка цветом режима при наведении
            if (h > 0.02f) {
                context.fill(cardX + 2, cardY + 2, cardX + cardW - 2, cardY + 14, withAlpha(accent, (int) (36 * h * cardVis)));
            }

            int borderCol = lerpColor(0x30323F, accent, h);
            drawOutline(context, cardX, cardY, cardW, cardH, withAlpha(borderCol, (int) ((110 + 135 * h) * cardVis)));

            // Цветной квадрат-индикатор режима слева сверху
            int iconSize = 10;
            fillRounded(context, cardX + 8, cardY + 8, iconSize, iconSize, withAlpha(accent, (int) (230 * cardVis)));

            int ca = (int) (255 * cardVis);
            if (ca > 10) {
                context.drawTextWithShadow(
                    this.textRenderer,
                    Text.literal(mode.displayName()),
                    cardX + 8,
                    cardY + 23,
                    withAlpha(lerpColor(0xE2E8F0, 0xFFFFFF, h), ca)
                );
                context.drawTextWithShadow(
                    this.textRenderer,
                    Text.literal(mode.width() + "x" + mode.length() + " · " + mode.rounds() + "р"),
                    cardX + 8,
                    cardY + 37,
                    withAlpha(0x94A3B8, ca)
                );
            }
        }

        // Информационная строка о выбранном режиме над нижними кнопками
        GameMode focusedMode = modes[hoveredModeIndex];
        int infoY = panelY + panelH - 49 + Math.round(panelSlide);
        if (textAlpha > 10) {
            context.drawTextWithShadow(
                this.textRenderer,
                Text.literal(focusedMode.displayName() + " — " + focusedMode.ruName() + " (" + focusedMode.width() + "×" + focusedMode.length() + "×" + focusedMode.height() + ", " + focusedMode.rounds() + " раунд.)"),
                panelX + 16,
                infoY,
                withAlpha(currentAccent, textAlpha)
            );
        }

        // Нижние анимированные кнопки действий
        String[] dynamicLabels = {
            practiceMode ? "Режим: Дуэль" : "Режим: Тест",
            "Лидерборд",
            "Спавн",
            "Закрыть"
        };
        int[] btnAccents = {
            practiceMode ? 0x38BDF8 : 0xFBBF24,
            0xA78BFA,
            0x34D399,
            0xF87171
        };

        for (int i = 0; i < actionButtons.size(); i++) {
            ButtonWidget btn = actionButtons.get(i);
            boolean hovered = btn.isMouseOver(mouseX, mouseY) || btn.isFocused();
            actionHover[i] += ((hovered ? 1f : 0f) - actionHover[i]) * Math.min(1f, dt * 13f);
            float h = actionHover[i];

            int bx = btn.getX();
            int by = btn.getY() + Math.round(panelSlide - h * 2f);
            int bw = btn.getWidth();
            int bh = btn.getHeight();
            int accent = btnAccents[i];

            int bg = lerpColor(0x1E1E26, 0x2B2B38, h);
            fillRounded(context, bx, by, bw, bh, withAlpha(bg, (int) (235 * vis)));
            drawOutline(context, bx, by, bw, bh, withAlpha(lerpColor(0x363847, accent, h), (int) ((120 + 130 * h) * vis)));

            if (textAlpha > 10) {
                context.drawCenteredTextWithShadow(
                    this.textRenderer,
                    Text.literal(dynamicLabels[i]),
                    bx + bw / 2,
                    by + 7,
                    withAlpha(lerpColor(0xCBD5E1, 0xFFFFFF, h), textAlpha)
                );
            }
        }
    }

    private static int accentColor(GameMode mode) {
        return switch (mode) {
            case VANILLA -> 0xC084FC;
            case SWORD -> 0x22D3EE;
            case NETHERITE -> 0xFB7185;
            case DIAPOT -> 0xF472B6;
            case UHC -> 0xFACC15;
            case SMP -> 0xFB923C;
            case OP -> 0x34D399;
            case MACE -> 0xCBD5E1;
            case AXE -> 0x2DD4BF;
            case SPEARMACE -> 0xFB923C;
        };
    }

    private static void fillRounded(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x + 2, y, x + w - 2, y + h, color);
        ctx.fill(x, y + 2, x + 2, y + h - 2, color);
        ctx.fill(x + w - 2, y + 2, x + w, y + h - 2, color);
        ctx.fill(x + 1, y + 1, x + 2, y + 2, color);
        ctx.fill(x + w - 2, y + 1, x + w - 1, y + 2, color);
        ctx.fill(x + 1, y + h - 2, x + 2, y + h - 1, color);
        ctx.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, color);
    }

    private static void drawOutline(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x + 2, y, x + w - 2, y + 1, color);
        ctx.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
        ctx.fill(x, y + 2, x + 1, y + h - 2, color);
        ctx.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float easeOutCubic(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.35f;
        float c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(t - 1f, 3) + c1 * (float) Math.pow(t - 1f, 2);
    }

    private static int withAlpha(int rgb, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static int lerpColor(int a, int b, float t) {
        float k = clamp01(t);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * k);
        int g = Math.round(ag + (bg - ag) * k);
        int bl = Math.round(ab + (bb - ab) * k);
        return (r << 16) | (g << 8) | bl;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
