package com.texturepalette;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

public class TexturePaletteClient implements ClientModInitializer {
    private static final KeyBinding[] SLOT_KEYS = new KeyBinding[PaletteConfig.MAX_SLOTS];
    private static KeyBinding openMenuKey, brushKey, nextKey, prevKey;
    private static int cursor = 0;

    @Override
    public void onInitializeClient() {
        PaletteConfig.load();

        // NOTE: 1.21.9+ made KeyBinding take a Category object instead of a String.
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("texturepalette", "main"));

        int[] defaults = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C};
        for (int i = 0; i < SLOT_KEYS.length; i++) {
            int key = i < defaults.length ? defaults[i] : GLFW.GLFW_KEY_UNKNOWN;
            SLOT_KEYS[i] = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                    "key.texturepalette.slot" + (i + 1), InputUtil.Type.KEYSYM, key, category));
        }
        openMenuKey = reg("key.texturepalette.menu", GLFW.GLFW_KEY_O, category);
        brushKey    = reg("key.texturepalette.brush", GLFW.GLFW_KEY_B, category);
        nextKey     = reg("key.texturepalette.next", GLFW.GLFW_KEY_RIGHT_BRACKET, category);
        prevKey     = reg("key.texturepalette.prev", GLFW.GLFW_KEY_LEFT_BRACKET, category);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.currentScreen != null) return;

            for (int i = 0; i < PaletteConfig.INSTANCE.slotCount; i++) {
                while (SLOT_KEYS[i].wasPressed()) equipSlot(client, i);
            }
            while (nextKey.wasPressed()) cycle(client, 1);
            while (prevKey.wasPressed()) cycle(client, -1);
            while (openMenuKey.wasPressed()) client.setScreen(new PaletteScreen());
            while (brushKey.wasPressed()) {
                PaletteConfig.INSTANCE.brushOn = !PaletteConfig.INSTANCE.brushOn;
                PaletteConfig.save();
                client.player.sendMessage(Text.literal("Cluster brush: " + (PaletteConfig.INSTANCE.brushOn ? "ON" : "OFF")), true);
            }
        });

        // Cluster brush: right before you place, swap to the palette block the noise picks for that spot.
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.isClient() || hand != Hand.MAIN_HAND || !PaletteConfig.INSTANCE.brushOn) return ActionResult.PASS;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null) return ActionResult.PASS;

            // Only hijack when you're already holding one of your palette blocks
            Item held = mc.player.getMainHandStack().getItem();
            boolean holdingPalette = false;
            for (int i = 0; i < PaletteConfig.INSTANCE.slotCount; i++) {
                if (itemOf(i) == held) { holdingPalette = true; break; }
            }
            if (!holdingPalette) return ActionResult.PASS;

            BlockPos target = hit.getBlockPos().offset(hit.getSide());
            Item pick = brushPick(target);
            if (pick != null && pick != held) equipItem(mc, pick, false);
            return ActionResult.PASS;
        });

        registerCommands();
    }

    private static KeyBinding reg(String name, int key, KeyBinding.Category cat) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(name, InputUtil.Type.KEYSYM, key, cat));
    }

    private static Item itemOf(int slot) {
        String s = PaletteConfig.INSTANCE.slots.get(slot);
        if (s == null || s.isEmpty()) return null;
        Identifier id = Identifier.tryParse(s);
        if (id == null || !Registries.ITEM.containsId(id)) return null;
        return Registries.ITEM.get(id);
    }

    /** Weighted pick from the palette using patchy noise at this position. */
    private static Item brushPick(BlockPos pos) {
        PaletteConfig cfg = PaletteConfig.INSTANCE;
        int total = 0;
        for (int i = 0; i < cfg.slotCount; i++) if (itemOf(i) != null) total += cfg.weights.get(i);
        if (total <= 0) return null;

        double n = ClusterNoise.sample(pos, cfg.scale, cfg.seed) * total;
        double acc = 0;
        Item last = null;
        for (int i = 0; i < cfg.slotCount; i++) {
            Item it = itemOf(i);
            if (it == null) continue;
            acc += cfg.weights.get(i);
            last = it;
            if (n < acc) return it;
        }
        return last;
    }

    private static void cycle(MinecraftClient mc, int dir) {
        int count = PaletteConfig.INSTANCE.slotCount;
        for (int step = 1; step <= count; step++) {
            int idx = ((cursor + dir * step) % count + count) % count;
            if (itemOf(idx) != null) {
                cursor = idx;
                equipSlot(mc, idx);
                mc.player.sendMessage(Text.literal("Palette " + (idx + 1) + ": " + PaletteConfig.INSTANCE.slots.get(idx)), true);
                return;
            }
        }
    }

    private static void equipSlot(MinecraftClient mc, int index) {
        Item item = itemOf(index);
        if (item == null) {
            mc.player.sendMessage(Text.literal("Palette slot " + (index + 1) + " is empty. Press O to set it."), true);
            return;
        }
        cursor = index;
        equipItem(mc, item, true);
    }

    private static void equipItem(MinecraftClient mc, Item item, boolean warn) {
        PlayerInventory inv = mc.player.getInventory();
        int selected = inv.getSelectedSlot();

        if (mc.player.getMainHandStack().isOf(item)) return;

        // Creative: put the block straight into the selected hotbar slot
        if (mc.player.getAbilities().creativeMode) {
            ItemStack stack = new ItemStack(item);
            inv.setStack(selected, stack);
            mc.interactionManager.clickCreativeStack(stack, 36 + selected);
            return;
        }

        // Survival: look in hotbar, then main inventory
        for (int i = 0; i < 9; i++) {
            if (inv.getStack(i).isOf(item)) {
                inv.setSelectedSlot(i);
                return;
            }
        }
        for (int i = 9; i < 36; i++) {
            if (inv.getStack(i).isOf(item)) {
                mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, i, selected, SlotActionType.SWAP, mc.player);
                return;
            }
        }
        if (warn) mc.player.sendMessage(Text.literal("You don't have " + Registries.ITEM.getId(item)), true);
    }

    private static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("palette")
                .then(ClientCommandManager.literal("count")
                    .then(ClientCommandManager.argument("n", IntegerArgumentType.integer(1, PaletteConfig.MAX_SLOTS))
                        .executes(ctx -> {
                            PaletteConfig.INSTANCE.slotCount = IntegerArgumentType.getInteger(ctx, "n");
                            PaletteConfig.save();
                            ctx.getSource().sendFeedback(Text.literal("Palette now has " + PaletteConfig.INSTANCE.slotCount + " slots."));
                            return 1;
                        })))
                .then(ClientCommandManager.literal("set")
                    .then(ClientCommandManager.argument("slot", IntegerArgumentType.integer(1, PaletteConfig.MAX_SLOTS))
                        .executes(ctx -> {
                            int slot = IntegerArgumentType.getInteger(ctx, "slot");
                            ItemStack held = MinecraftClient.getInstance().player.getMainHandStack();
                            if (held.isEmpty()) {
                                ctx.getSource().sendFeedback(Text.literal("Hold a block first."));
                                return 0;
                            }
                            Identifier id = Registries.ITEM.getId(held.getItem());
                            PaletteConfig.INSTANCE.slots.set(slot - 1, id.toString());
                            PaletteConfig.save();
                            ctx.getSource().sendFeedback(Text.literal("Slot " + slot + " = " + id));
                            return 1;
                        })))
                .then(ClientCommandManager.literal("clear")
                    .then(ClientCommandManager.argument("slot", IntegerArgumentType.integer(1, PaletteConfig.MAX_SLOTS))
                        .executes(ctx -> {
                            int slot = IntegerArgumentType.getInteger(ctx, "slot");
                            PaletteConfig.INSTANCE.slots.set(slot - 1, "");
                            PaletteConfig.save();
                            ctx.getSource().sendFeedback(Text.literal("Cleared slot " + slot));
                            return 1;
                        })))
                .then(ClientCommandManager.literal("scale")
                    .then(ClientCommandManager.argument("n", IntegerArgumentType.integer(1, 32))
                        .executes(ctx -> {
                            PaletteConfig.INSTANCE.scale = IntegerArgumentType.getInteger(ctx, "n");
                            PaletteConfig.save();
                            ctx.getSource().sendFeedback(Text.literal("Patch size = " + PaletteConfig.INSTANCE.scale));
                            return 1;
                        })))
                .then(ClientCommandManager.literal("weight")
                    .then(ClientCommandManager.argument("slot", IntegerArgumentType.integer(1, PaletteConfig.MAX_SLOTS))
                        .then(ClientCommandManager.argument("w", IntegerArgumentType.integer(1, 100))
                            .executes(ctx -> {
                                int slot = IntegerArgumentType.getInteger(ctx, "slot");
                                int w = IntegerArgumentType.getInteger(ctx, "w");
                                PaletteConfig.INSTANCE.weights.set(slot - 1, w);
                                PaletteConfig.save();
                                ctx.getSource().sendFeedback(Text.literal("Slot " + slot + " weight = " + w));
                                return 1;
                            }))))
                .then(ClientCommandManager.literal("reseed")
                    .executes(ctx -> {
                        PaletteConfig.INSTANCE.seed = System.nanoTime();
                        PaletteConfig.save();
                        ctx.getSource().sendFeedback(Text.literal("New patch layout seed."));
                        return 1;
                    }))
                .then(ClientCommandManager.literal("list")
                    .executes(ctx -> {
                        PaletteConfig c = PaletteConfig.INSTANCE;
                        for (int i = 0; i < c.slotCount; i++) {
                            String s = c.slots.get(i);
                            ctx.getSource().sendFeedback(Text.literal((i + 1) + ": " + (s.isEmpty() ? "(empty)" : s) + "  w=" + c.weights.get(i)));
                        }
                        return 1;
                    }))));
    }
}
