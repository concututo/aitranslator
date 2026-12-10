package com.viettrans.aitranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Bộ nhớ đệm bản dịch, lưu ở config/aitranslator-cache.json để không tốn API lần sau. */
public final class TranslationCache {
    private static final Map<String, String> MAP = new ConcurrentHashMap<>();
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static volatile boolean dirty = false;
    private static Path file;

    public static void load() {
        file = FMLPaths.CONFIGDIR.get().resolve("aitranslator-cache.json");
        try {
            if (Files.exists(file)) {
                JsonObject o = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                    if (e.getValue().isJsonPrimitive()) MAP.put(e.getKey(), e.getValue().getAsString());
                }
            }
        } catch (Exception ex) {
            AiTranslatorMod.LOGGER.warn("Không đọc được cache dịch: {}", ex.toString());
        }

        ScheduledExecutorService s = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "aitrans-cache-saver");
            t.setDaemon(true);
            return t;
        });
        s.scheduleWithFixedDelay(TranslationCache::saveIfDirty, 20, 20, TimeUnit.SECONDS);
        Runtime.getRuntime().addShutdownHook(new Thread(TranslationCache::saveIfDirty));
    }

    public static String get(String text) { return MAP.get(text); }

    public static void put(String text, String vi) {
        MAP.put(text, vi);
        dirty = true;
    }

    public static int size() { return MAP.size(); }

    public static void clear() {
        MAP.clear();
        dirty = true;
        saveIfDirty();
    }

    private static synchronized void saveIfDirty() {
        if (!dirty || file == null) return;
        try {
            JsonObject o = new JsonObject();
            MAP.forEach(o::addProperty);
            Files.writeString(file, GSON.toJson(o), StandardCharsets.UTF_8);
            dirty = false;
        } catch (Exception ex) {
            AiTranslatorMod.LOGGER.warn("Không lưu được cache dịch: {}", ex.toString());
        }
    }

    private TranslationCache() {}
}
