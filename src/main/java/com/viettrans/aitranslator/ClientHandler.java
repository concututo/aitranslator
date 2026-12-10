package com.viettrans.aitranslator;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class ClientHandler {
    public static final KeyMapping TOGGLE = new KeyMapping(
            "key.aitranslator.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.aitranslator");

    public static void registerKeys(RegisterKeyMappingsEvent e) {
        e.register(TOGGLE);
    }

    public static void onClientTick(ClientTickEvent.Post e) {
        while (TOGGLE.consumeClick()) {
            ModCommands.setEnabled(!Config.ENABLED.get());
        }
    }

    /** Chat, thoại NPC, thông báo hệ thống: giữ nguyên bản gốc, rồi thêm dòng [VI] bên dưới. */
    public static void onChat(ClientChatReceivedEvent e) {
        if (!Config.ENABLED.get() || !Config.TRANSLATE_CHAT.get()) return;
        String raw = e.getMessage().getString();
        if (!TextUtil.shouldTranslate(raw)) return;

        TranslationService.translate(raw).whenComplete((vi, ex) -> {
            if (ex != null) {
                Chat.error(TranslationService.rootMessage(ex));
            } else if (vi != null && !vi.equals(raw)) {
                Chat.translated(vi);
            }
        });
    }

    /** Mô tả vật phẩm: dùng bản dịch trong cache nếu có, nếu chưa có thì dịch ngầm cho lần sau. */
    public static void onTooltip(ItemTooltipEvent e) {
        if (!Config.ENABLED.get() || !Config.TRANSLATE_TOOLTIPS.get()) return;
        List<Component> tip = e.getToolTip();
        for (int i = 1; i < tip.size(); i++) { // dòng 0 là tên vật phẩm
            Component line = tip.get(i);
            String s = line.getString();
            if (!TextUtil.shouldTranslate(s)) continue;
            String hit = TranslationCache.get(s);
            if (hit != null) {
                tip.set(i, Component.literal(hit).withStyle(line.getStyle()));
            } else {
                TranslationService.prefetch(s);
            }
        }
    }

    private ClientHandler() {}
}
