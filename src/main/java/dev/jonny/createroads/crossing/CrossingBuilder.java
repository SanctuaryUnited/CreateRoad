package dev.jonny.createroads.crossing;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.index.strtree.STRtree;

/** Transverse, at-grade intersections only. A railway never becomes a road-graph edge. */
public final class CrossingBuilder {
  private CrossingBuilder() {}

  public static final double HEIGHT_TOLERANCE = .2;

  public static final class Index {
    private final STRtree index = new STRtree();

    public Index(Collection<RailPath> rails) {
      for (var rail : rails) {
        var e = new Envelope();
        rail.points().forEach(p -> e.expandToInclude(p.x(), p.z()));
        index.insert(e, rail);
      }
      index.build();
    }

    @SuppressWarnings("unchecked")
    public List<RailPath> near(Envelope e) {
      return (List<RailPath>) (List<?>) index.query(e);
    }
  }

  public static RoadModule plan(RoadSpline road, Index rails) {
    var path = new RoadPath(road);
    var box = new Envelope();
    path.samples.forEach(s -> box.expandToInclude(s.position().x(), s.position().z()));
    box.expandBy(road.settings().maxWidth() / 2 + 2.2);
    var selected = new ArrayList<List<V3>>();
    var candidates = rails.near(box).stream().sorted(Comparator.comparing(RailPath::id)).toList();
    var connected = connectedCrossings(path, box, candidates);
    for (var rail : candidates) {
      if (!connected.contains(rail)) continue;
      // Preserve full contiguous spans inside this road's envelope; remote endpoints are clipped.
      var run = new ArrayList<V3>();
      for (int i = 1; i < rail.points().size(); i++) {
        var a = rail.points().get(i - 1);
        var b = rail.points().get(i);
        var clipped = clip(a, b, box);
        if (clipped == null) {
          if (run.size() > 1) selected.add(List.copyOf(run));
          run.clear();
          continue;
        }
        if (!run.isEmpty() && run.getLast().distance(clipped[0]) > 1e-5) {
          if (run.size() > 1) selected.add(List.copyOf(run));
          run.clear();
        }
        if (run.isEmpty()) run.add(clipped[0]);
        run.add(clipped[1]);
      }
      if (run.size() > 1) selected.add(List.copyOf(run));
    }
    return selected.isEmpty() ? null : CrossingData.module(road.id(), selected);
  }

  /** Tracks parallel to, and inside, the pavement can share the existing rail-infill renderer. */
  public static RoadModule streetRunning(RoadSpline road,Index index) {
    var path=new RoadPath(road);
    var envelope=new Envelope();
    for(var sample:path.samples)envelope.expandToInclude(sample.position().x(),sample.position().z());
    envelope.expandBy(road.settings().maxWidth()*.5);
    var sections=new ArrayList<List<V3>>();
    for(var rail:index.near(envelope).stream().sorted(Comparator.comparing(RailPath::id)).toList()) {
      var run=new ArrayList<V3>();
      double length=0;
      for(int i=1;i<rail.points().size();i++) {
        if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
        var segment=clip(rail.points().get(i-1),rail.points().get(i),envelope);
        if(segment==null) {
          if(length>=5)sections.add(List.copyOf(run));
          run.clear();
          length=0;
          continue;
        }
        var start=segment[0];
        var end=segment[1];
        var direction=end.sub(start);
        double horizontal=direction.horizontal();
        if(horizontal<1e-6)continue;
        int count=Math.max(1,(int)Math.ceil(horizontal));
        var forward=new V3(direction.x()/horizontal,0,direction.z()/horizontal);
        for(int j=0;j<count;j++) {
          var a=start.lerp(end,(double)j/count);
          var b=start.lerp(end,(double)(j+1)/count);
          var middle=a.lerp(b,.5);
          var sample=path.closest(middle);
          double lateral=Math.abs(middle.sub(sample.position()).dot(sample.right()));
          var deck=RoadMeshBuilder.edge(sample,middle.sub(sample.position()).dot(sample.right()),0);
          boolean fits=Math.abs(direction.y())/horizontal<=.08 && deck.distance(middle)<=1.1
              && Math.abs(deck.y()-middle.y())<=HEIGHT_TOLERANCE
              && Math.abs(forward.dot(sample.right()))<=.36
              && lateral+1.12<=path.half(sample);
          if(!fits || !run.isEmpty() && run.getLast().distance(a)>.02) {
            if(length>=5)sections.add(List.copyOf(run));
            run.clear();
            length=0;
          }
          if(!fits)continue;
          if(run.isEmpty())run.add(a);
          run.add(b);
          length+=a.distance(b);
        }
      }
      if(length>=5)sections.add(List.copyOf(run));
    }
    return sections.isEmpty()?null:CrossingData.module(road.id(),sections,CrossingData.STREET);
  }

  private record Endpoint(String dimension, String node, long x, long y, long z) {}

  private static Endpoint endpoint(RailPath rail, boolean start) {
    var node = start ? rail.startNode() : rail.endNode();
    if (node != null) return new Endpoint(rail.dimension(), node, 0, 0, 0);
    var p = start ? rail.points().getFirst() : rail.points().getLast();
    return new Endpoint(
        rail.dimension(),
        null,
        Math.round(p.x() * 1e6),
        Math.round(p.y() * 1e6),
        Math.round(p.z() * 1e6));
  }

  /** A graph edge crossing the centreline seeds the crossing, not its final physical width. */
  private static Set<RailPath> connectedCrossings(
      RoadPath road, Envelope box, List<RailPath> candidates) {
    var at = new HashMap<Endpoint, List<RailPath>>();
    for (var rail : candidates)
      for (boolean start : new boolean[] {true, false}) {
        var p = start ? rail.points().getFirst() : rail.points().getLast();
        // Connections outside this road's envelope must not pull unrelated nearby branches in.
        if (box.contains(p.x(), p.z()))
          at.computeIfAbsent(endpoint(rail, start), k -> new ArrayList<>()).add(rail);
      }
    var selected = new HashSet<RailPath>();
    var pending = new ArrayDeque<RailPath>();
    for (var rail : candidates)
      if (crosses(road, rail.points()) && selected.add(rail)) pending.add(rail);
    while (!pending.isEmpty()) {
      if (Thread.currentThread().isInterrupted())
        throw new java.util.concurrent.CancellationException();
      var rail = pending.removeFirst();
      for (boolean start : new boolean[] {true, false})
        for (var neighbor : at.getOrDefault(endpoint(rail, start), List.of()))
          if (selected.add(neighbor)) pending.add(neighbor);
    }
    return selected;
  }

  private static boolean crosses(RoadPath road, List<V3> rail) {
    for (int i = 1; i < rail.size(); i++) {
      var a = rail.get(i - 1);
      var b = rail.get(i);
      var u = b.sub(a);
      if (u.horizontal() < 1e-8 || Math.abs(u.y()) / u.horizontal() > .08) continue;
      for (int j = 1; j < road.samples.size(); j++) {
        var p = road.samples.get(j - 1).position();
        var q = road.samples.get(j).position();
        var v = q.sub(p);
        double det = u.x() * v.z() - u.z() * v.x();
        if (Math.abs(det) < 1e-7 * u.horizontal() * v.horizontal()) continue;
        var d = p.sub(a);
        double t = (d.x() * v.z() - d.z() * v.x()) / det;
        double s = (d.x() * u.z() - d.z() * u.x()) / det;
        if (t < -1e-7 || t > 1 + 1e-7 || s < -1e-7 || s > 1 + 1e-7) continue;
        double y = a.y() + u.y() * t, roadY = p.y() + v.y() * s + RoadMeshBuilder.SURFACE_OFFSET;
        if (Math.abs(y - roadY) <= HEIGHT_TOLERANCE) return true;
      }
    }
    return false;
  }

  private static V3[] clip(V3 a, V3 b, Envelope box) {
    double lo = 0, hi = 1;
    double[] p = {a.x(), a.z()},
        d = {b.x() - a.x(), b.z() - a.z()},
        min = {box.getMinX(), box.getMinY()},
        max = {box.getMaxX(), box.getMaxY()};
    for (int axis = 0; axis < 2; axis++) {
      if (Math.abs(d[axis]) < 1e-10) {
        if (p[axis] < min[axis] || p[axis] > max[axis]) return null;
        continue;
      }
      double x = (min[axis] - p[axis]) / d[axis], y = (max[axis] - p[axis]) / d[axis];
      lo = Math.max(lo, Math.min(x, y));
      hi = Math.min(hi, Math.max(x, y));
      if (hi - lo < 1e-8) return null;
    }
    return new V3[] {a.lerp(b, lo), a.lerp(b, hi)};
  }
}
