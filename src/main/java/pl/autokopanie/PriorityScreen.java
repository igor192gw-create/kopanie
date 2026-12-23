package pl.autokopanie;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.Collections;
import java.util.Map;

public class PriorityScreen extends Screen {
    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("ancient_debris", "Netheryt"),
            Map.entry("diamond_ore", "Diament"),
            Map.entry("emerald_ore", "Szmaragd"),
            Map.entry("gold_ore", "Zloto"),
            Map.entry("iron_ore", "Zelazo"),
            Map.entry("lapis_ore", "Lapis"),
            Map.entry("redstone_ore", "Redstone"),
            Map.entry("copper_ore", "Miedz"),
            Map.entry("coal_ore", "Wegiel"),
            Map.entry("nether_quartz_ore", "Kwarc"),
            Map.entry("nether_gold_ore", "Zloto (Nether)"));

    private final Config config;
    private final Screen parent;

    public PriorityScreen(Config config, Screen parent) {
        super(Text.literal("Priorytet (od gory, lewa kolumna pierwsza)"));
        this.config = config;
        this.parent = parent;
    }

    @Override
    protected void init() {
        int rows = (config.priority.size() + 1) / 2;
        for (int i = 0; i < config.priority.size(); i++) {
            int index = i;
            String id = config.priority.get(i);
            int x = width / 2 - 162 + (i / rows) * 166;
            int y = 30 + (i % rows) * 22;
            String state = config.disabled.contains(id) ? "NIE" : "TAK";
            add((i + 1) + ". " + NAMES.getOrDefault(id, id) + ": " + state, x, y, 114, () -> {
                if (!config.disabled.remove(id)) config.disabled.add(id);
            });
            add("▲", x + 116, y, 20, () -> move(index, -1));
            add("▼", x + 138, y, 20, () -> move(index, 1));
        }
        add("Wstecz", width / 2 - 75, height - 26, 150, this::close);
    }

    private void add(String label, int x, int y, int w, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
            action.run();
            if (client.currentScreen == this) clearAndInit();
        }).dimensions(x, y, w, 20).build());
    }

    private void move(int i, int by) {
        int j = i + by;
        if (j >= 0 && j < config.priority.size()) Collections.swap(config.priority, i, j);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFFFF);
    }

    @Override
    public void close() {
        config.save();
        client.setScreen(parent);
    }
}
