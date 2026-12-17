package dev.machineawareness.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Рой мехов: общая цель и состояние. Хранится только в памяти уровня и пересобирается
 * по близости после перезагрузки: лидер всегда меньший UUID среди живых членов
 * (UUID переживает перезапуск, id сущности нет).
 */
public final class Swarm {
    public enum State { PATROL, INVESTIGATE }

    public final UUID id = UUID.randomUUID();
    public final Set<UUID> members = new HashSet<>();

    public UUID leader;
    public double lastX, lastY, lastZ;

    public State state = State.PATROL;
    public boolean hasDest;
    public double destX, destY, destZ;
    /** Растёт при каждой смене цели: мехи по нему замечают, что приказ обновился. */
    public int destVersion;
    public long destUntil;
    public long nextThink;
    public long searchUntil;
    public long focusId = -1L;

    /** Текущий и предыдущий узлы графа улиц, район, к которому они относятся. */
    public long node = -1L;
    public long prevNode = -1L;
    public long districtKey = Long.MIN_VALUE;

    private final Map<Long, Long> blocked = new HashMap<>();
    private int stuckReports;
    private List<UUID> sorted = List.of();
    private boolean dirty = true;

    public void markDirty() {
        dirty = true;
    }

    public int indexOf(UUID member) {
        if (dirty) {
            sorted = new ArrayList<>(members);
            sorted.sort(UUID::compareTo);
            dirty = false;
        }
        return sorted.indexOf(member);
    }

    /** Смещение мех в строю: кольца по 8 позиций вокруг точки назначения. */
    public double[] slotOffset(UUID member) {
        int idx = Math.max(0, indexOf(member));
        if (idx == 0) return new double[]{0.0D, 0.0D};
        int ring = 1 + (idx - 1) / 8;
        double angle = Math.PI * 2.0D * ((idx - 1) % 8) / 8.0D;
        double radius = 3.0D * ring;
        return new double[]{Math.cos(angle) * radius, Math.sin(angle) * radius};
    }

    public boolean isBlocked(long node, long now) {
        Long until = blocked.get(node);
        if (until == null) return false;
        if (until <= now) {
            blocked.remove(node);
            return false;
        }
        return true;
    }

    public void block(long node, long until) {
        blocked.put(node, until);
    }

    /** Лидер не смог дойти до цели. После трёх сообщений узел считается завалом на 5 минут. */
    public void reportStuck(long now) {
        if (++stuckReports < 3) return;
        stuckReports = 0;
        if (node >= 0L) blocked.put(node, now + 6000L);
        hasDest = false;
        nextThink = now;
    }

    public void clearStuck() {
        stuckReports = 0;
    }
}
