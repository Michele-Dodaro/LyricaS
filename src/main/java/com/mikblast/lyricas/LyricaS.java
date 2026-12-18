package com.mikblast.lyricas;

import com.mikblast.lyricas.lyrics.LyricasConfigScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import org.slf4j.Logger;

/** Registers the LyricaS mod, its client configuration, and client initialization events. */
@Mod(LyricaS.MODID)
public class LyricaS {
    public static final String MODID = "lyricas";
    private static final Logger LOGGER = LogUtils.getLogger();

    public LyricaS(IEventBus modEventBus, ModContainer modContainer) {
        
        modContainer.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);

        
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modContainer.registerExtensionPoint(
                    IConfigScreenFactory.class,
                    (mc, parent) -> new LyricasConfigScreen(parent)
            );
        }
    }

    @EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
    public static class ClientModEvents {
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            
            LOGGER.info("LyricaS client initialized!");
        }
    }
}