package pl.autokopanie;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class TrashScreen extends Screen {
    private static final List<String> PRESETS = List.of(
            "cobblestone", "cobbled_deepslate", "dirt", "gravel", "granite", "diorite",
            "andesite", "tuff", "netherrack", "basalt", "blackstone", "sand");

    private final Config config;
    private final Screen parent;

    public TrashScreen(Config config, Screen parent) {
        super(Text.literal("Co wyrzucac z ekwipunku"));
        this.config = config;
        this.parent = parent;
    }

    @Override
    protected void init() {
        Set<String> ids = new LinkedHashSet<>(PRESETS);
        ids.addAll(config.trash);
        int i = 0;
        for (String id : ids) {
            int x = width / 2 - 191 + (i % 3) * 128;
            int y = 26 + (i / 3) * 21;
            i++;
            String mark = config.trash.contains(id) ? "[X] " : "[ ] ";
            add(mark + Registries.ITEM.get(net.minecraft.util.Identifier.ofVanilla(id)).getName().getString(),
                    x, y, 126, () -> {
                        if (!config.trash.remove(id)) config.trash.add(id);
                    });
        }
        add("Wyrzucanie: " + (config.dropTrash ? "TAK" : "NIE"), width / 2 - 191, height - 26, 126,
                () -> config.dropTrash = !config.dropTrash);
        add("Dodaj z reki", width / 2 - 63, height - 26, 126, () -> {
            ItemStack held = client.player.getMainHandStack();
            if (held.isEmpty()) return;
            String id = Registries.ITEM.getId(held.getItem()).getPath();
            if (!config.trash.contains(id)) config.trash.add(id);
        });
        add("Wstecz", width / 2 + 65, height - 26, 126, this::close);
    }

    private void add(String label, int x, int y, int w, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
            action.run();
            if (client.currentScreen == this) clearAndInit();
        }).dimensions(x, y, w, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 10, 0xFFFFFFFF);
    }

    @Override
    public void close() {
        config.save();
        client.setScreen(parent);
    }
}
