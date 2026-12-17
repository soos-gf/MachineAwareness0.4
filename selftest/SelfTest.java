import dev.machineawareness.core.SignalMap;
import dev.machineawareness.world.StreetGraph;

import java.util.Random;

/** Запуск: см. selftest/run.sh. Проверяет только логику без Minecraft. */
public final class SelfTest {
    private static int checks;

    public static void main(String[] args) {
        signalMap();
        streetGraph();
        System.out.println("OK: " + checks + " проверок пройдено");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError("ПРОВАЛ: " + message);
    }

    private static void signalMap() {
        SignalMap map = new SignalMap();

        // Слияние: близкие однотипные сигналы дают одну запись и продлевают жизнь.
        SignalMap.Entry a = map.emit(SignalMap.Type.SOUND, 0, 64, 0, 40, 0.5, 100, 240);
        SignalMap.Entry b = map.emit(SignalMap.Type.SOUND, 3, 64, 3, 40, 0.8, 150, 240);
        check(a == b, "близкие звуки сливаются в одну запись");
        check(map.size() == 1, "после слияния одна запись");
        check(b.strength == 0.8, "сила берётся максимальная");
        check(b.expires == 390, "время жизни продлевается");

        // Разные типы не сливаются.
        map.emit(SignalMap.Type.LIGHT, 1, 64, 1, 40, 0.5, 150, 240);
        check(map.size() == 2, "свет и звук раздельны");

        // Выбор: ближний и сильный выигрывает у дальнего слабого.
        SignalMap m2 = new SignalMap();
        m2.emit(SignalMap.Type.SOUND, 10, 64, 0, 40, 0.5, 0, 240);
        SignalMap.Entry near = m2.emit(SignalMap.Type.LIGHT, 5, 64, 0, 40, 0.9, 0, 240);
        check(m2.strongest(0, 0, 96, 10, null) == near, "выбирается самый заметный сигнал");

        // Слух слушателя ограничивает дальность.
        check(m2.strongest(0, 0, 3, 10, null) == null, "за пределом слуха сигнал не слышен");
        // Радиус самого сигнала тоже.
        check(m2.strongest(100, 0, 500, 10, null) == null, "за пределом радиуса сигнала он не заметен");

        // Фильтр.
        check(m2.strongest(0, 0, 96, 10, e -> e.type == SignalMap.Type.SOUND).type == SignalMap.Type.SOUND,
            "фильтр по типу работает");

        // Истечение и consume.
        check(m2.strongest(0, 0, 96, 240, null) == null, "истёкший сигнал игнорируется");
        m2.prune(240);
        check(m2.size() == 0, "prune удаляет истёкшие");
        SignalMap m3 = new SignalMap();
        SignalMap.Entry e = m3.emit(SignalMap.Type.SIGHT, 0, 0, 0, 20, 1.0, 0, 100);
        m3.consume(e.id);
        check(m3.size() == 0, "consume удаляет запись");

        // Ёмкость ограничена, слабые вытесняются, сильные остаются.
        SignalMap m4 = new SignalMap();
        SignalMap.Entry strong = m4.emit(SignalMap.Type.SOUND, 0, 0, 0, 50, 1.0, 0, 1000);
        for (int i = 1; i <= 400; i++) {
            m4.emit(SignalMap.Type.SOUND, i * 20.0, 0, 0, 50, 0.1, 0, 1000);
        }
        check(m4.size() <= 128, "ёмкость не превышена: " + m4.size());
        check(m4.strongest(0, 0, 50, 1, null) == strong, "сильный сигнал не вытеснен слабыми");
    }

    private static StreetGraph.Lines lines(int kMin, int kMax, int period, int offset, int avenueEvery) {
        int n = kMax - kMin + 1;
        int[] pos = new int[n];
        int[] half = new int[n];
        boolean[] avenue = new boolean[n];
        for (int k = kMin; k <= kMax; k++) {
            pos[k - kMin] = offset + k * period;
            half[k - kMin] = 5;
            avenue[k - kMin] = Math.floorMod(k, avenueEvery) == 0;
        }
        return new StreetGraph.Lines(kMin, pos, half, avenue);
    }

    private static void streetGraph() {
        StreetGraph.Lines ax = lines(-8, 8, 48, 0, 4);
        StreetGraph.Lines az = lines(-8, 8, 48, 0, 4);
        StreetGraph g = new StreetGraph(ax, az, 0, 0, 200);

        check(g.nodeCount() > 20, "в районе есть узлы: " + g.nodeCount());
        long n0 = g.nearestNode(3, -2);
        check(n0 >= 0, "ближайший узел найден");
        check(g.nodeX(n0) == 0 && g.nodeZ(n0) == 0, "ближайший узел к (3,-2) это перекрёсток (0,0)");
        check(g.isAvenueNode(n0), "перекрёсток k=0 лежит на авеню");

        // Соседство симметрично, узлы вне радиуса не попадают в граф.
        long[] nb = new long[4];
        long[] back = new long[4];
        int edges = 0;
        for (int i = 0; i < ax.size(); i++) {
            for (int j = 0; j < az.size(); j++) {
                long node = StreetGraph.pack(i, j);
                if (!g.contains(node)) continue;
                int c = g.neighbors(node, nb);
                for (int k = 0; k < c; k++) {
                    check(g.contains(nb[k]), "сосед существует");
                    int cb = g.neighbors(nb[k], back);
                    boolean found = false;
                    for (int m = 0; m < cb; m++) if (back[m] == node) found = true;
                    check(found, "соседство симметрично");
                    edges++;
                }
            }
        }
        check(edges > 0, "рёбра есть");
        check(!g.contains(StreetGraph.pack(0, 0)), "угловой узел (-8,-8)*48 вне радиуса");

        // Случайный обход: не выходит за граф и не разворачивается, когда есть куда идти.
        Random random = new Random(42);
        long cur = n0;
        long prev = -1L;
        int reversals = 0;
        int forced = 0;
        for (int step = 0; step < 20000; step++) {
            long next = g.nextPatrolNode(cur, prev, random::nextInt, n -> true);
            check(next >= 0, "обход не застревает");
            check(g.contains(next), "обход остаётся в графе");
            if (next == prev) {
                reversals++;
                int c = g.neighbors(cur, nb);
                if (c == 1) forced++;
            }
            prev = cur;
            cur = next;
        }
        check(reversals == forced, "разворот допускается только в тупике: " + reversals + " vs " + forced);

        // Авеню посещаются чаще боковых улиц.
        Random r2 = new Random(7);
        int onAvenue = 0;
        int total = 0;
        cur = n0;
        prev = -1L;
        for (int step = 0; step < 20000; step++) {
            long next = g.nextPatrolNode(cur, prev, r2::nextInt, n -> true);
            prev = cur;
            cur = next;
            total++;
            if (g.isAvenueNode(cur)) onAvenue++;
        }
        double share = onAvenue / (double) total;
        check(share > 0.40, "авеню предпочтительнее, доля=" + share);

        // Фильтр allowed: запрещённый узел никогда не выбирается.
        long banned = StreetGraph.pack(StreetGraph.unpackI(n0) + 1, StreetGraph.unpackJ(n0));
        Random r3 = new Random(1);
        for (int step = 0; step < 2000; step++) {
            long next = g.nextPatrolNode(n0, -1L, r3::nextInt, n -> n != banned);
            check(next != banned, "запрещённый узел не выбирается");
        }

        // Полная изоляция узла даёт -1.
        check(g.nextPatrolNode(n0, -1L, r3::nextInt, n -> false) == -1L, "если идти некуда, возвращается -1");

        // Пустой район.
        StreetGraph empty = new StreetGraph(ax, az, 5000, 5000, 10);
        check(empty.nodeCount() == 0 && empty.nearestNode(0, 0) == -1L, "пустой район не ломается");
    }
}
