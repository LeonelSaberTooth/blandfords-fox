package net.fareastplus.client;

import com.chickendesigner.fareast.FarEastMod;
import net.fareastplus.FarEastPlus;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Draws Far East's adult tigers with the new model and animations (registered after Far East's own renderer). */
@EventBusSubscriber(modid = FarEastPlus.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FeTigerClient {
    private FeTigerClient() {}

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(FeTigerRenderer.LAYER, FeTigerData::layer);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        FeTigerData.load();
        event.registerEntityRenderer(FarEastMod.TIGER.get(), FeTigerRenderer::new);
        // development only: -Dfareastplus.clienttest photographs the animations and quits
        if (System.getProperty("fareastplus.clienttest") != null)
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.level != null && mc.getSingleplayerServer() != null) FeTigerClientTest.tick(mc);
            });
    }
}
