package com.viettrans.aitranslator;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Hiển thị tin nhắn trong khung chat (luôn chạy trên luồng game). */
public final class Chat {
    private static volatile long lastError = 0;

    public static void info(String msg) {
        send(Component.literal("[AI Translator] ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal(msg).withStyle(ChatFormatting.WHITE)));
    }

    public static void translated(String vi) {
        send(Component.literal("[VI] ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal(vi).withStyle(ChatFormatting.WHITE)));
    }

    /** Báo lỗi nhưng không quá 1 lần mỗi 15 giây để tránh spam chat. */
    public static void error(String msg) {
        long now = System.currentTimeMillis();
        if (now - lastError < 15_000) return;
        lastError = now;
        send(Component.literal("[AI Translator] Lỗi: ").withStyle(ChatFormatting.RED)
                .append(Component.literal(msg).withStyle(ChatFormatting.GRAY)));
    }

    private static void send(Component c) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.gui.getChat().addMessage(c));
    }

    private Chat() {}
}
