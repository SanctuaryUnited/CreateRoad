package dev.jonny.createroads.module;

import dev.jonny.createroads.road.*;
import java.util.*;

/**
 * Shortest arc-distance route over real junction topology, never proximity or projected overlap.
 */
public final class DecorationRoute {
  private DecorationRoute() {}

  public record Span(UUID road, double from, double to, boolean forward) {}

  private record Node(UUID road, double station) {}

  private record Edge(Node node, double cost) {}

  private record Visit(Node node, double cost) {}

  public static List<Span> find(
      Map<UUID, RoadSpline> roads,
      Collection<RoadJunction> junctions,
      UUID a,
      double start,
      UUID b,
      double end) {
    if (!roads.containsKey(a) || !roads.containsKey(b))
      throw new IllegalArgumentException("Road disappeared.");
    var paths = new HashMap<UUID, RoadPath>();
    var nodes = new HashMap<UUID, TreeMap<Double, Node>>();
    var graph = new HashMap<Node, List<Edge>>();
    java.util.function.BiFunction<UUID, Double, Node> add =
        (id, at) -> {
          if (!Double.isFinite(at) || at < 0 || at > 1)
            throw new IllegalArgumentException("Invalid route position.");
          double rounded = Math.round(at * 1e9) / 1e9d;
          return nodes
              .computeIfAbsent(id, k -> new TreeMap<>())
              .computeIfAbsent(rounded, t -> new Node(id, t));
        };
    var source = add.apply(a, start);
    var target = add.apply(b, end);
    for (var j : junctions) {
      var attached = new ArrayList<Node>();
      for (var attachment : j.attachments()) {
        var r = roads.get(attachment.road());
        if (r == null) continue;
        var path = paths.computeIfAbsent(r.id(), id -> new RoadPath(r));
        attached.add(
            add.apply(r.id(), path.distance(attachment.segment(), attachment.t()) / path.length));
      }
      for (var x : attached)
        for (var y : attached) if (!x.road.equals(y.road)) link(graph, x, y, 0);
    }
    for (var entry : nodes.entrySet()) {
      var path = paths.computeIfAbsent(entry.getKey(), id -> new RoadPath(roads.get(id)));
      Node prev = null;
      for (var n : entry.getValue().values()) {
        if (prev != null) {
          double cost = (n.station - prev.station) * path.length;
          link(graph, prev, n, cost);
          link(graph, n, prev, cost);
        }
        prev = n;
      }
    }
    var distance = new HashMap<Node, Double>();
    var parent = new HashMap<Node, Node>();
    var queue =
        new PriorityQueue<Visit>(
            Comparator.comparingDouble(Visit::cost)
                .thenComparing(v -> v.node.road)
                .thenComparingDouble(v -> v.node.station));
    distance.put(source, 0d);
    queue.add(new Visit(source, 0));
    while (!queue.isEmpty()) {
      var v = queue.remove();
      if (v.cost > distance.getOrDefault(v.node, Double.POSITIVE_INFINITY) + 1e-8) continue;
      if (v.node.equals(target)) break;
      for (var edge : graph.getOrDefault(v.node, List.of())) {
        double next = v.cost + edge.cost;
        if (next + 1e-8 < distance.getOrDefault(edge.node, Double.POSITIVE_INFINITY)) {
          distance.put(edge.node, next);
          parent.put(edge.node, v.node);
          queue.add(new Visit(edge.node, next));
        }
      }
    }
    if (!distance.containsKey(target))
      throw new IllegalArgumentException("These road sections have no connected route.");
    var ordered = new ArrayList<Node>();
    var node = target;
    ordered.add(node);
    while (!node.equals(source)) {
      node = parent.get(node);
      ordered.add(node);
    }
    Collections.reverse(ordered);
    var out = new ArrayList<Span>();
    for (int i = 1; i < ordered.size(); i++) {
      var x = ordered.get(i - 1);
      var y = ordered.get(i);
      if (!x.road.equals(y.road) || Math.abs(x.station - y.station) < 1e-9) continue;
      boolean forward = y.station > x.station;
      var span =
          new Span(x.road, Math.min(x.station, y.station), Math.max(x.station, y.station), forward);
      if (!out.isEmpty()
          && out.getLast().road.equals(span.road)
          && out.getLast().forward == forward) {
        var old = out.removeLast();
        span =
            new Span(span.road, Math.min(old.from, span.from), Math.max(old.to, span.to), forward);
      }
      out.add(span);
    }
    if (out.isEmpty()) throw new IllegalArgumentException("Choose two different points.");
    if (out.size() > 16)
      throw new IllegalArgumentException("Use at most 16 road sections in a decoration route.");
    return List.copyOf(out);
  }

  private static void link(Map<Node, List<Edge>> graph, Node a, Node b, double cost) {
    graph.computeIfAbsent(a, k -> new ArrayList<>()).add(new Edge(b, cost));
  }

  public static String side(String original, boolean initialForward, boolean forward) {
    return original.equals("BOTH") || initialForward == forward
        ? original
        : original.equals("LEFT") ? "RIGHT" : "LEFT";
  }
}
