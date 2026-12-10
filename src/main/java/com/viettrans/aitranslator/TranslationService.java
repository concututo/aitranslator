package com.viettrans.aitranslator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/** Gọi API AI để dịch. Mọi thứ chạy ngoài luồng game, không bao giờ làm đứng game. */
public final class TranslationService {
    public static class ApiException extends RuntimeException {
        public ApiException(String m) { super(m); }
        public ApiException(String m, Throwable c) { super(m, c); }
    }

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15)).build();

    /** Tối đa 3 yêu cầu dịch đồng thời (chat/tooltip). */
    private static final ExecutorService API_POOL = Executors.newFixedThreadPool(3, daemon("aitrans-api"));
    /** Dành cho các tác vụ dài (dịch sách, dịch file ngôn ngữ). */
    public static final ExecutorService JOBS = Executors.newCachedThreadPool(daemon("aitrans-job"));

    private static final Map<String, CompletableFuture<String>> IN_FLIGHT = new ConcurrentHashMap<>();
    private static final Map<String, Long> FAILED = new ConcurrentHashMap<>();

    private static ThreadFactory daemon(String name) {
        AtomicInteger n = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, name + "-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }

    // ------------------------------------------------------------------ API công khai

    /** Dịch bất đồng bộ (có cache + gộp các yêu cầu trùng nhau). */
    public static CompletableFuture<String> translate(String text) {
        String hit = TranslationCache.get(text);
        if (hit != null) return CompletableFuture.completedFuture(hit);
        return IN_FLIGHT.computeIfAbsent(text, t -> CompletableFuture.supplyAsync(() -> {
            try {
                return translateBlocking(t);
            } finally {
                IN_FLIGHT.remove(t);
            }
        }, API_POOL));
    }

    /** Gửi yêu cầu dịch ngầm để lần sau có sẵn trong cache (dùng cho tooltip). */
    public static void prefetch(String text) {
        Long failedAt = FAILED.get(text);
        if (failedAt != null && System.currentTimeMillis() - failedAt < 60_000) return;
        translate(text).exceptionally(ex -> {
            FAILED.put(text, System.currentTimeMillis());
            Chat.error(rootMessage(ex));
            return null;
        });
    }

    /** Dịch đồng bộ – chỉ gọi từ luồng nền, KHÔNG gọi từ luồng game. */
    public static String translateBlocking(String text) {
        String hit = TranslationCache.get(text);
        if (hit != null) return hit;
        String out = clean(complete(singlePrompt(), text, 2000));
        if (out.isEmpty()) throw new ApiException("AI trả về nội dung rỗng.");
        TranslationCache.put(text, out);
        return out;
    }

    /** Dịch một cụm key→văn bản trong một lần gọi. Chỉ trả về các key dịch hợp lệ. */
    public static Map<String, String> translateBatchBlocking(Map<String, String> entries) {
        JsonObject in = new JsonObject();
        entries.forEach(in::addProperty);
        String raw = complete(batchPrompt(), GSON.toJson(in), 8000);

        JsonObject out = parseObject(raw);
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : entries.entrySet()) {
            JsonElement v = out.get(e.getKey());
            if (v != null && v.isJsonPrimitive()) {
                String vi = v.getAsString();
                if (!vi.isBlank() && TextUtil.placeholdersMatch(e.getValue(), vi)) {
                    result.put(e.getKey(), vi);
                }
            }
        }
        return result;
    }

    public static String rootMessage(Throwable t) {
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t.getMessage() == null ? t.toString() : t.getMessage();
    }

    // ------------------------------------------------------------------ Prompt

    private static String styleBlock() {
        StringBuilder sb = new StringBuilder();
        String ctx = Config.EXTRA_CONTEXT.get().trim();
        if (!ctx.isEmpty()) sb.append("\nContext about this game/story: ").append(ctx);

        String glossary = Config.GLOSSARY.get().trim();
        if (!glossary.isEmpty()) {
            sb.append("\nGlossary (always use these translations):");
            for (String part : glossary.split("[;\\n]")) {
                String p = part.trim();
                if (p.contains("=")) sb.append("\n- ").append(p.replace("=", " => "));
            }
        }
        return sb.toString();
    }

    private static final String RULES = """
            You are a professional game localizer translating Minecraft (Java Edition) text into natural, fluent Vietnamese.
            Rules:
            - Keep the tone and style of the original (story, dialogue, item descriptions, system messages).
            - Keep placeholders and formatting EXACTLY as-is: %s, %d, %1$s, {0}, <tags>, section-sign color codes (§a, §l...), and newlines.
            - Keep proper nouns, player names, mod names and commands unchanged unless the glossary says otherwise.
            - If the text is already Vietnamese, return it unchanged.
            """;

    private static String singlePrompt() {
        return RULES + "- Output ONLY the translation: no explanations, no quotation marks, no notes." + styleBlock();
    }

    private static String batchPrompt() {
        return RULES + """
                - The user message is a JSON object mapping keys to English strings.
                - Return ONLY a valid JSON object with exactly the same keys and the translated values.
                - No markdown fences, no comments, no extra text.
                """ + styleBlock();
    }

    // ------------------------------------------------------------------ HTTP

    private static String complete(String system, String user, int maxTokens) {
        int attempts = 0;
        while (true) {
            attempts++;
            try {
                HttpResponse<String> r = HTTP.send(buildRequest(system, user, maxTokens),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                int sc = r.statusCode();
                if (sc == 200) return extractText(r.body());
                if ((sc == 429 || sc >= 500) && attempts < 4) {
                    Thread.sleep(1500L * attempts * attempts);
                    continue;
                }
                throw new ApiException("HTTP " + sc + ": " + shorten(r.body()));
            } catch (IOException e) {
                if (attempts < 3) {
                    sleepQuietly(1500L * attempts);
                    continue;
                }
                throw new ApiException("Lỗi mạng: " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ApiException("Tác vụ bị ngắt.", e);
            }
        }
    }

    private static HttpRequest buildRequest(String system, String user, int maxTokens) {
        Config.Provider provider = Config.PROVIDER.get();
        String key = Config.apiKey();
        String model = Config.MODEL.get().trim();

        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("max_tokens", maxTokens);
        JsonArray messages = new JsonArray();

        HttpRequest.Builder rb;
        if (provider == Config.Provider.ANTHROPIC) {
            if (key.isEmpty()) {
                throw new ApiException("Chưa có API key. Điền vào config/aitranslator-client.toml hoặc đặt biến môi trường AITRANS_API_KEY.");
            }
            body.addProperty("system", system);
            messages.add(message("user", user));
            rb = HttpRequest.newBuilder(URI.create("https://api.anthropic.com/v1/messages"))
                    .header("x-api-key", key)
                    .header("anthropic-version", "2023-06-01");
        } else {
            String base = Config.BASE_URL.get().trim();
            if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            body.addProperty("temperature", 0.2);
            messages.add(message("system", system));
            messages.add(message("user", user));
            rb = HttpRequest.newBuilder(URI.create(base + "/chat/completions"));
            if (!key.isEmpty()) rb.header("Authorization", "Bearer " + key);
        }
        body.add("messages", messages);

        return rb.timeout(Duration.ofSeconds(120))
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                .build();
    }

    private static JsonObject message(String role, String content) {
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", content);
        return m;
    }

    private static String extractText(String body) {
        try {
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            if (Config.PROVIDER.get() == Config.Provider.ANTHROPIC) {
                StringBuilder sb = new StringBuilder();
                for (JsonElement el : o.getAsJsonArray("content")) {
                    JsonObject part = el.getAsJsonObject();
                    if (part.has("text")) sb.append(part.get("text").getAsString());
                }
                return sb.toString();
            }
            return o.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content").getAsString();
        } catch (Exception e) {
            throw new ApiException("Không đọc được phản hồi từ API: " + shorten(body), e);
        }
    }

    // ------------------------------------------------------------------ tiện ích

    private static String clean(String s) {
        // Một số model chạy local in ra khối <think>...</think>.
        return s.replaceAll("(?s)<think>.*?</think>", "").trim();
    }

    private static JsonObject parseObject(String raw) {
        String s = clean(raw);
        int a = s.indexOf('{');
        int b = s.lastIndexOf('}');
        if (a < 0 || b <= a) throw new ApiException("AI không trả về JSON hợp lệ.");
        try {
            return JsonParser.parseString(s.substring(a, b + 1)).getAsJsonObject();
        } catch (Exception e) {
            throw new ApiException("JSON từ AI bị lỗi cú pháp.", e);
        }
    }

    private static String shorten(String s) {
        if (s == null) return "";
        s = s.replaceAll("\\s+", " ");
        return s.length() > 200 ? s.substring(0, 200) + "..." : s;
    }

    private static void sleepQuietly(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    /** Dịch tuần tự nhiều đoạn (dùng cho sách). */
    public static CompletableFuture<List<String>> translateMany(List<String> texts) {
        return CompletableFuture.supplyAsync(() -> texts.stream().map(TranslationService::translateBlocking).toList(), JOBS);
    }

    private TranslationService() {}
}
