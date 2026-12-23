package pl.autokopanie;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

public class AutoKopanie implements ClientModInitializer {
    private Config config;
    private Miner miner;
    private boolean active;
    private int ticks;
    /** Klawisze wcisniete przez moda - tylko te puszczamy. */
    private final Set<KeyBinding> held = new HashSet<>();
    private KeyBinding toggleKey;
    private KeyBinding settingsKey;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        miner = new Miner(config, this);

        KeyBinding.Category category =
                KeyBinding.Category.create(Identifier.of("autokopanie", "main"));
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autokopanie.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        settingsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autokopanie.settings", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_O, category));

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        if (client.player == null) {
            active = false;
            releaseAll();
            return;
        }

        while (settingsKey.wasPressed()) {
            if (active) stop(client, "otwarto ustawienia");
            client.setScreen(new ConfigScreen(config));
        }
        while (toggleKey.wasPressed()) {
            if (active) {
                stop(client, "wylaczone");
            } else {
                active = true;
                ticks = 0;
                miner.reset();
                message(client, "Auto-kopanie: WL");
            }
        }

        if (!active) return;

        String reason = stopReason(client);
        if (reason != null) {
            stop(client, reason);
            return;
        }
        if (client.currentScreen != null) {
            releaseAll();
            return;
        }
        ticks++;
        if (config.dropTrash && ticks % 4 == 0) dropTrash(client);

        if (config.auto) {
            String problem = miner.tick(client);
            if (problem != null) stop(client, problem);
            return;
        }

        boolean mine = !config.onlyBlocks || (client.crosshairTarget != null
                && client.crosshairTarget.getType() == HitResult.Type.BLOCK);
        hold(client.options.attackKey, mine);
        hold(client.options.forwardKey, config.walk == Config.Walk.FORWARD);
        hold(client.options.backKey, config.walk == Config.Walk.BACK);
        hold(client.options.leftKey, config.walk == Config.Walk.LEFT);
        hold(client.options.rightKey, config.walk == Config.Walk.RIGHT);
        hold(client.options.sneakKey, config.sneak);
        hold(client.options.sprintKey, config.sprint);
        hold(client.options.jumpKey, config.jump);
    }

    /** Wyrzuca jeden stos smieci naraz (ekwipunek i pasek, bez zbroi i drugiej reki). */
    private void dropTrash(MinecraftClient client) {
        var player = client.player;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isEmpty()
                    || !config.trash.contains(Registries.ITEM.getId(stack.getItem()).getPath())) continue;
            int screenSlot = slot < 9 ? slot + 36 : slot;
            client.interactionManager.clickSlot(player.playerScreenHandler.syncId,
                    screenSlot, 1, SlotActionType.THROW, player);
            return;
        }
    }

    private String stopReason(MinecraftClient client) {
        var player = client.player;
        if (player.isDead()) return "smierc";
        if (config.stopOnDamage && player.hurtTime > 0) return "obrazenia";
        if (config.minHealth > 0 && player.getHealth() <= config.minHealth) return "malo zdrowia";
        if (config.minFood > 0 && player.getHungerManager().getFoodLevel() <= config.minFood) return "glod";
        ItemStack tool = player.getMainHandStack();
        if (config.minDurability > 0 && tool.isDamageable()
                && tool.getMaxDamage() - tool.getDamage() <= config.minDurability) {
            return "narzedzie prawie zniszczone";
        }
        if (config.timeLimitMin > 0 && ticks >= config.timeLimitMin * 1200L) return "limit czasu";
        return null;
    }

    void hold(KeyBinding key, boolean wanted) {
        if (wanted) {
            key.setPressed(true);
            held.add(key);
        } else if (held.remove(key)) {
            key.setPressed(false);
        }
    }

    void releaseAll() {
        held.forEach(k -> k.setPressed(false));
        held.clear();
    }

    private void stop(MinecraftClient client, String reason) {
        active = false;
        releaseAll();
        message(client, "Auto-kopanie zatrzymane: " + reason);
    }

    private void message(MinecraftClient client, String text) {
        if (config.messages) client.player.sendMessage(Text.literal(text), true);
    }
}
