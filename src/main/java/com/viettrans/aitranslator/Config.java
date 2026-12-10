package com.viettrans.aitranslator;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    public enum Provider {
        /** API chính thức của Anthropic (Claude). */
        ANTHROPIC,
        /** Mọi dịch vụ theo chuẩn OpenAI: OpenAI, Ollama, OpenRouter, Gemini (openai-compat), LM Studio... */
        OPENAI_COMPATIBLE
    }

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.BooleanValue TRANSLATE_CHAT;
    public static final ModConfigSpec.BooleanValue TRANSLATE_TOOLTIPS;
    public static final ModConfigSpec.IntValue MIN_CHARS;

    public static final ModConfigSpec.EnumValue<Provider> PROVIDER;
    public static final ModConfigSpec.ConfigValue<String> API_KEY;
    public static final ModConfigSpec.ConfigValue<String> MODEL;
    public static final ModConfigSpec.ConfigValue<String> BASE_URL;

    public static final ModConfigSpec.ConfigValue<String> EXTRA_CONTEXT;
    public static final ModConfigSpec.ConfigValue<String> GLOSSARY;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("general");
        ENABLED = b.comment("Bật/tắt dịch tự động (phím tắt mặc định: K).")
                .define("enabled", true);
        TRANSLATE_CHAT = b.comment("Tự dịch tin nhắn chat / thoại NPC / thông báo hệ thống.")
                .define("translateChat", true);
        TRANSLATE_TOOLTIPS = b.comment("Tự dịch mô tả (lore) vật phẩm khi rê chuột. Tốn nhiều lượt gọi API hơn.")
                .define("translateTooltips", false);
        MIN_CHARS = b.comment("Chỉ dịch đoạn văn có ít nhất bấy nhiêu ký tự (bỏ qua các câu quá ngắn).")
                .defineInRange("minChars", 8, 1, 200);
        b.pop();

        b.push("api");
        PROVIDER = b.comment("ANTHROPIC = Claude. OPENAI_COMPATIBLE = OpenAI/Ollama/OpenRouter/Gemini/LM Studio...")
                .defineEnum("provider", Provider.ANTHROPIC);
        API_KEY = b.comment("API key. Có thể để trống và đặt biến môi trường AITRANS_API_KEY. KHÔNG chia sẻ file này.")
                .define("apiKey", "");
        MODEL = b.comment("Tên model. Ví dụ Anthropic: claude-haiku-5-5. Ollama: qwen2.5:7b. OpenAI: gpt-4o-mini.")
                .define("model", "claude-haiku-5-5");
        BASE_URL = b.comment("Chỉ dùng cho OPENAI_COMPATIBLE. Ví dụ:",
                        "OpenAI:     https://api.openai.com/v1",
                        "Ollama:     http://localhost:11434/v1",
                        "OpenRouter: https://openrouter.ai/api/v1",
                        "Gemini:     https://generativelanguage.googleapis.com/v1beta/openai")
                .define("baseUrl", "https://api.openai.com/v1");
        b.pop();

        b.push("style");
        EXTRA_CONTEXT = b.comment("Mô tả ngắn về game/modpack/cốt truyện để AI dịch sát ngữ cảnh.",
                        "Ví dụ: Modpack fantasy phiêu lưu, giọng văn cổ trang, người chơi là một lữ khách.")
                .define("extraContext", "");
        GLOSSARY = b.comment("Bảng thuật ngữ, phân tách bằng dấu ; theo dạng Anh=Việt.",
                        "Ví dụ: Nether=Địa Ngục; Creeper=Creeper; Villager=Dân làng")
                .define("glossary", "");
        b.pop();

        SPEC = b.build();
    }

    /** Ưu tiên key trong config, nếu trống thì đọc biến môi trường AITRANS_API_KEY. */
    public static String apiKey() {
        String k = API_KEY.get().trim();
        if (k.isEmpty()) {
            String env = System.getenv("AITRANS_API_KEY");
            k = env == null ? "" : env.trim();
        }
        return k;
    }

    private Config() {}
}
