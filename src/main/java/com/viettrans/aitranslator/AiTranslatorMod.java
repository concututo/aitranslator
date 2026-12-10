package com.viettrans.aitranslator;

import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/** Mod chỉ chạy phía client: không cần cài lên server. */
@Mod(value = AiTranslatorMod.MODID, dist = Dist.CLIENT)
public class AiTranslatorMod {
    public static final String MODID = "aitranslator";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AiTranslatorMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        TranslationCache.load();

        modBus.addListener(ClientHandler::registerKeys);
        NeoForge.EVENT_BUS.addListener(ClientHandler::onChat);
        NeoForge.EVENT_BUS.addListener(ClientHandler::onTooltip);
        NeoForge.EVENT_BUS.addListener(ClientHandler::onClientTick);
        NeoForge.EVENT_BUS.addListener(ModCommands::register);

        LOGGER.info("AI Translator VN đã khởi động.");
    }
}
