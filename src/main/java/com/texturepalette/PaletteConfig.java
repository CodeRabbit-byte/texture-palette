package com.texturepalette;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Saved to config/texturepalette.json */
public class PaletteConfig {
    public static final int MAX_SLOTS = 12;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("texturepalette.json");

    /** How many slots are active (1..12). */
    public int slotCount = 3;
    /** Item ids per slot, "" = empty. Always MAX_SLOTS long. */
    public List<String> slots = new ArrayList<>();
    /** Relative weight per slot for the cluster brush (1..100). Always MAX_SLOTS long. */
    public List<Integer> weights = new ArrayList<>();
    /** Cluster brush patch size in blocks (1..32). Bigger = larger patches. */
    public int scale = 4;
    /** Seed so the same world area keeps the same patch layout. */
    public long seed = System.nanoTime();
    /** Cluster brush on/off. */
    public boolean brushOn = false;

    public static PaletteConfig INSTANCE = new PaletteConfig();

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE)) {
                    PaletteConfig c = GSON.fromJson(r, PaletteConfig.class);
                    if (c != null) INSTANCE = c;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        PaletteConfig c = INSTANCE;
        if (c.slots == null) c.slots = new ArrayList<>();
        if (c.weights == null) c.weights = new ArrayList<>();
        while (c.slots.size() < MAX_SLOTS) c.slots.add("");
        while (c.weights.size() < MAX_SLOTS) c.weights.add(1);
        c.slotCount = Math.max(1, Math.min(MAX_SLOTS, c.slotCount));
        c.scale = Math.max(1, Math.min(32, c.scale));
        save();
    }

    public static void save() {
        try (Writer w = Files.newBufferedWriter(FILE)) {
            GSON.toJson(INSTANCE, w);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
