package net.blandfordsfox.world;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

import com.mojang.datafixers.util.Pair;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.OverworldBiomeBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * NegevShape wired to one world's noises and climate, with a cache of worked-out
 * columns shared by the terrain density functions and the painting features.
 */
public final class NegevColumns {
    private static final Map<Object, NegevColumns> BY_NOISE = new WeakHashMap<>();
    public static final ResourceKey<NormalNoise.NoiseParameters> BIG_NOISE =
            ResourceKey.create(Registries.NOISE, ResourceLocation.fromNamespaceAndPath("blandfordsfox", "negev_big"));

    final DensityFunction temperature, vegetation, continents, erosion, ridges, depth;
    final NegevShape shape;

    private NegevColumns(DensityFunction temperature, DensityFunction vegetation, DensityFunction continents, DensityFunction erosion,
                         DensityFunction ridges, DensityFunction depth,
                         DensityFunction.NoiseHolder big, DensityFunction.NoiseHolder mid,
                         DensityFunction.NoiseHolder small, DensityFunction.NoiseHolder fine) {
        this.temperature = temperature;
        this.vegetation = vegetation;
        this.continents = continents;
        this.erosion = erosion;
        this.ridges = ridges;
        this.depth = depth;
        this.shape = new NegevShape(
                (x, z) -> big.getValue(x, 0, z), (x, z) -> mid.getValue(x, 0, z),
                (x, z) -> small.getValue(x, 0, z), (x, z) -> fine.getValue(x, 0, z));
    }

    /** One shared instance per world (keyed by that world's seeded noise). */
    static NegevColumns of(DensityFunction temperature, DensityFunction vegetation, DensityFunction continents, DensityFunction erosion,
                           DensityFunction ridges, DensityFunction depth,
                           DensityFunction.NoiseHolder big, DensityFunction.NoiseHolder mid,
                           DensityFunction.NoiseHolder small, DensityFunction.NoiseHolder fine) {
        Object key = big.noise();
        if (key == null) {
            return new NegevColumns(temperature, vegetation, continents, erosion, ridges, depth, big, mid, small, fine);
        }
        synchronized (BY_NOISE) {
            return BY_NOISE.computeIfAbsent(key, k -> new NegevColumns(temperature, vegetation, continents, erosion, ridges, depth, big, mid, small, fine));
        }
    }

    /** The instance wired to this world's "negev_big" noise, if the terrain has been set up. */
    public static NegevColumns forNoise(Object bigNoise) {
        synchronized (BY_NOISE) {
            return BY_NOISE.get(bigNoise);
        }
    }

    public NegevShape shape() {
        return shape;
    }

    // -- where vanilla puts deserts: its own overworld biome table, on an 8-block grid
    private static volatile Climate.ParameterList<ResourceKey<Biome>> overworldBiomes;

    private static Climate.ParameterList<ResourceKey<Biome>> overworldBiomes() {
        Climate.ParameterList<ResourceKey<Biome>> list = overworldBiomes;
        if (list == null) {
            List<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> points = new ArrayList<>();
            new OverworldBiomeBuilder().addBiomes(points::add);   // made public by META-INF/accesstransformer.cfg
            overworldBiomes = list = new Climate.ParameterList<>(points);
        }
        return list;
    }

    private static final int CELL = 8;
    private static final byte OTHER = 0, DESERT = 1, HOT_RIVER = 2;
    private final ConcurrentHashMap<Long, Byte> desertCells = new ConcurrentHashMap<>();

    private byte desertCell(int cx, int cz) {
        long key = ((long) cx << 32) ^ (cz & 0xffffffffL);
        Byte d = desertCells.get(key);
        if (d == null) {
            if (desertCells.size() > 200_000) desertCells.clear();
            int x = cx * CELL + CELL / 2, z = cz * CELL + CELL / 2;
            DensityFunction.SinglePointContext p = new DensityFunction.SinglePointContext(x, 0, z);
            double t = temperature.compute(p);
            if (t < 0.5) {
                d = OTHER;                                            // far too cool for desert: skip the lookup
            } else {
                Climate.TargetPoint target = Climate.target((float) t, (float) vegetation.compute(p), (float) continents.compute(p),
                        (float) erosion.compute(p), 0F, (float) ridges.compute(p));
                ResourceKey<Biome> biome = overworldBiomes().findValue(target);
                d = biome == Biomes.DESERT ? DESERT : biome == Biomes.RIVER && t > 0.55 ? HOT_RIVER : OTHER;
            }
            desertCells.put(key, d);
        }
        return d;
    }

    /** Tent-weighted share of cells within 24 blocks whose type is at least minType's kind. */
    private double share(int x, int z, boolean countRivers) {
        return share(x, z, true, countRivers);
    }

    private double share(int x, int z, boolean desert, boolean countRivers) {
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        double sum = 0, wsum = 0;
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) {
            double dx = (cx + i) * CELL + CELL / 2.0 - x, dz = (cz + j) * CELL + CELL / 2.0 - z;
            double w = Math.max(0, 1 - Math.abs(dx) / 24.0) * Math.max(0, 1 - Math.abs(dz) / 24.0);
            if (w <= 0) continue;
            wsum += w;
            byte c = desertCell(cx + i, cz + j);
            if ((desert && c == DESERT) || (countRivers && c == HOT_RIVER)) sum += w;
        }
        return wsum > 0 ? sum / wsum : 0;
    }

    private final NegevShape.Climate climate = new NegevShape.Climate() {
        public double desertShare(int x, int z) { return share(x, z, false); }
        public double dryShare(int x, int z) { return share(x, z, true); }
        public double riverShare(int x, int z) { return share(x, z, false, true); }
        public double weirdness(int x, int z) { return ridges.compute(new DensityFunction.SinglePointContext(x, 0, z)); }
        public double depthAtZero(int x, int z) { return depth.compute(new DensityFunction.SinglePointContext(x, 0, z)); }
    };

    /** Vanilla's weirdness ("ridges") at a column: rivers follow its zero line. */
    public double weirdness(int x, int z) {
        return ridges.compute(new DensityFunction.SinglePointContext(x, 0, z));
    }

    // -- columns, kept a chunk at a time

    /** A column that vanilla shapes untouched (all a column away from any desert is). Never changed. */
    public static final NegevShape.Column NONE = new NegevShape.Column();
    /** Stands for a chunk with no desert anywhere near: every column is NONE. */
    static final NegevShape.Column[] EMPTY = new NegevShape.Column[0];
    private static final int MAX_CHUNKS = 1536;
    private final ConcurrentHashMap<Long, NegevShape.Column[]> chunks = new ConcurrentHashMap<>();

    /**
     * The chunk's 256 columns (x + 16 z), filled in as they are asked for; or EMPTY when no desert
     * or hot river lies within reach of the chunk, which is most of the world: then nothing has to
     * be worked out at all.
     */
    NegevShape.Column[] chunk(int cx, int cz) {
        long key = ((long) cx << 32) ^ (cz & 0xffffffffL);
        NegevShape.Column[] cols = chunks.get(key);
        if (cols == null) {
            if (chunks.size() > MAX_CHUNKS) {
                // forget about a quarter of them (whichever come first)
                int drop = MAX_CHUNKS / 4;
                for (var it = chunks.keySet().iterator(); it.hasNext() && drop-- > 0; ) {
                    it.next();
                    it.remove();
                }
            }
            cols = nearDesert(cx, cz) ? new NegevShape.Column[256] : EMPTY;
            NegevShape.Column[] had = chunks.putIfAbsent(key, cols);
            if (had != null) cols = had;
        }
        return cols;
    }

    /**
     * Whether any desert or hot-river cell is close enough to the chunk to count in a column's
     * desert, dry or river share (those look 24 blocks round each column; outside them every
     * share is 0 and the column is NONE).
     */
    private boolean nearDesert(int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        int c0 = Math.floorDiv(x0 - 24, CELL), c1 = Math.floorDiv(x0 + 15 + 24, CELL);
        int d0 = Math.floorDiv(z0 - 24, CELL), d1 = Math.floorDiv(z0 + 15 + 24, CELL);
        for (int i = c0; i <= c1; i++)
            for (int j = d0; j <= d1; j++)
                if (desertCell(i, j) != OTHER) return true;
        return false;
    }

    /** The column at a block (x, z); worked out once, then kept with its chunk. */
    public NegevShape.Column get(int x, int z) {
        NegevShape.Column[] cols = chunk(x >> 4, z >> 4);
        if (cols == EMPTY) return NONE;
        int i = (x & 15) + ((z & 15) << 4);
        NegevShape.Column col = cols[i];
        if (col == null) cols[i] = col = shape.column(x, z, climate);   // two threads may both work it out: same answer
        return col;
    }

    /**
     * For the density functions, which ask for every block: the last chunk asked for on this
     * thread is kept to hand, so a block costs one comparison rather than a map lookup.
     * Returns null for a column vanilla shapes untouched.
     */
    NegevShape.Column fast(int x, int z) {
        Last l = LAST.get();
        int cx = x >> 4, cz = z >> 4;
        if (l.owner != this || l.cx != cx || l.cz != cz || l.cols == null) {
            l.owner = this;
            l.cx = cx;
            l.cz = cz;
            l.cols = chunk(cx, cz);
        }
        if (l.cols == EMPTY) return null;
        int i = (x & 15) + ((z & 15) << 4);
        NegevShape.Column col = l.cols[i];
        if (col == null) l.cols[i] = col = shape.column(x, z, climate);
        return col.hot <= 0 && col.dry <= 0 ? null : col;
    }

    private static final class Last {
        NegevColumns owner;
        int cx, cz;
        NegevShape.Column[] cols;
    }

    private static final ThreadLocal<Last> LAST = ThreadLocal.withInitial(Last::new);
}
