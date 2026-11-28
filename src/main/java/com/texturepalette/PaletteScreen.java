package com.texturepalette;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Open with the "Open Palette Menu" key (default O). */
public class PaletteScreen extends Screen {
    private final List<TextFieldWidget> idFields = new ArrayList<>();
    private static final int ROW_H = 22;
    private static final int TOP = 62;

    public PaletteScreen() {
        super(Text.literal("Texture Palette"));
    }

    @Override
    protected void init() {
        idFields.clear();
        PaletteConfig cfg = PaletteConfig.INSTANCE;
        int cx = this.width / 2;

        // --- Top row: slot count ---
        addDrawableChild(ButtonWidget.builder(Text.literal("-"), b -> {
            cfg.slotCount = Math.max(1, cfg.slotCount - 1);
            PaletteConfig.save();
            clearAndInit();
        }).dimensions(cx - 150, 24, 20, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("+"), b -> {
            cfg.slotCount = Math.min(PaletteConfig.MAX_SLOTS, cfg.slotCount + 1);
            PaletteConfig.save();
            clearAndInit();
        }).dimensions(cx - 50, 24, 20, 20).build());

        // --- Top row: brush scale + toggle ---
        addDrawableChild(ButtonWidget.builder(Text.literal("-"), b -> {
            cfg.scale = Math.max(1, cfg.scale - 1);
            PaletteConfig.save();
            clearAndInit();
        }).dimensions(cx - 20, 24, 20, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("+"), b -> {
            cfg.scale = Math.min(32, cfg.scale + 1);
            PaletteConfig.save();
            clearAndInit();
        }).dimensions(cx + 60, 24, 20, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Brush: " + (cfg.brushOn ? "ON" : "OFF")), b -> {
            cfg.brushOn = !cfg.brushOn;
            PaletteConfig.save();
            clearAndInit();
        }).dimensions(cx + 90, 24, 70, 20).build());

        // --- Slot rows ---
        for (int i = 0; i < cfg.slotCount; i++) {
            final int slot = i;
            int y = TOP + i * ROW_H;

            TextFieldWidget field = new TextFieldWidget(this.textRenderer, cx - 110, y, 170, 18, Text.literal("Block " + (i + 1)));
            field.setMaxLength(100);
            field.setText(cfg.slots.get(i));
            field.setPlaceholder(Text.literal("minecraft:snow_block"));
            field.setChangedListener(s -> {
                cfg.slots.set(slot, s.trim());
                PaletteConfig.save();
            });
            addDrawableChild(field);
            idFields.add(field);

            addDrawableChild(ButtonWidget.builder(Text.literal("Hand"), b -> {
                ItemStack held = MinecraftClient.getInstance().player.getMainHandStack();
                if (!held.isEmpty()) field.setText(Registries.ITEM.getId(held.getItem()).toString());
            }).dimensions(cx + 64, y - 1, 36, 20).build());

            TextFieldWidget weight = new TextFieldWidget(this.textRenderer, cx + 104, y, 32, 18, Text.literal("Weight"));
            weight.setMaxLength(3);
            weight.setText(String.valueOf(cfg.weights.get(i)));
            weight.setChangedListener(s -> {
                try {
                    int w = Math.max(1, Math.min(100, Integer.parseInt(s.trim())));
                    cfg.weights.set(slot, w);
                    PaletteConfig.save();
                } catch (NumberFormatException ignored) {}
            });
            addDrawableChild(weight);

            addDrawableChild(ButtonWidget.builder(Text.literal("X"), b -> {
                field.setText("");
            }).dimensions(cx + 140, y - 1, 20, 20).build());
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        PaletteConfig cfg = PaletteConfig.INSTANCE;
        int cx = this.width / 2;

        ctx.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, 8, 0xFFFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "Slots: " + cfg.slotCount, cx - 126, 30, 0xFFFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "Patch: " + cfg.scale, cx + 4, 30, 0xFFFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "Block id (type it or hold it + Hand)", cx - 110, TOP - 12, 0xFFAAAAAA);
        ctx.drawTextWithShadow(this.textRenderer, "Weight", cx + 102, TOP - 12, 0xFFAAAAAA);

        for (int i = 0; i < idFields.size(); i++) {
            int y = TOP + i * ROW_H;
            ctx.drawTextWithShadow(this.textRenderer, String.valueOf(i + 1), cx - 150, y + 5, 0xFFFFFFFF);
            Identifier id = Identifier.tryParse(idFields.get(i).getText().trim());
            if (id != null && Registries.ITEM.containsId(id)) {
                Item item = Registries.ITEM.get(id);
                ctx.drawItem(new ItemStack(item), cx - 130, y);
            }
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
