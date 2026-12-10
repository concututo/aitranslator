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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Dịch hàng loạt file lang/en_us.json của một mod và ghi ra resource pack
 * resourcepacks/AITranslator_VI (assets/<modid>/lang/vi_vn.json).
 * Có thể chạy lại nhiều lần: các key đã dịch sẽ được bỏ qua (tiếp tục từ chỗ dở).
 */
public final class LangTranslator {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final int MAX_ENTRIES = 40;
    private static final int MAX_CHARS = 3500;

    public static void start(String modId, JsonObject source) {
        if (!RUNNING.compareAndSet(false, true)) {
            Chat.info("Đang có một tác vụ dịch file ngôn ngữ khác, hãy chờ nó xong.");
            return;
        }
        TranslationService.JOBS.submit(() -> {
            try {
                run(modId, source);
            } catch (Exception e) {
                Chat.error(TranslationService.rootMessage(e));
                AiTranslatorMod.LOGGER.error("Dịch file ngôn ngữ thất bại", e);
            } finally {
                RUNNING.set(false);
            }
        });
    }

    private static void run(String modId, JsonObject source) throws Exception {
        Path packDir = FMLPaths.GAMEDIR.get().resolve("resourcepacks").resolve("AITranslator_VI");
        Path langFile = packDir.resolve("assets").resolve(modId).resolve("lang").resolve("vi_vn.json");
        Files.createDirectories(langFile.getParent());

        Path mcmeta = packDir.resolve("pack.mcmeta");
        if (!Files.exists(mcmeta)) {
            Files.writeString(mcmeta, """
                    {
                      "pack": {
                        "pack_format": 34,
                        "description": "Việt hóa bằng AI Translator VN"
                      }
                    }
                    """, StandardCharsets.UTF_8);
        }

        JsonObject result = new JsonObject();
        if (Files.exists(langFile)) {
            result = JsonParser.parseString(Files.readString(langFile, StandardCharsets.UTF_8)).getAsJsonObject();
        }

        Map<String, String> todo = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : source.entrySet()) {
            if (!e.getValue().isJsonPrimitive() || result.has(e.getKey())) continue;
            String v = e.getValue().getAsString();
            if (TextUtil.letterCount(v) >= 2) todo.put(e.getKey(), v);
        }
        if (todo.isEmpty()) {
            Chat.info("Mod '" + modId + "' đã được dịch đầy đủ rồi.");
            return;
        }

        Chat.info("Bắt đầu dịch " + todo.size() + " dòng của '" + modId + "'...");

        Map<String, String> batch = new LinkedHashMap<>();
        int chars = 0, done = 0, failed = 0;
        for (Map.Entry<String, String> e : todo.entrySet()) {
            batch.put(e.getKey(), e.getValue());
            chars += e.getValue().length();
            if (batch.size() >= MAX_ENTRIES || chars >= MAX_CHARS) {
                int[] r = flush(batch, result, langFile);
                done += r[0];
                failed += r[1];
                Chat.info("Tiến độ: " + (done + failed) + "/" + todo.size());
                batch = new LinkedHashMap<>();
                chars = 0;
            }
        }
        if (!batch.isEmpty()) {
            int[] r = flush(batch, result, langFile);
            done += r[0];
            failed += r[1];
        }

        Chat.info("Xong '" + modId + "': dịch " + done + " dòng"
                + (failed > 0 ? ", " + failed + " dòng lỗi (chạy lại lệnh để dịch tiếp)" : "") + ".");
        Chat.info("Bật pack 'AITranslator_VI' trong Resource Packs, chọn ngôn ngữ Tiếng Việt, rồi nhấn F3+T.");
    }

    /** Dịch một cụm (thử tối đa 2 lần) rồi ghi file ngay để không mất tiến độ. */
    private static int[] flush(Map<String, String> batch, JsonObject result, Path langFile) throws Exception {
        Map<String, String> translated = Map.of();
        RuntimeException last = null;
        for (int attempt = 0; attempt < 2 && translated.isEmpty(); attempt++) {
            try {
                translated = TranslationService.translateBatchBlocking(batch);
            } catch (RuntimeException e) {
                last = e;
            }
        }
        if (translated.isEmpty() && last != null) Chat.error(TranslationService.rootMessage(last));

        translated.forEach(result::addProperty);
        Files.writeString(langFile, GSON.toJson(result), StandardCharsets.UTF_8);
        return new int[]{translated.size(), batch.size() - translated.size()};
    }

    private LangTranslator() {}
}
