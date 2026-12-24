package pl.autokopanie;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.Supplier;

public class ConfigScreen extends Screen {
    private final Config config;
    private int index;

    public ConfigScreen(Config config) {
        super(Text.literal("AutoKopanie - ustawienia"));
        this.config = config;
    }

    @Override
    protected void init() {
        index = 0;
        option(() -> "Tryb: " + (!config.auto ? "reczny" : config.snow ? "AUTO (snieg)" : "AUTO (rudy)"), () -> {
            if (!config.auto) { config.auto = true; config.snow = false; }
            else if (!config.snow) config.snow = true;
            else { config.auto = false; config.snow = false; }
        });
        option(() -> "Priorytet surowcow...", () -> client.setScreen(new PriorityScreen(config, this)));
        option(() -> "Promien szukania: " + config.radius,
                () -> config.radius = next(config.radius, 8, 12, 16, 24, 32));
        option(() -> "Eksploracja: " + yes(config.explore), () -> config.explore = !config.explore);
        option(() -> "Kierunek: " + headingName(), () -> {
            Config.Heading[] v = Config.Heading.values();
            config.direction = v[(config.direction.ordinal() + 1) % v.length];
        });
        option(() -> "Chodzenie: " + walkName(), () -> {
            Config.Walk[] v = Config.Walk.values();
            config.walk = v[(config.walk.ordinal() + 1) % v.length];
        });
        option(() -> "Skradanie: " + yes(config.sneak), () -> config.sneak = !config.sneak);
        option(() -> "Sprint: " + yes(config.sprint), () -> config.sprint = !config.sprint);
        option(() -> "Skakanie: " + yes(config.jump), () -> config.jump = !config.jump);
        option(() -> "Tylko bloki: " + yes(config.onlyBlocks), () -> config.onlyBlocks = !config.onlyBlocks);
        option(() -> "Stop po obrazeniach: " + yes(config.stopOnDamage), () -> config.stopOnDamage = !config.stopOnDamage);
        option(() -> "Min. wytrzymalosc: " + off(config.minDurability),
                () -> config.minDurability = next(config.minDurability, 0, 5, 10, 25, 50, 100));
        option(() -> "Min. zdrowie: " + off(config.minHealth),
                () -> config.minHealth = next(config.minHealth, 0, 4, 6, 10, 14, 18));
        option(() -> "Min. glod: " + off(config.minFood),
                () -> config.minFood = next(config.minFood, 0, 4, 6, 10, 14, 18));
        option(() -> "Limit czasu (min): " + off(config.timeLimitMin),
                () -> config.timeLimitMin = next(config.timeLimitMin, 0, 5, 10, 30, 60, 120));
        option(() -> "Komunikaty: " + yes(config.messages), () -> config.messages = !config.messages);

        addDrawableChild(ButtonWidget.builder(Text.literal("Wyrzucanie z EQ..."),
                        b -> client.setScreen(new TrashScreen(config, this)))
                .dimensions(width / 2 - 155, height - 28, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Gotowe"), b -> close())
                .dimensions(width / 2 + 5, height - 28, 150, 20).build());
    }

    private void option(Supplier<String> label, Runnable change) {
        int x = width / 2 - 155 + (index % 2) * 160;
        int y = 28 + (index / 2) * 22;
        index++;
        addDrawableChild(ButtonWidget.builder(Text.literal(label.get()), b -> {
            change.run();
            b.setMessage(Text.literal(label.get()));
        }).dimensions(x, y, 150, 20).build());
    }

    private static int next(int current, int... values) {
        for (int v : values) if (v > current) return v;
        return values[0];
    }

    private static String yes(boolean b) { return b ? "TAK" : "NIE"; }

    private static String off(int v) { return v <= 0 ? "WYL" : String.valueOf(v); }

    private String headingName() {
        return switch (config.direction) {
            case AUTO -> "gdzie patrzysz";
            case NORTH -> "polnoc";
            case SOUTH -> "poludnie";
            case EAST -> "wschod";
            case WEST -> "zachod";
        };
    }

    private String walkName() {
        return switch (config.walk) {
            case NONE -> "brak";
            case FORWARD -> "przod";
            case BACK -> "tyl";
            case LEFT -> "lewo";
            case RIGHT -> "prawo";
        };
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 14, 0xFFFFFFFF);
    }

    @Override
    public void close() {
        config.save();
        super.close();
    }
}
