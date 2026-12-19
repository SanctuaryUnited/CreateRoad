package dev.jonny.createroads.hybrid;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;

/** Directed graph used for player navigation. Geometry is immutable; no world access. */
public final class HybridRoutePlanner {
  public record StaticTile(BlockPos pos, int allowedDirection) {} // -1 permits both directions

  public record Edge(String target, List<V3> points, double cost) {}

  private final Map<String, V3> points = new HashMap<>();
  private final Map<String, List<Edge>> graph = new HashMap<>();

  private void node(String key, V3 p) {
    points.put(key, p);
    graph.computeIfAbsent(key, k -> new ArrayList<>());
    if (points.size() > 50000)
      throw new IllegalArgumentException("Route graph exceeds development budget");
  }

  private void edge(String a, String b, List<V3> line) {
    double cost = 0;
    for (int i = 1; i < line.size(); i++) cost += line.get(i).distance(line.get(i - 1));
    graph.get(a).add(new Edge(b, List.copyOf(line), cost));
  }

  private void pair(String a, String b) {
    edge(a, b, List.of(points.get(a), points.get(b)));
    edge(b, a, List.of(points.get(b), points.get(a)));
  }

  private static String block(BlockPos p) {
    return "b:" + p.asLong();
  }

  private static String road(UUID id, double d) {
    return "r:" + id + ":" + Math.round(d * 10000);
  }

  private static final Map<RoadSpline, RoadPath> PATHS =
      Collections.synchronizedMap(
          new LinkedHashMap<>() {
            protected boolean removeEldestEntry(Map.Entry<RoadSpline, RoadPath> e) {
              return size() > 256;
            }
          });

  private static RoadPath path(RoadSpline r) {
    return PATHS.computeIfAbsent(r, RoadPath::new);
  }

  public static List<V3> route(
      Collection<RoadSpline> roads,
      Collection<RoadJunction> junctions,
      List<StaticTile> tiles,
      Map<UUID, V3> adapters,
      V3 start,
      V3 end) {
    var g = new HybridRoutePlanner();
    var tileMap = new HashMap<BlockPos, StaticTile>();
    for (var t : tiles) {
      tileMap.put(t.pos, t);
      g.node(block(t.pos), new V3(t.pos.getX() + .5, t.pos.getY() + 1, t.pos.getZ() + .5));
    }
    for (var t : tiles)
      for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
        var n = t.pos.relative(dir);
        if (!tileMap.containsKey(n)) continue;
        var d = dir.get2DDataValue();
        if (t.allowedDirection >= 0
            && dir
                == net.minecraft.core.Direction.from2DDataValue(t.allowedDirection).getOpposite())
          continue;
        g.edge(block(t.pos), block(n), List.of(g.points.get(block(t.pos)), g.points.get(block(n))));
      }
    var stations = new HashMap<UUID, TreeSet<Double>>();
    var map = new HashMap<UUID, RoadSpline>();
    for (var r : roads) {
      var p = path(r);
      map.put(r.id(), r);
      stations.put(r.id(), new TreeSet<>(List.of(0d, p.length)));
    }
    for (var j : junctions)
      for (var a : j.attachments()) {
        var r = map.get(a.road());
        if (r != null) stations.get(r.id()).add(path(r).distance(a.segment(), a.t()));
      }
    for (var v : List.of(start, end))
      for (var r : roads) {
        var p = path(r);
        var hit = p.closest(v);
        var at = hit.position().add(0, RoadMeshBuilder.SURFACE_OFFSET, 0);
        if (at.distance(v) <= r.settings().maxWidth() / 2 + 2)
          stations.get(r.id()).add(hit.distance());
      }
    for (var r : roads) {
      var p = path(r);
      var ds = stations.get(r.id()).stream().toList();
      for (double d : ds)
        g.node(road(r.id(), d), p.at(d).position().add(0, RoadMeshBuilder.SURFACE_OFFSET, 0));
      for (int i = 1; i < ds.size(); i++) {
        double a = ds.get(i - 1), b = ds.get(i);
        int n = Math.max(1, (int) Math.ceil((b - a) / 2));
        if (n > 16000) throw new IllegalArgumentException("Road route edge is too long");
        var line = new ArrayList<V3>();
        for (int k = 0; k <= n; k++)
          line.add(p.at(a + (b - a) * k / n).position().add(0, RoadMeshBuilder.SURFACE_OFFSET, 0));
        if (r.settings().flow() == 0 || r.oneWayDirection() > 0)
          g.edge(road(r.id(), a), road(r.id(), b), line);
        if (r.settings().flow() == 0 || r.oneWayDirection() < 0) {
          Collections.reverse(line);
          g.edge(road(r.id(), b), road(r.id(), a), line);
        }
      }
    }
    for (var j : junctions) {
      if (!j.turningRestrictions().isEmpty()) continue;
      for (var a : j.attachments())
        for (var b : j.attachments()) {
          if (a == b || a.road().equals(b.road())) continue;
          var ra = map.get(a.road());
          var rb = map.get(b.road());
          if (ra == null || rb == null) continue;
          String ka = road(ra.id(), path(ra).distance(a.segment(), a.t())),
              kb = road(rb.id(), path(rb).distance(b.segment(), b.t()));
          g.edge(ka, kb, List.of(g.points.get(ka), g.points.get(kb)));
        }
    }
    adapters.forEach(
        (id, at) -> {
          if (!map.containsKey(id)) return;
          String r = road(id, 0);
          String nearest = null;
          double best = 1.6;
          for (var t : tiles) {
            var b = block(t.pos);
            var v = g.points.get(b);
            double d = v.distance(at);
            if (Math.abs(v.y() - at.y()) < .1 && d < best) {
              best = d;
              nearest = b;
            }
          }
          if (nearest != null) g.pair(nearest, r);
        });
    String from = g.nearest(start), to = g.nearest(end);
    if (from == null || to == null)
      throw new IllegalArgumentException("Select points on connected, loaded roads.");
    return g.shortest(from, to);
  }

  private String nearest(V3 v) {
    String best = null;
    double d = 4;
    for (var e : points.entrySet()) {
      double distance = e.getValue().distance(v);
      if (distance < d) {
        d = distance;
        best = e.getKey();
      }
    }
    return best;
  }

  private List<V3> shortest(String from, String to) {
    record Visit(String id, double cost) {}
    var costs = new HashMap<String, Double>();
    var previous = new HashMap<String, String>();
    var edges = new HashMap<String, Edge>();
    var queue = new PriorityQueue<Visit>(Comparator.comparingDouble(Visit::cost));
    costs.put(from, 0d);
    queue.add(new Visit(from, 0));
    while (!queue.isEmpty()) {
      var v = queue.remove();
      if (v.cost > costs.getOrDefault(v.id, Double.POSITIVE_INFINITY)) continue;
      if (v.id.equals(to)) break;
      for (var e : graph.get(v.id)) {
        double next = v.cost + e.cost;
        if (next < costs.getOrDefault(e.target, Double.POSITIVE_INFINITY)) {
          costs.put(e.target, next);
          previous.put(e.target, v.id);
          edges.put(e.target, e);
          queue.add(new Visit(e.target, next));
        }
      }
    }
    if (!costs.containsKey(to))
      throw new IllegalArgumentException("No legal route found in the loaded hybrid network.");
    var segments = new ArrayList<List<V3>>();
    for (String at = to; !at.equals(from); at = previous.get(at))
      segments.add(edges.get(at).points);
    Collections.reverse(segments);
    var result = new ArrayList<V3>();
    for (var line : segments)
      for (var v : line) if (result.isEmpty() || result.getLast().distance(v) > .001) result.add(v);
    if (result.isEmpty()) result.add(points.get(from));
    return List.copyOf(result);
  }
}
