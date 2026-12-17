package dev.machineawareness.world;

import java.util.function.IntUnaryOperator;
import java.util.function.LongPredicate;

/**
 * Граф улиц одного района Ground Zero.
 *
 * <p>Ground Zero задаёт сетку улиц формулой (две оси Axis: ax для X, az для Z), поэтому граф
 * считается аналитически: узел это перекрёсток линии ax и линии az, ребро это отрезок улицы
 * между соседними перекрёстками. Мир не сканируется, патруль не попадает на крыши.
 *
 * <p>Чистая Java без зависимостей от Minecraft. Снимок осей делает {@link GroundZeroCompat}.
 */
public final class StreetGraph {

    /** Снимок оси: позиции линий, полуширина улицы и признак авеню для k = kMin..kMin+size-1. */
    public static final class Lines {
        public final int kMin;
        public final int[] pos;
        public final int[] half;
        public final boolean[] avenue;

        public Lines(int kMin, int[] pos, int[] half, boolean[] avenue) {
            if (pos.length != half.length || pos.length != avenue.length) {
                throw new IllegalArgumentException("Lines arrays must have equal length");
            }
            this.kMin = kMin;
            this.pos = pos;
            this.half = half;
            this.avenue = avenue;
        }

        public int size() {
            return pos.length;
        }
    }

    /** Доля радиуса района, внутри которой есть узлы: у края застройка уже разрежена. */
    private static final double USABLE_RADIUS = 0.85D;

    private final Lines ax;
    private final Lines az;
    private final boolean[][] present;
    private final int nodeCount;

    public StreetGraph(Lines ax, Lines az, double cx, double cz, double radius) {
        this.ax = ax;
        this.az = az;
        this.present = new boolean[ax.size()][az.size()];
        double limit = radius * USABLE_RADIUS;
        int count = 0;
        for (int i = 0; i < ax.size(); i++) {
            for (int j = 0; j < az.size(); j++) {
                double dx = ax.pos[i] - cx;
                double dz = az.pos[j] - cz;
                if (dx * dx + dz * dz <= limit * limit) {
                    present[i][j] = true;
                    count++;
                }
            }
        }
        this.nodeCount = count;
    }

    public static long pack(int i, int j) {
        return ((long) i << 32) | (j & 0xFFFFFFFFL);
    }

    public static int unpackI(long node) {
        return (int) (node >> 32);
    }

    public static int unpackJ(long node) {
        return (int) node;
    }

    public int nodeCount() {
        return nodeCount;
    }

    public boolean contains(long node) {
        int i = unpackI(node);
        int j = unpackJ(node);
        return i >= 0 && i < present.length && j >= 0 && j < present[i].length && present[i][j];
    }

    public double nodeX(long node) {
        return ax.pos[unpackI(node)];
    }

    public double nodeZ(long node) {
        return az.pos[unpackJ(node)];
    }

    public boolean isAvenueNode(long node) {
        return ax.avenue[unpackI(node)] || az.avenue[unpackJ(node)];
    }

    /** Ближайший к точке узел или -1, если в районе нет ни одного. */
    public long nearestNode(double x, double z) {
        long best = -1L;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < present.length; i++) {
            double dx = ax.pos[i] - x;
            for (int j = 0; j < present[i].length; j++) {
                if (!present[i][j]) continue;
                double dz = az.pos[j] - z;
                double d = dx * dx + dz * dz;
                if (d < bestD) {
                    bestD = d;
                    best = pack(i, j);
                }
            }
        }
        return best;
    }

    /** Записывает существующих соседей узла в out (длина не меньше 4) и возвращает их число. */
    public int neighbors(long node, long[] out) {
        int i = unpackI(node);
        int j = unpackJ(node);
        int n = 0;
        if (contains(pack(i + 1, j))) out[n++] = pack(i + 1, j);
        if (contains(pack(i - 1, j))) out[n++] = pack(i - 1, j);
        if (contains(pack(i, j + 1))) out[n++] = pack(i, j + 1);
        if (contains(pack(i, j - 1))) out[n++] = pack(i, j - 1);
        return n;
    }

    /**
     * Следующий узел патруля: взвешенный случайный выбор среди соседей, авеню втрое предпочтительнее,
     * возврат в предыдущий узел только если других путей нет.
     *
     * @param rnd     источник случайных чисел: rnd.applyAsInt(n) даёт значение 0..n-1
     * @param allowed фильтр узлов (завалы, зона трипода, незагруженные чанки)
     * @return узел или -1, если идти некуда
     */
    public long nextPatrolNode(long current, long previous, IntUnaryOperator rnd, LongPredicate allowed) {
        long[] neighbors = new long[4];
        int count = neighbors(current, neighbors);
        long[] candidates = new long[4];
        double[] weights = new double[4];
        int n = 0;
        double total = 0.0D;
        for (int k = 0; k < count; k++) {
            long m = neighbors[k];
            if (m == previous || !allowed.test(m)) continue;
            double w = edgeWeight(current, m);
            candidates[n] = m;
            weights[n] = w;
            total += w;
            n++;
        }
        if (n == 0) {
            if (previous >= 0 && contains(previous) && allowed.test(previous)) return previous;
            return -1L;
        }
        double roll = rnd.applyAsInt(1000) / 1000.0D * total;
        for (int k = 0; k < n; k++) {
            roll -= weights[k];
            if (roll < 0.0D) return candidates[k];
        }
        return candidates[n - 1];
    }

    private double edgeWeight(long from, long to) {
        boolean alongX = unpackI(from) != unpackI(to);
        // Движение по X идёт вдоль линии az[j], движение по Z вдоль линии ax[i].
        boolean avenue = alongX ? az.avenue[unpackJ(from)] : ax.avenue[unpackI(from)];
        return avenue ? 3.0D : 1.0D;
    }
}
