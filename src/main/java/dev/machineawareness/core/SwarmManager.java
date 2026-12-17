package dev.machineawareness.core;

import dev.machineawareness.config.MAConfig;
import dev.machineawareness.world.GroundZeroCompat;
import dev.machineawareness.world.Standable;
import dev.machineawareness.world.StreetGraph;
import dev.machineawareness.world.TripodTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Координатор роёв уровня. Один на измерение.
 *
 * <p>Принципы: мехи не думают сами, они читают приказ роя. Тяжёлая работа (кластеризация,
 * планирование, трассировки) идёт раз в 10 тиков и не более {@link #THINKS_PER_PASS} роёв за проход.
 * Мехи вступают в рой не в момент входа в мир (соседи ещё не загружены), а в очереди,
 * когда чанки уже подгрузились.
 */
public final class SwarmManager {
    private static final Map<ResourceKey<Level>, SwarmManager> MANAGERS = new HashMap<>();

    private static final int PASS_INTERVAL = 10;
    private static final int ASSIGNS_PER_PASS = 16;
    private static final int THINKS_PER_PASS = 6;

    private final SignalMap signals = new SignalMap();
    private final List<Swarm> swarms = new ArrayList<>();
    private final Map<UUID, Swarm> byMember = new HashMap<>();
    private final ArrayDeque<UUID> pending = new ArrayDeque<>();
    private final Map<Long, StreetGraph> graphs = new HashMap<>();
    private int cursor;

    public static SwarmManager get(ServerLevel level) {
        return MANAGERS.computeIfAbsent(level.dimension(), k -> new SwarmManager());
    }

    public static void forget(ResourceKey<Level> dimension) {
        MANAGERS.remove(dimension);
    }

    public static void forgetAll() {
        MANAGERS.clear();
    }

    public SignalMap signals() {
        return signals;
    }

    public void enqueue(Mob mob) {
        pending.add(mob.getUUID());
    }

    public Swarm swarmOf(Mob mob) {
        return byMember.get(mob.getUUID());
    }

    public int swarmCount() {
        return swarms.size();
    }

    public int memberCount() {
        return byMember.size();
    }

    public StreetGraph graphFor(GroundZeroCompat.DistrictInfo d) {
        return graphs.computeIfAbsent(d.key(),
            k -> new StreetGraph(d.ax(), d.az(), d.cx(), d.cz(), d.radius()));
    }

    // ------------------------------------------------------------------ тик

    public void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (now % PASS_INTERVAL != 0) return;

        signals.prune(now);
        assignPending(level, now);

        int total = swarms.size();
        if (total == 0) return;
        List<Swarm> snapshot = new ArrayList<>(swarms);
        int done = 0;
        for (int n = 0; n < total && done < THINKS_PER_PASS; n++) {
            Swarm s = snapshot.get((cursor + n) % total);
            if (s.nextThink > now) continue;
            think(level, s, now);
            done++;
        }
        cursor = (cursor + Math.max(1, done)) % Math.max(1, total);
    }

    // ------------------------------------------------------- вступление в рой

    private void assignPending(ServerLevel level, long now) {
        int radius = MAConfig.SWARM_JOIN_RADIUS.get();
        int max = MAConfig.SWARM_MAX_MEMBERS.get();
        for (int i = 0; i < ASSIGNS_PER_PASS && !pending.isEmpty(); i++) {
            UUID id = pending.poll();
            if (byMember.containsKey(id)) continue;
            if (!(level.getEntity(id) instanceof Mob mob) || !mob.isAlive()) continue;

            Swarm best = null;
            double bestD = (double) radius * radius;
            for (Swarm s : swarms) {
                if (s.members.size() >= max) continue;
                double dx = s.lastX - mob.getX();
                double dz = s.lastZ - mob.getZ();
                double d = dx * dx + dz * dz;
                if (d < bestD) {
                    bestD = d;
                    best = s;
                }
            }
            if (best == null) {
                best = new Swarm();
                best.lastX = mob.getX();
                best.lastY = mob.getY();
                best.lastZ = mob.getZ();
                best.nextThink = now;
                swarms.add(best);
            }
            best.members.add(id);
            best.markDirty();
            byMember.put(id, best);
        }
    }

    // ------------------------------------------------------------- решение роя

    private void think(ServerLevel level, Swarm s, long now) {
        // Чистим выбывших. Выгруженный из мира мех тоже выбывает: при загрузке он встанет в очередь заново.
        for (Iterator<UUID> it = s.members.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            if (!(level.getEntity(id) instanceof Mob m) || !m.isAlive()) {
                it.remove();
                byMember.remove(id);
                s.markDirty();
            }
        }
        if (s.members.isEmpty()) {
            swarms.remove(s);
            return;
        }

        UUID leaderId = null;
        for (UUID id : s.members) {
            if (leaderId == null || id.compareTo(leaderId) < 0) leaderId = id;
        }
        s.leader = leaderId;
        Mob leader = (Mob) level.getEntity(leaderId);
        if (leader == null) {
            s.nextThink = now + 20;
            return;
        }
        s.lastX = leader.getX();
        s.lastY = leader.getY();
        s.lastZ = leader.getZ();

        if (s.state == Swarm.State.INVESTIGATE) {
            double dx = s.destX - s.lastX;
            double dz = s.destZ - s.lastZ;
            if (dx * dx + dz * dz < 144.0D || now >= s.destUntil) {
                if (s.focusId >= 0L) signals.consume(s.focusId);
                s.state = Swarm.State.PATROL;
                s.hasDest = false;
                s.focusId = -1L;
                s.searchUntil = now + 100L;
                s.nextThink = now + PASS_INTERVAL;
            } else {
                s.nextThink = now + 20L;
            }
            return;
        }

        if (now < s.searchUntil) {
            s.nextThink = now + PASS_INTERVAL;
            return;
        }

        SignalMap.Entry focus = signals.strongest(s.lastX, s.lastZ, MAConfig.SWARM_LISTEN_RADIUS.get(), now,
            e -> worthInvestigating(level, leader, e));
        if (focus != null) {
            startInvestigation(level, s, focus, now);
            return;
        }

        double dx = s.destX - s.lastX;
        double dz = s.destZ - s.lastZ;
        boolean arrived = s.hasDest && dx * dx + dz * dz < 64.0D;
        if (!s.hasDest || arrived || now >= s.destUntil) {
            s.clearStuck();
            planPatrol(level, s, leader, now);
        } else {
            s.nextThink = now + 20L;
        }
    }

    /** Свет виден только при прямой видимости; идти туда, где стреляет трипод, рой не будет. */
    private boolean worthInvestigating(ServerLevel level, Mob leader, SignalMap.Entry e) {
        double danger = MAConfig.APEX_DANGER_RADIUS.get();
        if (MAConfig.APEX_AVOIDANCE_ENABLED.get() && TripodTracker.nearTripod(level, e.x, e.z, danger)) return false;
        if (e.type != SignalMap.Type.LIGHT) return true;
        Vec3 from = leader.getEyePosition();
        Vec3 to = new Vec3(e.x, e.y + 1.5D, e.z);
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, leader));
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(to) < 4.0D;
    }

    private void startInvestigation(ServerLevel level, Swarm s, SignalMap.Entry e, long now) {
        BlockPos p = Standable.find(level, (int) Math.floor(e.x), (int) Math.floor(e.y), (int) Math.floor(e.z));
        s.state = Swarm.State.INVESTIGATE;
        s.hasDest = true;
        s.destX = p != null ? p.getX() + 0.5D : e.x;
        s.destY = p != null ? p.getY() : e.y;
        s.destZ = p != null ? p.getZ() + 0.5D : e.z;
        s.destVersion++;
        s.destUntil = now + 600L;
        s.focusId = e.id;
        s.nextThink = now + 20L;
    }

    // ------------------------------------------------------------ патруль по улицам

    private void planPatrol(ServerLevel level, Swarm s, Mob leader, long now) {
        GroundZeroCompat.DistrictInfo district = GroundZeroCompat.districtAt(level, (int) s.lastX, (int) s.lastZ);
        if (district == null) {
            // Вне города патруля нет: рой стоит и проверяет снова позже.
            s.hasDest = false;
            s.nextThink = now + 100L;
            return;
        }
        StreetGraph graph = graphFor(district);

        // Рой переехал в другой район либо его отнесло расследованием далеко от узла: привязываемся заново.
        boolean far = s.node < 0L || !graph.contains(s.node) || dist2(graph.nodeX(s.node), graph.nodeZ(s.node), s.lastX, s.lastZ) > 80.0D * 80.0D;
        if (s.districtKey != district.key() || far) {
            s.districtKey = district.key();
            s.node = graph.nearestNode(s.lastX, s.lastZ);
            s.prevNode = -1L;
        }
        if (s.node < 0L) {
            s.hasDest = false;
            s.nextThink = now + 100L;
            return;
        }

        double danger = MAConfig.APEX_DANGER_RADIUS.get();
        boolean avoidApex = MAConfig.APEX_AVOIDANCE_ENABLED.get();
        long next = graph.nextPatrolNode(s.node, s.prevNode, bound -> level.getRandom().nextInt(bound), n -> {
            if (s.isBlocked(n, now)) return false;
            double x = graph.nodeX(n);
            double z = graph.nodeZ(n);
            if (!level.hasChunkAt(new BlockPos((int) x, (int) s.lastY, (int) z))) return false;
            return !(avoidApex && TripodTracker.nearTripod(level, x, z, danger));
        });
        if (next < 0L) {
            s.hasDest = false;
            s.nextThink = now + 100L;
            return;
        }

        int x = (int) graph.nodeX(next);
        int z = (int) graph.nodeZ(next);
        int ground = GroundZeroCompat.surfaceY(level, x, z);
        int hint = ground == Integer.MIN_VALUE ? (int) s.lastY : ground + 1;
        BlockPos p = Standable.find(level, x, hint, z);
        if (p == null) {
            s.block(next, now + 2400L);
            s.nextThink = now + 20L;
            return;
        }

        s.prevNode = s.node;
        s.node = next;
        s.hasDest = true;
        s.destX = p.getX() + 0.5D;
        s.destY = p.getY();
        s.destZ = p.getZ() + 0.5D;
        s.destVersion++;
        s.destUntil = now + 900L;
        s.nextThink = now + 20L;
    }

    private static double dist2(double ax, double az, double bx, double bz) {
        double dx = ax - bx;
        double dz = az - bz;
        return dx * dx + dz * dz;
    }

    /** Живой лидер роя, если он загружен. Нужно командам отладки. */
    public Entity leaderEntity(ServerLevel level, Swarm s) {
        return s.leader == null ? null : level.getEntity(s.leader);
    }
}
