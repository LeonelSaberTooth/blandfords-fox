package net.blandfordsfox.client;

import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * Turns a head bone toward where the animal looks, on top of its animation. The look is
 * wrapped and limited: the game can hand over a head yaw a full turn off (or nearly behind the
 * body while the body catches up), and a pitch straight up or down when a player is right above
 * or below, which spun the head round or tipped it upside down.
 */
final class HeadLook {
    private HeadLook() {}

    static final float MAX_YAW = 70F, MAX_PITCH = 40F;

    static void apply(GeoBone head, EntityModelData data) {
        float yaw = Mth.clamp(Mth.wrapDegrees(data.netHeadYaw()), -MAX_YAW, MAX_YAW);
        float pitch = Mth.clamp(Mth.wrapDegrees(data.headPitch()), -MAX_PITCH, MAX_PITCH);
        head.setRotX(head.getRotX() + pitch * Mth.DEG_TO_RAD);
        head.setRotY(head.getRotY() + yaw * Mth.DEG_TO_RAD);
    }
}
