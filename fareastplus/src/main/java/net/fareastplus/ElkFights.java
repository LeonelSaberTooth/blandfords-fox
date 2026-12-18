package net.fareastplus;

import com.chickendesigner.fareast.entity.Elk;
import com.chickendesigner.fareast.entity.ai.ElkFightGoal;
import net.fareastplus.mixin.ElkBoutAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Comparator;
import java.util.List;

/**
 * For filming: starts a fight between the two bull elk nearest the player right away, instead of
 * waiting for one to happen. Sent from the client's key (Z by default, see FeKeys); nothing is
 * written in chat. The fight itself is Far East's own, exactly as it happens naturally.
 */
@EventBusSubscriber(modid = FarEastPlus.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class ElkFights {
    private ElkFights() {}

    /** How far from the player to look for the first bull, and how far from it for its rival. */
    static final double REACH = 48, RIVAL = 24;

    /** The key was pressed. */
    public record Start() implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(FarEastPlus.MOD_ID, "elk_fight"));
        public static final StreamCodec<FriendlyByteBuf, Start> CODEC = StreamCodec.unit(new Start());

        @Override
        public Type<Start> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToServer(Start.TYPE, Start.CODEC, ElkFights::handle);
    }

    private static void handle(Start start, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            // anyone in single player; on a server only operators
            if (!player.server.isSingleplayerOwner(player.getGameProfile()) && !player.hasPermissions(2)) return;
            start(player.serverLevel(), player.position());
        });
    }

    /**
     * Starts a fight between the bull nearest to {@code from} and the bull nearest to it, trying the
     * next nearest pairs when the ground between two is not level enough to fight on. Returns the
     * two, or null when there are no two bulls near enough.
     */
    public static Elk[] start(ServerLevel level, Vec3 from) {
        List<Elk> bulls = level.getEntitiesOfClass(Elk.class, new net.minecraft.world.phys.AABB(from, from).inflate(REACH),
                        e -> e.isAlive() && !e.isBaby() && e.hasAntlers() && e.position().distanceTo(from) <= REACH)
                .stream().sorted(Comparator.comparingDouble(e -> e.position().distanceToSqr(from))).toList();
        for (Elk first : bulls) {
            List<Elk> rivals = bulls.stream().filter(e -> e != first && e.position().distanceTo(first.position()) <= RIVAL
                            && Math.abs(e.getY() - first.getY()) <= 0.5)
                    .sorted(Comparator.comparingDouble(e -> e.position().distanceToSqr(first.position()))).toList();
            for (Elk rival : rivals) {
                ElkFightGoal.Bout bout = ElkBoutAccess.fareastplus$create(first, rival);
                ElkBoutAccess access = (ElkBoutAccess) bout;
                if (!access.fareastplus$isLevelGround(2.85) || !access.fareastplus$isLevelGround(1.7)) continue;
                ready(first);
                ready(rival);
                first.bout = bout;
                rival.bout = bout;
                return new Elk[]{first, rival};
            }
        }
        return null;
    }

    /** Clears whatever it was doing (resting, grazing, fleeing, a fight cooldown) so the fight starts at once. */
    private static void ready(Elk elk) {
        if (elk.bout != null) elk.bout.over = true;
        elk.bout = null;
        elk.goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning).forEach(WrappedGoal::stop);
        elk.setTarget(null);
        elk.fleeTicks = 0;
        elk.sparCooldown = 0;
        elk.setResting(false);
        elk.setAction(0);
        elk.getNavigation().stop();
    }
}
