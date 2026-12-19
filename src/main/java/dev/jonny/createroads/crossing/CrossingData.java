package dev.jonny.createroads.crossing;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.RoadModule;
import java.util.*;

/** Derived data, not an authored attachment or a lane-navigation connection. */
public final class CrossingData {
  public static final String TYPE = "level_crossing";

  public static final String STREET = "street_running";

  public static boolean street(RoadModule module) { return module.type().equals(STREET); }

  private CrossingData() {}

  public static boolean automatic(RoadModule m) {
    return m.type().equals(TYPE) || street(m);
  }

  public static RoadModule module(UUID road, List<List<V3>> paths) {
    return module(road,paths,TYPE);
  }

  static RoadModule module(UUID road,List<List<V3>> paths,String type) {
    var s = new StringBuilder();
    int count = 0;
    for (var path : paths) {
      if (!s.isEmpty()) s.append('|');
      boolean first = true;
      for (var p : path) {
        if (++count > 1024)
          throw new IllegalArgumentException("Crossing section exceeds 1024 rail samples.");
        if (!first) s.append(';');
        first = false;
        s.append(p.x()).append(',').append(p.y()).append(',').append(p.z());
      }
    }
    if (s.length() > 60000) throw new IllegalArgumentException("Crossing section is too large.");
    return new RoadModule(
        RoadModule.identity(road, type), type, List.of(road), Map.of("paths", s.toString()));
  }

  public static List<List<V3>> paths(RoadModule m) {
    if (!automatic(m)
        || m.roads().size() != 1
        || m.parameters().size() != 1
        || !m.parameters().containsKey("paths")
        || !m.piers().isEmpty()
        || m.parameters().get("paths").length() > 60000)
      throw new IllegalArgumentException("Invalid automatic crossing module.");
    var result = new ArrayList<List<V3>>();
    int count = 0;
    for (var part : m.parameters().get("paths").split("\\|")) {
      var path = new ArrayList<V3>();
      for (var vertex : part.split(";")) {
        if (++count > 1024) throw new IllegalArgumentException("Too many crossing samples.");
        var xyz = vertex.split(",");
        if (xyz.length != 3) throw new IllegalArgumentException("Invalid crossing vertex.");
        var p =
            new V3(
                Double.parseDouble(xyz[0]), Double.parseDouble(xyz[1]), Double.parseDouble(xyz[2]));
        if (!p.finite()
            || Math.abs(p.x()) > 30000000
            || Math.abs(p.z()) > 30000000
            || Math.abs(p.y()) > 60000000)
          throw new IllegalArgumentException("Crossing outside world coordinate bounds.");
        path.add(p);
      }
      if (path.size() < 2) throw new IllegalArgumentException("Crossing needs a rail span.");
      result.add(List.copyOf(path));
    }
    return List.copyOf(result);
  }
}
