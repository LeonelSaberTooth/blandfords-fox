package net.fareastplus;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Far East compatibility check for the self-test (only when Far East is installed): on a grass
 * platform high in the air, measures how fast the tiger walks and runs, sends it to a birch for
 * each tree animation and checks where it stands and for how long it plays, and checks grooming,
 * stretching and roaring last as long as their animations.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = FarEastPlus.MOD_ID)
public final class FeTigerSelfTest {
    private FeTigerSelfTest() {}

    /** Development only: with -Dfareastplus.selftest=&lt;folder&gt; the server runs the checks, writes report.txt there and stops. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void started(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        String out = System.getProperty("fareastplus.selftest");
        if (out == null) return;
        StringBuilder report = new StringBuilder();
        run(event.getServer().overworld(), report);
        try {
            java.nio.file.Files.createDirectories(java.nio.file.Path.of(out));
            java.nio.file.Files.writeString(java.nio.file.Path.of(out, "report.txt"), report);
        } catch (java.io.IOException ignored) { }
        event.getServer().halt(false);
    }

    private static final int Y = 230, X0 = 0, Z0 = 2400, SIZE = 48, LONG = 200;

    public static void run(ServerLevel level, StringBuilder report) {
        report.append("far east tiger:\n");
        try {
            arena(level);
            speeds(level, report);
            for (int kind = 0; kind < 3; kind++) tree(level, kind, report);
            groom(level, report);
            lengths(level, report);
            elkFight(level, report);
            hunger(level, report);
        } catch (Throwable t) {
            report.append("  failed: ").append(t).append('\n');
            for (StackTraceElement e : t.getStackTrace()) report.append("    at ").append(e).append('\n');
        } finally {
            FeTigerGoals.forceNext = -1;
            FeTigerGoals.eager = false;
        }
    }

    private static void arena(ServerLevel level) {
        for (int cx = (X0 >> 4) - 1; cx <= ((X0 + LONG) >> 4) + 1; cx++)
            for (int cz = (Z0 >> 4) - 1; cz <= ((Z0 + SIZE) >> 4) + 1; cz++) level.getChunk(cx, cz);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = X0; x < X0 + LONG; x++)
            for (int z = Z0; z < Z0 + SIZE; z++) {
                level.setBlock(p.set(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                for (int y = Y; y < Y + 8; y++) level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
    }

    @SuppressWarnings("unchecked")
    private static PathfinderMob tiger(ServerLevel level, double x, double z, float yaw) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(FeTiger.FAR_EAST, "tiger"));
        PathfinderMob t = (PathfinderMob) type.create(level);
        t.moveTo(x, Y, z, yaw, 0);
        t.setYHeadRot(yaw);
        t.yBodyRot = yaw;
        level.addFreshEntity(t);
        return t;
    }

    private static void tick(Mob m, int n) {
        for (int i = 0; i < n; i++) {
            m.tickCount++;
            m.tick();
        }
    }

    private static FeTigerAccess fe(Mob m) {
        return (FeTigerAccess) m;
    }

    /** Ground speed with the move control driven at a speed, in blocks a second. */
    private static void speeds(ServerLevel level, StringBuilder report) {
        StringBuilder r = new StringBuilder("  ground speed (blocks/s) at move speed:");
        for (double speed : new double[]{0.7, FeTiger.RUN_SPEED, 2.1}) {
            PathfinderMob t = tiger(level, X0 + 2.5, Z0 + 24.5, -90);
            t.goalSelector.removeAllGoals(g -> true);
            tick(t, 5);
            double x = 0;
            for (int i = 0; i < 70; i++) {
                t.getMoveControl().setWantedPosition(X0 + 400, Y, Z0 + 24.5, speed);
                tick(t, 1);
                if (i == 40) x = t.getX();
            }
            r.append(String.format(Locale.ROOT, " %.3f -> %.2f", speed, (t.getX() - x) / 29 * 20));
            t.discard();
        }
        report.append(r).append('\n');
    }

    /** Sends a tiger to a birch for one tree animation and checks it lines up and stays put. */
    private static void tree(ServerLevel level, int kind, StringBuilder report) {
        String[] names = {"scratch (MARK)", "cheek rub", "spray"};
        BlockPos trunk = new BlockPos(X0 + 24, Y, Z0 + 24);
        for (int i = 0; i < 5; i++) level.setBlock(trunk.above(i), Blocks.BIRCH_LOG.defaultBlockState(), 2);
        // start it off to one side and turned away, so it has to walk round and line up
        PathfinderMob t = tiger(level, X0 + 17.5 + kind * 2, Z0 + 31.5 - kind * 4, 37 + kind * 100);
        FeTigerGoals.forceNext = kind;
        FeTigerGoals.eager = true;
        int start = -1, played = 0, ticks = 0;
        Vec3 at = null;
        float yaw = 0;
        double drift = 0, yawDrift = 0;
        for (; ticks < 900; ticks++) {
            tick(t, 1);
            int action = fe(t).fareastplus$getAction();
            if (action == kind + FeTiger.MARK) {
                if (start < 0) { start = ticks; at = t.position(); yaw = t.getYRot(); }
                played++;
                drift = Math.max(drift, t.position().distanceTo(at));
                yawDrift = Math.max(yawDrift, Math.abs(net.minecraft.util.Mth.wrapDegrees(t.getYRot() - yaw)));
            } else if (start >= 0) break;
        }
        report.append("  ").append(names[kind]).append(": ");
        if (start < 0) {
            report.append("never started; ").append(FeTigerGoals.TreeGoal.last).append('\n');
        } else {
            double rad = Math.toRadians(yaw);
            double fx = -Math.sin(rad), fz = Math.cos(rad), rx = -Math.cos(rad), rz = -Math.sin(rad);
            double dx = trunk.getX() + 0.5 - at.x, dz = trunk.getZ() + 0.5 - at.z;
            // the trunk in the tiger's own frame, in model pixels: right, and backwards
            double right = (dx * rx + dz * rz) * 16, back = -(dx * fx + dz * fz) * 16;
            report.append(String.format(Locale.ROOT, "started after %d ticks, played %d ticks (wanted %d), trunk at %.2f px right, %.2f px back, "
                            + "yaw %.2f, moved %.4f and turned %.2f while playing; %s%n",
                    start, played, FeTiger.ticks(kind + FeTiger.MARK), right, back, yaw, drift, yawDrift, FeTigerGoals.TreeGoal.last));
        }
        t.discard();
        for (int i = 0; i < 5; i++) level.setBlock(trunk.above(i), Blocks.AIR.defaultBlockState(), 2);
        FeTigerGoals.forceNext = -1;
        FeTigerGoals.eager = false;
    }

    private static void groom(ServerLevel level, StringBuilder report) {
        PathfinderMob t = tiger(level, X0 + 10.5, Z0 + 10.5, 0);
        tick(t, 5);
        fe(t).fareastplus$setActivity(1, 2000);
        FeTigerGoals.eager = true;
        int start = -1, played = 0, moved = 0;
        Vec3 at = t.position();
        for (int i = 0; i < 400; i++) {
            tick(t, 1);
            if (fe(t).fareastplus$getAction() == FeTiger.GROOM) {
                if (start < 0) start = i;
                played++;
                if (fe(t).fareastplus$getActivity() != 1) moved++;
            } else if (start >= 0) break;
        }
        FeTigerGoals.eager = false;
        report.append(String.format(Locale.ROOT, "  grooming while resting: started after %d ticks, played %d ticks (wanted %d), still lying %s, moved %.3f%n",
                start, played, FeTiger.GROOM_TICKS, moved == 0, t.position().distanceTo(at)));
        t.discard();
    }

    /** Far East's own stretch and roar, made as long as the new animations. */
    private static void lengths(ServerLevel level, StringBuilder report) {
        PathfinderMob t = tiger(level, X0 + 36.5, Z0 + 10.5, 0);
        tick(t, 5);
        StringBuilder r = new StringBuilder("  action lengths (ticks):");
        for (int action : new int[]{FeTiger.STRETCH, FeTiger.ROAR}) {
            fe(t).fareastplus$startAction(action, 40);
            int n = 0;
            while (n < 400 && fe(t).fareastplus$getAction() == action) { tick(t, 1); n++; }
            r.append(' ').append(action == FeTiger.STRETCH ? "stretch " : "roar ").append(n)
                    .append(" (wanted ").append(action == FeTiger.STRETCH ? FeTiger.STRETCH_TICKS : FeTiger.ROAR_TICKS).append(')');
            tick(t, 30);
        }
        report.append(r).append('\n');
        t.discard();
    }

    /** The elk fight key: two bulls apart on the platform, started as the key starts it, then watched. */
    private static void elkFight(ServerLevel level, StringBuilder report) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(FeTiger.FAR_EAST, "elk"));
        com.chickendesigner.fareast.entity.Elk[] elk = new com.chickendesigner.fareast.entity.Elk[2];
        for (int i = 0; i < 2; i++) {
            elk[i] = (com.chickendesigner.fareast.entity.Elk) type.create(level);
            elk[i].moveTo(X0 + 20.5 + i * 7, Y, Z0 + 30.5 + i * 2, i * 120, 0);
            elk[i].setAntlers(true);
            level.addFreshEntity(elk[i]);
        }
        // a cow nearer the player than either bull: cows don't fight, so it must be left out
        var cow = (com.chickendesigner.fareast.entity.Elk) type.create(level);
        cow.moveTo(X0 + 24.5, Y, Z0 + 26.5, 0, 0);
        level.addFreshEntity(cow);
        for (var e : elk) tick(e, 5);
        var started = ElkFights.start(level, new Vec3(X0 + 24.5, Y, Z0 + 24.5));
        StringBuilder r = new StringBuilder("  elk fight key: ");
        if (started == null) {
            report.append(r).append("no fight started\n");
        } else {
            java.util.Set<Integer> actions = new java.util.TreeSet<>();
            int maxPhase = 0, clashes = 0, ticks = 0, reached = -1;
            var bout = elk[0].bout;
            for (; ticks < 1600 && bout != null && !bout.over; ticks++) {
                for (var e : elk) tick(e, 1);
                actions.add(elk[0].getAction());
                actions.add(elk[1].getAction());
                if (bout.phase() > 0 && reached < 0) reached = ticks;
                maxPhase = Math.max(maxPhase, bout.phase());
                clashes = Math.max(clashes, bout.clashes());
            }
            r.append(String.format(Locale.ROOT, "started between the two bulls %s; they met after %d ticks; furthest phase %d, clashes %d, actions %s; "
                            + "over after %d ticks (%s), loser %s",
                    started[0] != cow && started[1] != cow ? "(not the cow)" : "(the cow!)", reached, maxPhase, clashes, actions, ticks,
                    bout == null ? "no bout" : bout.over ? "finished" : "still going", bout == null || bout.loser == null ? "none" : bout.loser == elk[0] ? "first" : "second"));
            report.append(r).append('\n');
        }
        for (var e : elk) e.discard();
        cow.discard();
    }

    /** /fareastplus tiger hunger: check, set, and a tiger set hungry goes after a goat. */
    private static void hunger(ServerLevel level, StringBuilder report) throws Exception {
        var server = level.getServer();
        PathfinderMob t = tiger(level, X0 + 60.5, Z0 + 20.5, 0);
        List<String> out = new ArrayList<>();
        net.minecraft.commands.CommandSource sink = new net.minecraft.commands.CommandSource() {
            public void sendSystemMessage(net.minecraft.network.chat.Component c) { out.add(c.getString()); }
            public boolean acceptsSuccess() { return true; }
            public boolean acceptsFailure() { return true; }
            public boolean shouldInformAdmins() { return false; }
        };
        var source = server.createCommandSourceStack().withSource(sink).withLevel(level)
                .withPosition(new Vec3(X0 + 64.5, Y, Z0 + 20.5)).withPermission(4);
        var commands = server.getCommands().getDispatcher();
        StringBuilder r = new StringBuilder("  hunger command:\n");
        String[] steps = {"fareastplus tiger hunger", "fareastplus tiger hunger set fed", "fareastplus tiger hunger @e[type=fareast:tiger,distance=..10] set 30000",
                "fareastplus tiger hunger set full", "fareastplus tiger hunger set hungry", "fareastplus tiger hunger"};
        int[] fed = new int[steps.length];
        for (int i = 0; i < steps.length; i++) {
            out.clear();
            commands.execute(steps[i], source);
            fed[i] = fe(t).fareastplus$fedTicks();
            r.append("    /").append(steps[i]).append(" -> ").append(String.join(" | ", out)).append("  [fed ").append(fed[i]).append("]\n");
        }
        // a goat nearby: the hungry tiger should go for it
        EntityType<?> goatType = EntityType.GOAT;
        Mob goat = (Mob) goatType.create(level);
        goat.moveTo(X0 + 70.5, Y, Z0 + 20.5, 0, 0);
        goat.setNoAi(true);
        level.addFreshEntity(goat);
        int chased = -1;
        for (int i = 0; i < 600 && chased < 0; i++) {
            tick(t, 1);
            if (t.getTarget() == goat) chased = i;
        }
        r.append("    hungry tiger targets a goat after ").append(chased).append(" ticks; fed count after: ").append(fe(t).fareastplus$fedTicks()).append('\n');
        report.append(r);
        goat.discard();
        t.discard();
    }
}
