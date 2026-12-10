package com.viettrans.aitranslator;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.Filterable;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Lệnh phía client: /aitrans ... */
public final class ModCommands {

    private static final SuggestionProvider<CommandSourceStack> LANG_SUGGEST = (ctx, builder) -> {
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        List<String> namespaces = rm.getNamespaces().stream()
                .filter(n -> rm.getResource(ResourceLocation.fromNamespaceAndPath(n, "lang/en_us.json")).isPresent())
                .sorted()
                .toList();
        return SharedSuggestionProvider.suggest(namespaces, builder);
    };

    public static void register(RegisterClientCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
        d.register(Commands.literal("aitrans")
                .executes(c -> help())
                .then(Commands.literal("on").executes(c -> { setEnabled(true); return 1; }))
                .then(Commands.literal("off").executes(c -> { setEnabled(false); return 1; }))
                .then(Commands.literal("status").executes(c -> status()))
                .then(Commands.literal("clearcache").executes(c -> {
                    TranslationCache.clear();
                    Chat.info("Đã xóa bộ nhớ đệm bản dịch.");
                    return 1;
                }))
                .then(Commands.literal("text")
                        .then(Commands.argument("noi_dung", StringArgumentType.greedyString())
                                .executes(c -> translateText(StringArgumentType.getString(c, "noi_dung")))))
                .then(Commands.literal("key").then(Commands.argument("api_key", StringArgumentType.greedyString())
                        .executes(c -> {
                            Config.API_KEY.set(StringArgumentType.getString(c, "api_key").trim());
                            Config.API_KEY.save();
                            Chat.info("Đã lưu API key.");
                            return 1;
                        })))
                .then(Commands.literal("provider")
                        .then(Commands.literal("claude").executes(c -> setProvider(Config.Provider.ANTHROPIC)))
                        .then(Commands.literal("openai").executes(c -> setProvider(Config.Provider.OPENAI_COMPATIBLE))))
                .then(Commands.literal("model").then(Commands.argument("ten", StringArgumentType.greedyString())
                        .executes(c -> {
                            Config.MODEL.set(StringArgumentType.getString(c, "ten").trim());
                            Config.MODEL.save();
                            Chat.info("Đã đổi model: " + Config.MODEL.get());
                            return 1;
                        })))
                .then(Commands.literal("url").then(Commands.argument("dia_chi", StringArgumentType.greedyString())
                        .executes(c -> {
                            Config.BASE_URL.set(StringArgumentType.getString(c, "dia_chi").trim());
                            Config.BASE_URL.save();
                            Chat.info("Đã đổi địa chỉ API: " + Config.BASE_URL.get());
                            return 1;
                        })))
                .then(Commands.literal("book").executes(c -> translateBook()))
                .then(Commands.literal("lang")
                        .then(Commands.argument("modid", StringArgumentType.word())
                                .suggests(LANG_SUGGEST)
                                .executes(ModCommands::translateLang))));
    }

    public static void setEnabled(boolean on) {
        Config.ENABLED.set(on);
        Config.ENABLED.save();
        Chat.info(on ? "Đã BẬT dịch tự động." : "Đã TẮT dịch tự động.");
    }

    private static int setProvider(Config.Provider p) {
        Config.PROVIDER.set(p);
        Config.PROVIDER.save();
        Chat.info("Đã chọn nhà cung cấp: " + p);
        return 1;
    }

    private static int help() {
        Chat.info("Cài đặt: /aitrans key <API key> | provider claude/openai | model <tên> | url <địa chỉ>");
        Chat.info("Dùng: on | off | status | text <nội dung> | book | lang <modid> | clearcache");
        return 1;
    }

    private static int status() {
        Chat.info("Dịch tự động: " + (Config.ENABLED.get() ? "BẬT" : "TẮT")
                + " | Nhà cung cấp: " + Config.PROVIDER.get()
                + " | Model: " + Config.MODEL.get()
                + " | API key: " + (Config.apiKey().isEmpty() ? "CHƯA CÓ" : "đã có")
                + " | Cache: " + TranslationCache.size() + " mục");
        return 1;
    }

    private static int translateText(String text) {
        Chat.info("Đang dịch...");
        TranslationService.translate(text).whenComplete((vi, ex) -> {
            if (ex != null) Chat.error(TranslationService.rootMessage(ex));
            else Chat.translated(vi);
        });
        return 1;
    }

    /** Dịch cuốn sách (đã ký hoặc đang viết) đang cầm trên tay chính. */
    private static int translateBook() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        ItemStack stack = mc.player.getMainHandItem();

        List<String> pages = new ArrayList<>();
        WrittenBookContent written = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        WritableBookContent writable = stack.get(DataComponents.WRITABLE_BOOK_CONTENT);
        if (written != null) {
            for (Filterable<Component> p : written.pages()) pages.add(p.raw().getString());
        } else if (writable != null) {
            for (Filterable<String> p : writable.pages()) pages.add(p.raw());
        } else {
            Chat.info("Hãy cầm một cuốn sách (Written Book hoặc Book & Quill) trên tay chính.");
            return 0;
        }
        pages.removeIf(p -> p.isBlank());
        if (pages.isEmpty()) {
            Chat.info("Cuốn sách này không có chữ.");
            return 0;
        }

        Chat.info("Đang dịch " + pages.size() + " trang sách...");
        TranslationService.translateMany(pages).whenComplete((vis, ex) -> {
            if (ex != null) {
                Chat.error(TranslationService.rootMessage(ex));
                return;
            }
            for (int i = 0; i < vis.size(); i++) {
                Chat.translated("(Trang " + (i + 1) + ") " + vis.get(i));
            }
        });
        return 1;
    }

    /** /aitrans lang <modid>: dịch cả file en_us.json của mod đó thành resource pack. */
    private static int translateLang(CommandContext<CommandSourceStack> ctx) {
        String modId = StringArgumentType.getString(ctx, "modid");
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(modId, "lang/en_us.json");

        Optional<Resource> res = rm.getResource(loc);
        if (res.isEmpty()) {
            Chat.info("Không tìm thấy " + loc + ". Gõ /aitrans lang rồi nhấn Tab để xem danh sách mod.");
            return 0;
        }
        try (Reader r = res.get().openAsReader()) {
            JsonObject source = JsonParser.parseReader(r).getAsJsonObject();
            LangTranslator.start(modId, source);
            return 1;
        } catch (Exception ex) {
            Chat.error("Không đọc được file ngôn ngữ: " + ex.getMessage());
            return 0;
        }
    }

    private ModCommands() {}
}
