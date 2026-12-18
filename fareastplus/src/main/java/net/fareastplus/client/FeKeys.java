package net.fareastplus.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fareastplus.ElkFights;
import net.fareastplus.FarEastPlus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** The key that starts an elk fight (Z by default; it can be changed in Controls, under Far East Plus). */
@EventBusSubscriber(modid = FarEastPlus.MOD_ID, value = Dist.CLIENT)
public final class FeKeys {
    private FeKeys() {}

    public static final KeyMapping ELK_FIGHT = new KeyMapping("key.fareastplus.elk_fight", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z,
            "key.categories.fareastplus");

    @EventBusSubscriber(modid = FarEastPlus.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Register {
        private Register() {}

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            event.register(ELK_FIGHT);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        while (ELK_FIGHT.consumeClick())
            if (Minecraft.getInstance().player != null) PacketDistributor.sendToServer(new ElkFights.Start());
    }
}
