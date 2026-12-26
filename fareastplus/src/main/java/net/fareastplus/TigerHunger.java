package net.fareastplus;

import com.chickendesigner.fareast.entity.Tiger;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * /fareastplus tiger hunger: shows how hungry a tiger is, and sets it.
 *
 * <pre>
 * /fareastplus tiger hunger                         the tiger you look at (else the nearest)
 * /fareastplus tiger hunger &lt;tigers&gt;               the selected tigers, e.g. @e[type=fareast:tiger]
 * /fareastplus tiger hunger [&lt;tigers&gt;] set hungry|fed|well_fed|full|&lt;ticks&gt;
 * </pre>
 *
 * Far East keeps hunger as ticks until the tiger is hungry again: 72000 (three days) after a kill,
 * counting down one a tick; at 0 it is hungry and hunts. It naps long from 18000, won't take meat
 * from a hand from 48000, and rests often from 54000. Cubs don't get hungry.
 */
@EventBusSubscriber(modid = FarEastPlus.MOD_ID)
public final class TigerHunger {
    private TigerHunger() {}

    public static final int MAX = 72000, NAPS = 18000, NO_HAND_MEAT = 48000, FULL = 54000;
    static final double REACH = 32;

    private static final SimpleCommandExceptionType NONE_NEAR =
            new SimpleCommandExceptionType(Component.literal("No tiger within " + (int) REACH + " blocks"));
    private static final SimpleCommandExceptionType NONE_SELECTED = new SimpleCommandExceptionType(Component.literal("No tigers selected"));

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(FarEastPlus.MOD_ID)
                .requires(TigerHunger::allowed)
                .then(Commands.literal("tiger").then(Commands.literal("hunger")
                        .executes(c -> check(c.getSource(), near(c.getSource())))
                        .then(set(c -> near(c.getSource())))
                        .then(Commands.argument("tigers", EntityArgument.entities())
                                .executes(c -> check(c.getSource(), selected(c)))
                                .then(set(TigerHunger::selected))))));
    }

    private interface Targets {
        List<Tiger> get(CommandContext<CommandSourceStack> c) throws CommandSyntaxException;
    }

    private static ArgumentBuilder<CommandSourceStack, ?> set(Targets targets) {
        var set = Commands.literal("set");
        set.then(Commands.literal("hungry").executes(c -> set(c.getSource(), targets.get(c), 0)));
        set.then(Commands.literal("fed").executes(c -> set(c.getSource(), targets.get(c), 12000)));
        set.then(Commands.literal("well_fed").executes(c -> set(c.getSource(), targets.get(c), 30000)));
        set.then(Commands.literal("full").executes(c -> set(c.getSource(), targets.get(c), MAX)));
        set.then(Commands.argument("ticks", IntegerArgumentType.integer(0, MAX))
                .executes(c -> set(c.getSource(), targets.get(c), IntegerArgumentType.getInteger(c, "ticks"))));
        return set;
    }

    /** Operators, and the player whose single-player world it is (cheats on or not). */
    private static boolean allowed(CommandSourceStack source) {
        if (source.hasPermission(2)) return true;
        ServerPlayer player = source.getPlayer();
        return player != null && source.getServer().isSingleplayerOwner(player.getGameProfile());
    }

    private static List<Tiger> selected(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Collection<? extends Entity> entities = EntityArgument.getEntities(c, "tigers");
        List<Tiger> tigers = new ArrayList<>();
        for (Entity e : entities) if (e instanceof Tiger t) tigers.add(t);
        if (tigers.isEmpty()) throw NONE_SELECTED.create();
        return tigers;
    }

    /** The tiger in the crosshair, or failing that the nearest one. */
    static List<Tiger> near(CommandSourceStack source) throws CommandSyntaxException {
        Vec3 from = source.getPosition();
        List<Tiger> tigers = source.getLevel().getEntitiesOfClass(Tiger.class, new AABB(from, from).inflate(REACH), Entity::isAlive);
        if (tigers.isEmpty()) throw NONE_NEAR.create();
        Entity viewer = source.getEntity();
        if (viewer != null) {
            Vec3 eye = viewer.getEyePosition(), end = eye.add(viewer.getViewVector(1).scale(REACH));
            Tiger looked = null;
            double best = Double.MAX_VALUE;
            for (Tiger t : tigers) {
                var hit = t.getBoundingBox().inflate(0.3).clip(eye, end);
                if (hit.isPresent() && hit.get().distanceToSqr(eye) < best) {
                    best = hit.get().distanceToSqr(eye);
                    looked = t;
                }
            }
            if (looked != null) return List.of(looked);
        }
        return List.of(tigers.stream().min(Comparator.comparingDouble(t -> t.distanceToSqr(from))).get());
    }

    private static FeTigerAccess fe(Tiger t) {
        return (FeTigerAccess) t;
    }

    private static int check(CommandSourceStack source, List<Tiger> tigers) {
        for (Tiger t : tigers) source.sendSuccess(() -> describe(t), false);
        return tigers.size();
    }

    private static int set(CommandSourceStack source, List<Tiger> tigers, int ticks) {
        for (Tiger t : tigers) {
            fe(t).fareastplus$setFedTicks(ticks);
            // a tiger made hungry hunts at once, even one that just gave up a hunt
            if (ticks == 0) fe(t).fareastplus$setHuntCooldown(0);
        }
        if (tigers.size() == 1) source.sendSuccess(() -> Component.literal("Set: ").append(describe(tigers.get(0))), false);
        else source.sendSuccess(() -> Component.literal("Set " + tigers.size() + " tigers to ").append(state(ticks, 0)), false);
        return tigers.size();
    }

    /** "Tiger at 12, 64, -40: Fed, hungry in 8:20 (10000 of 72000)". */
    public static MutableComponent describe(Tiger t) {
        MutableComponent name = t.hasCustomName() ? t.getCustomName().copy() : Component.literal("Tiger");
        MutableComponent line = name.append(String.format(Locale.ROOT, " at %d, %d, %d: ", t.getBlockX(), t.getBlockY(), t.getBlockZ()));
        if (t.isBaby()) return line.append(Component.literal("Cub").withStyle(ChatFormatting.AQUA)).append(", cubs don't get hungry");
        int fed = fe(t).fareastplus$fedTicks();
        return line.append(state(fed, fe(t).fareastplus$huntCooldown()))
                .append(Component.literal(String.format(Locale.ROOT, " (%d of %d)", fed, MAX)).withStyle(ChatFormatting.GRAY));
    }

    private static MutableComponent state(int fed, int huntCooldown) {
        if (fed <= 0) return Component.literal("Hungry").withStyle(ChatFormatting.RED)
                .append(huntCooldown > 0 ? ", gave up its last hunt, hunts again in " + time(huntCooldown) : ", hunting prey");
        String until = ", hungry in " + time(fed);
        if (fed >= FULL) return Component.literal("Full").withStyle(ChatFormatting.GREEN).append(until + "; rests often, won't take meat");
        if (fed >= NO_HAND_MEAT) return Component.literal("Satisfied").withStyle(ChatFormatting.GREEN).append(until + "; won't take meat");
        if (fed >= NAPS) return Component.literal("Well fed").withStyle(ChatFormatting.YELLOW).append(until + "; takes long naps");
        return Component.literal("Fed").withStyle(ChatFormatting.GOLD).append(until);
    }

    /** Game ticks as real time at 20 a second: "8:20", "1:02:30". */
    static String time(int ticks) {
        int s = (ticks + 19) / 20, h = s / 3600, m = s / 60 % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s % 60) : String.format(Locale.ROOT, "%d:%02d", m, s % 60);
    }
}
