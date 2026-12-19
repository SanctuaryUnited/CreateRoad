package dev.jonny.createroads.road;

import java.util.*;
import dev.jonny.createroads.anchor.TerrainDelta;

/** Bounded, conflict-aware deltas. Undo never restores an unrelated whole-world snapshot. */
public final class NetworkHistory {
  public record Entry(GeometryState.Input before, GeometryState.Input after,TerrainDelta terrain) {}

  private final Deque<Entry> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();

  private static GeometryState.Input authored(GeometryState.Input in) {
    var modules = new LinkedHashMap<>(in.modules());
    modules.values().removeIf(dev.jonny.createroads.crossing.CrossingData::automatic);
    return new GeometryState.Input(in.roads(), in.junctions(), modules);
  }

  public void record(GeometryState.Input before, GeometryState.Input after) {
    record(before,after,TerrainDelta.EMPTY);
  }

  public void record(GeometryState.Input before, GeometryState.Input after,TerrainDelta terrain) {
    before = authored(before);
    after = authored(after);
    if (before.equals(after) && terrain.blocks().isEmpty()) return;
    undo.addLast(new Entry(before, after,terrain));
    while (undo.size() > 20) undo.removeFirst();
    redo.clear();
  }

  public GeometryState.Input preview(GeometryState.Input current, boolean reverse) {
    var e = (reverse ? undo : redo).peekLast();
    if (e == null)
      throw new IllegalArgumentException(reverse ? "Nothing to undo." : "Nothing to redo.");
    return replay(current, reverse ? e.after : e.before, reverse ? e.before : e.after);
  }

  public void verifyClaims(net.minecraft.server.level.ServerPlayer player,boolean reverse) {
    var entry=(reverse?undo:redo).peekLast();
    if(entry!=null)entry.terrain.verifyClaims(player,reverse);
  }

  public void committed(GeometryState.Input before, GeometryState.Input after, boolean reverse) {
    committed(before,after,reverse,null);
  }

  public void committed(GeometryState.Input before, GeometryState.Input after, boolean reverse,
      net.minecraft.server.level.ServerPlayer player) {
    var original=(reverse?undo:redo).peekLast();
    var terrain=player==null?original.terrain:original.terrain.replay(player,reverse);
    before = authored(before);
    after = authored(after);
    if (reverse) {
      undo.removeLast();
      redo.addLast(new Entry(after, before,terrain));
    } else {
      redo.removeLast();
      undo.addLast(new Entry(before, after,terrain));
    }
  }

  public static GeometryState.Input replay(
      GeometryState.Input current, GeometryState.Input expected, GeometryState.Input target) {
    var roads = merge(current.roads(), expected.roads(), target.roads());
    var nodes = merge(current.junctions(), expected.junctions(), target.junctions());
    var modules = merge(current.modules(), expected.modules(), target.modules());
    for (var r : new ArrayList<>(roads.values()))
      if (!Objects.equals(r, current.roads().get(r.id()))) {
        var old = current.roads().get(r.id());
        roads.put(
            r.id(),
            new RoadSpline(
                r.id(),
                r.owner(),
                Math.max(r.revision(), old == null ? 0 : old.revision()) + 1,
                r.points(),
                r.settings(),
                r.junctions(),
                r.paint(),
                r.oneWayDirection()));
      }
    modules
        .values()
        .removeIf(
            m ->
                dev.jonny.createroads.crossing.CrossingData.automatic(m)
                    && m.roads().stream().anyMatch(id -> !roads.containsKey(id)));
    return new GeometryState.Input(roads, nodes, modules);
  }

  private static boolean equivalent(Object a, Object b) {
    if (a instanceof RoadSpline x && b instanceof RoadSpline y)
      return new RoadSpline(
              x.id(),
              x.owner(),
              0,
              x.points(),
              x.settings(),
              x.junctions(),
              x.paint(),
              x.oneWayDirection())
          .equals(
              new RoadSpline(
                  y.id(),
                  y.owner(),
                  0,
                  y.points(),
                  y.settings(),
                  y.junctions(),
                  y.paint(),
                  y.oneWayDirection()));
    return Objects.equals(a, b);
  }

  private static <T> Map<UUID, T> merge(
      Map<UUID, T> current, Map<UUID, T> expected, Map<UUID, T> target) {
    var out = new LinkedHashMap<>(current);
    var keys = new HashSet<>(expected.keySet());
    keys.addAll(target.keySet());
    for (UUID id : keys)
      if (!Objects.equals(expected.get(id), target.get(id))) {
        if (!equivalent(current.get(id), expected.get(id)))
          throw new IllegalArgumentException(
              "A later edit changed this selection. Undo canceled without changing the world.");
        if (target.containsKey(id)) out.put(id, target.get(id));
        else out.remove(id);
      }
    return out;
  }
}
