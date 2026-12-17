package dev.machineawareness.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Общая память о стимулах уровня (звук, свет, потерянный контакт).
 *
 * <p>Чистая Java без зависимостей от Minecraft, чтобы логику можно было проверять
 * обычным запуском. Сенсоры только пишут сюда, рои только читают. Мехи не получают
 * сигналы напрямую, поэтому цена события не зависит от числа мехов вокруг.
 */
public final class SignalMap {
    public enum Type { SOUND, LIGHT, SIGHT }

    public static final class Entry {
        public final long id;
        public final Type type;
        public double x, y, z;
        /** Как далеко сигнал заметен. */
        public double radius;
        /** Относительная сила 0..1. */
        public double strength;
        public long expires;

        Entry(long id, Type type, double x, double y, double z, double radius, double strength, long expires) {
            this.id = id;
            this.type = type;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.strength = strength;
            this.expires = expires;
        }
    }

    private static final double MERGE_DISTANCE = 8.0D;
    private static final int CAPACITY = 128;

    private final List<Entry> entries = new ArrayList<>();
    private long nextId = 1L;

    /**
     * Добавляет сигнал. Однотипный сигнал рядом (8 блоков) не создаёт новую запись, а
     * обновляет старую: так тысячи шагов и стук блоков превращаются в одну точку интереса.
     */
    public Entry emit(Type type, double x, double y, double z, double radius, double strength, long now, long ttl) {
        for (Entry e : entries) {
            if (e.type != type) continue;
            double dx = e.x - x;
            double dy = e.y - y;
            double dz = e.z - z;
            if (dx * dx + dy * dy + dz * dz > MERGE_DISTANCE * MERGE_DISTANCE) continue;
            e.x = x;
            e.y = y;
            e.z = z;
            e.radius = Math.max(e.radius, radius);
            e.strength = Math.max(e.strength, strength);
            e.expires = Math.max(e.expires, now + ttl);
            return e;
        }
        if (entries.size() >= CAPACITY) removeWeakest();
        Entry e = new Entry(nextId++, type, x, y, z, radius, strength, now + ttl);
        entries.add(e);
        return e;
    }

    /**
     * Самый заметный для слушателя в точке (x, z) сигнал. Заметность падает линейно
     * с расстоянием до границы радиуса сигнала; {@code listenRadius} ограничивает слух самого слушателя.
     */
    public Entry strongest(double x, double z, double listenRadius, long now, Predicate<Entry> filter) {
        Entry best = null;
        double bestScore = 0.0D;
        for (Entry e : entries) {
            if (e.expires <= now) continue;
            double dx = e.x - x;
            double dz = e.z - z;
            double d = Math.sqrt(dx * dx + dz * dz);
            double reach = Math.min(e.radius, listenRadius);
            if (d > reach || e.radius <= 0.0D) continue;
            double score = e.strength * (1.0D - d / e.radius);
            if (score <= bestScore) continue;
            if (filter != null && !filter.test(e)) continue;
            best = e;
            bestScore = score;
        }
        return best;
    }

    public void consume(long id) {
        entries.removeIf(e -> e.id == id);
    }

    public void prune(long now) {
        entries.removeIf(e -> e.expires <= now);
    }

    public int size() {
        return entries.size();
    }

    private void removeWeakest() {
        int worst = -1;
        double worstScore = Double.MAX_VALUE;
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            double score = e.strength * 1000.0D + e.expires * 1.0E-6D;
            if (score < worstScore) {
                worstScore = score;
                worst = i;
            }
        }
        if (worst >= 0) entries.remove(worst);
    }
}
