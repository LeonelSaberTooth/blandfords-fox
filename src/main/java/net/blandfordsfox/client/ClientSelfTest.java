package net.blandfordsfox.client;

import net.blandfordsfox.BlandfordsFoxMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Only with -Dblandfordsfox.clienttest: in a loaded world, builds a little scene in a desert,
 * a snowy plains and a plains (rabbits standing and running, birch log columns), takes
 * screenshots of each, and quits. Used by CI to look at the resource pack in a real client.
 */
@EventBusSubscriber(modid = BlandfordsFoxMod.MOD_ID, value = Dist.CLIENT)
public final class ClientSelfTest {
    private ClientSelfTest() {}

    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static final boolean ON = System.getProperty("blandfordsfox.clienttest") != null;
    /**
     * What to photograph: a biome, "dunes" (an open dune field in the desert), or one animal close
     * up on a platform, made to look far behind, straight up and steeply down (checks the head).
     */
    private static final List<String> SCENES = List.of("dunes", "dunes2", "savanna",
            "animal_fox", "animal_caracal", "animal_hyena", "animal_lynx", "animal_partridge");
    /** The head turns asked for at each picture: yaw from the body, then pitch (degrees). */
    private static final float[][] LOOKS = {{170, 0}, {0, -88}, {-130, 75}, {60, -20}};
    private static final List<net.minecraft.world.entity.Mob> animals = new ArrayList<>();

    private static int tick = -1, scene = 0, sceneStart, readyTick = -1;
    private static volatile boolean ready;
    private static BlockPos spot;
    private static final List<Rabbit> runners = new ArrayList<>();
    private static double runX;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!ON) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
        tick++;
        var server = mc.getSingleplayerServer();
        if (tick == 1) {
            mc.options.hideGui = true;
            server.execute(() -> {
                ServerLevel level = server.overworld();
                level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
                level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
                level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
                level.setDayTime(6000);
                level.setWeatherParameters(100000, 0, false, false);
                ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                p.setGameMode(GameType.SPECTATOR);
            });
        }
        if (tick < 40) return;
        if (tick == 40) { sceneStart = tick; build(server, SCENES.get(0)); return; }
        if (scene >= SCENES.size()) {
            if (tick >= sceneStart + 10) mc.stop();
            return;
        }
        // wait until the server has moved us there, then give the chunks time to load and draw
        if (ready && readyTick < 0) readyTick = tick;
        if (readyTick < 0) return;
        int t = tick - readyTick;
        String name = SCENES.get(scene);
        boolean animalScene = name.startsWith("animal_");
        if (animalScene && t >= 200) {
            // ask for an extreme head turn a little before each picture (one every 15 ticks from 225)
            float[] look = LOOKS[Math.min(LOOKS.length - 1, Math.max(0, (t - 210) / 15))];
            server.execute(() -> {
                for (var a : animals) {
                    a.setYHeadRot(a.yBodyRot + look[0]);
                    a.setXRot(look[1]);
                }
            });
        }
        if (t == 240 && !animalScene || animalScene && (t == 225 || t == 240 || t == 255 || t == 270)) shot(mc, animalScene ? name + "_" + t : name);
        if (t == 280) {
            scene++;
            sceneStart = tick;
            if (scene < SCENES.size()) build(server, SCENES.get(scene));
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> LOG.info("[clienttest] {}", msg.getString()));
    }

    private static void build(net.minecraft.server.MinecraftServer server, String what) {
        ready = false;
        readyTick = -1;
        server.execute(() -> {
            ServerLevel level = server.overworld();
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            BlockPos c = null;
            if (what.startsWith("animal_")) {
                int ax = 0, ay = 230, az = -3000;
                for (var a : animals) a.discard();
                animals.clear();
                for (int cx = (ax >> 4) - 3; cx <= (ax >> 4) + 3; cx++)
                    for (int cz = (az >> 4) - 3; cz <= (az >> 4) + 3; cz++) level.getChunk(cx, cz);
                for (int x = ax - 12; x <= ax + 12; x++)
                    for (int z = az - 12; z <= az + 12; z++) level.setBlock(new BlockPos(x, ay - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> type = switch (what) {
                    case "animal_fox" -> BlandfordsFoxMod.BLANDFORDS_FOX.get();
                    case "animal_caracal" -> BlandfordsFoxMod.CARACAL.get();
                    case "animal_hyena" -> BlandfordsFoxMod.HYENA.get();
                    case "animal_lynx" -> BlandfordsFoxMod.LYNX.get();
                    default -> BlandfordsFoxMod.PARTRIDGE.get();
                };
                var m = type.create(level);
                m.moveTo(ax + 0.5, ay, az + 0.5, 0, 0);
                m.setYHeadRot(0);
                m.yBodyRot = 0;
                m.setNoAi(true);   // stands still; the test turns its head
                level.addFreshEntity(m);
                animals.add(m);
                // from its left side, close
                p.teleportTo(level, ax + 3.5, ay + 1.1, az + 0.5, 90, 10);
                LOG.info("[clienttest] scene {}", what);
                ready = true;
                return;
            }
            if (what.startsWith("dunes")) {
                var columns = net.blandfordsfox.world.NegevFeatures.columnsFor(level);
                var desert = level.findClosestBiome3d(h -> h.is(Biomes.DESERT), p.blockPosition().atY(64), 12000, 32, 64);
                if (columns != null && desert != null) {
                    BlockPos d = desert.getFirst();
                    int skip = what.equals("dunes2") ? 3 : 0;
                    search:
                    for (int r = 0; r <= 4000; r += 48)
                        for (int dx = -r; dx <= r; dx += 48) for (int dz = -r; dz <= r; dz += 48) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                            boolean ok = true;
                            for (int ox = -64; ox <= 64 && ok; ox += 32) for (int oz = -64; oz <= 64 && ok; oz += 32) {
                                var col = columns.get(d.getX() + dx + ox, d.getZ() + dz + oz);
                                ok = col.dune > 0.98 && col.kind == net.blandfordsfox.world.NegevShape.Kind.VANILLA;
                            }
                            if (ok && skip-- <= 0) { c = new BlockPos(d.getX() + dx, 0, d.getZ() + dz); break search; }
                        }
                }
            } else {
                ResourceKey<Biome> key = ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                        net.minecraft.resources.ResourceLocation.withDefaultNamespace(what));
                var found = level.findClosestBiome3d(h -> h.is(key), p.blockPosition().atY(64), 12000, 32, 64);
                if (found != null) c = found.getFirst();
            }
            if (c == null) { LOG.info("[clienttest] {} not found", what); c = p.blockPosition(); }
            for (int cx = (c.getX() >> 4) - 3; cx <= (c.getX() >> 4) + 3; cx++)
                for (int cz = (c.getZ() >> 4) - 3; cz <= (c.getZ() >> 4) + 3; cz++) level.getChunk(cx, cz);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ());
            spot = new BlockPos(c.getX(), y, c.getZ());
            // stand back and up, looking over the landscape
            p.teleportTo(level, c.getX() + 0.5, y + 14, c.getZ() - 30.5, 0, 22);
            LOG.info("[clienttest] scene {} at {}", what, spot);
            ready = true;
        });
    }
}
