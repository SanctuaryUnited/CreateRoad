package dev.jonny.createroads.parking;

import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Committed deltas only: unrelated edits never enter the lot's undo. */
public final class ParkingJournal {
  private final Map<UUID, RoadSpline> rb = new LinkedHashMap<>(), ra = new LinkedHashMap<>();
  private final Map<UUID, RoadJunction> nb = new LinkedHashMap<>(), na = new LinkedHashMap<>();
  private final Map<UUID, RoadModule> mb = new LinkedHashMap<>(), ma = new LinkedHashMap<>();
  private final Set<UUID> r = new HashSet<>(), n = new HashSet<>(), m = new HashSet<>();

  private dev.jonny.createroads.anchor.TerrainDelta terrain=dev.jonny.createroads.anchor.TerrainDelta.EMPTY;

  public void terrain(dev.jonny.createroads.anchor.TerrainDelta delta){
    if(!delta.blocks().isEmpty())terrain=delta;
  }

  public dev.jonny.createroads.anchor.TerrainDelta terrain(){return terrain;}

  public void committed(GeometryState.Input b, GeometryState.Input a) {
    collect(b.roads(), a.roads(), r, rb, ra);
    collect(b.junctions(), a.junctions(), n, nb, na);
    collect(b.modules(), a.modules(), m, mb, ma);
  }

  private static <T> void collect(
      Map<UUID, T> b, Map<UUID, T> a, Set<UUID> touched, Map<UUID, T> first, Map<UUID, T> last) {
    var ids = new HashSet<>(b.keySet());
    ids.addAll(a.keySet());
    for (UUID id : ids)
      if (!Objects.equals(b.get(id), a.get(id))) {
        if (touched.add(id) && b.containsKey(id)) first.put(id, b.get(id));
        if (a.containsKey(id)) last.put(id, a.get(id));
        else last.remove(id);
      }
  }

  public GeometryState.Input before() {
    return new GeometryState.Input(rb, nb, mb);
  }

  public GeometryState.Input after() {
    return new GeometryState.Input(ra, na, ma);
  }
}
