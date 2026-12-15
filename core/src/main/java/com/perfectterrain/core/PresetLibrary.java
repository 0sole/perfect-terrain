package com.perfectterrain.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java persistence for user-created named terrain presets.
 * Stores entries in <minecraft>/config/perfectterrain_presets.txt (simple safe UTF-8 format).
 */
public final class PresetLibrary {

    public record SavedPreset(String name, String shareCode) {}

    private static final String FILE_NAME = "perfectterrain_presets.txt";

    private PresetLibrary() {}

    public static List<SavedPreset> loadAll(Path configDir) {
        List<SavedPreset> list = new ArrayList<>();
        Path file = configDir.resolve(FILE_NAME);
        if (!Files.exists(file)) return list;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                int tab = trimmed.indexOf('\t');
                if (tab <= 0) continue;
                String name = trimmed.substring(0, tab).trim();
                String code = trimmed.substring(tab + 1).trim();
                if (!name.isEmpty() && TerrainConfig.fromShareCode(code) != null) {
                    list.add(new SavedPreset(name, code));
                }
            }
        } catch (IOException ignored) {
        }
        return list;
    }

    public static boolean save(Path configDir, String rawName, TerrainConfig cfg) {
        if (rawName == null) return false;
        String cleanName = rawName.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
        if (cleanName.isEmpty()) return false;
        final String finalName = cleanName.length() > 36 ? cleanName.substring(0, 36) : cleanName;

        List<SavedPreset> all = loadAll(configDir);
        all.removeIf(p -> p.name().equalsIgnoreCase(finalName));
        all.add(0, new SavedPreset(finalName, cfg.toShareCode()));
        return writeAll(configDir, all);
    }

    public static boolean delete(Path configDir, String name) {
        List<SavedPreset> all = loadAll(configDir);
        boolean removed = all.removeIf(p -> p.name().equalsIgnoreCase(name));
        return removed && writeAll(configDir, all);
    }

    private static boolean writeAll(Path configDir, List<SavedPreset> list) {
        try {
            Files.createDirectories(configDir);
            StringBuilder sb = new StringBuilder();
            sb.append("# Perfect Terrain Saved Presets (Name<TAB>ShareCode)\n");
            for (SavedPreset p : list) {
                sb.append(p.name()).append('\t').append(p.shareCode()).append('\n');
            }
            Files.writeString(configDir.resolve(FILE_NAME), sb.toString(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
