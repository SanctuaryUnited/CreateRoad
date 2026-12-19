package dev.jonny.createroads.module;

import dev.jonny.createroads.collision.RoadCollisionRaster.Box;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Matching authored styles follow the rounded exterior; no connector crosses a drivable arm. */
final class DecorationJunctionBuilder {
  private record Candidate(RoadModule module, RoadPath path, double distance) {}

  static boolean replaces(
      RoadModule source,
      RoadSpline road,
      JunctionMeshBuilder.Patch patch,
      Collection<RoadModule> modules,
      Map<UUID, RoadSpline> roads) {
    return replaces(source, road, patch, modules, roads, new HashMap<>());
  }

  private static boolean replaces(
      RoadModule source,
      RoadSpline road,
      JunctionMeshBuilder.Patch patch,
      Collection<RoadModule> modules,
      Map<UUID, RoadSpline> roads,
      Map<UUID, RoadPath> paths) {
    if (!source.enabled() || !source.decorative() || source.type().equals("road_sign")) return false;
    var path = paths.computeIfAbsent(road.id(), id -> new RoadPath(road));
    for (var node : patch.junctions()) {
      boolean own =
          node.attachments().stream()
              .anyMatch(
                  a -> a.road().equals(road.id()) && covers(source, path, a.segment(), a.t()));
      if (!own) continue;
      for (var other : modules) {
        if (!other.enabled() || other.roads().size() != 1
            || other.roads().contains(road.id())
            || !source.sameStyle(other)) continue;
        var r = roads.get(other.roads().getFirst());
        if (r == null) continue;
        var otherPath = paths.computeIfAbsent(r.id(), id -> new RoadPath(r));
        if (node.attachments().stream()
            .anyMatch(a -> a.road().equals(r.id()) && covers(other, otherPath, a.segment(), a.t())))
          return true;
      }
    }
    return false;
  }

  private static boolean covers(RoadModule m, RoadPath path, int segment, double t) {
    double d = path.distance(segment, t);
    return d >= m.from() * path.length - 1e-6 && d <= m.to() * path.length + 1e-6;
  }

  static void append(
      RoadModule source,
      RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,
      Collection<RoadModule> modules,
      Map<UUID, RoadSpline> roads,
      List<RoadMeshBuilder.Quad> faces,
      List<Box> collision) {
    var legacy = new ArrayList<JunctionMeshBuilder.Patch>();
    for (var patch : patches) {
      if (!replaces(source, road, patch, modules, roads)) {
        legacy.add(patch);
        continue;
      }
      appendBoundary(source, patch, modules, roads, faces, collision);
    }
    appendLegacy(source, road, legacy, modules, roads, faces, collision);
  }

  private static void appendBoundary(
      RoadModule source,
      JunctionMeshBuilder.Patch patch,
      Collection<RoadModule> modules,
      Map<UUID, RoadSpline> roads,
      List<RoadMeshBuilder.Quad> faces,
      List<Box> collision) {
    var paths = new HashMap<UUID, RoadPath>();
    var local =
        modules.stream()
            .filter(
                m ->
                    m.enabled() && m.decorative()
                        && m.type().equals(source.type())
                        && m.roads().size() == 1
                        && patch.roads().contains(m.roads().getFirst())
                        && roads.containsKey(m.roads().getFirst())
                        && replaces(
                            m, roads.get(m.roads().getFirst()), patch, modules, roads, paths))
            .sorted(Comparator.comparing(RoadModule::id))
            .toList();
    for (var run : patch.joinedDecorationRuns()) {
      boolean closed = closed(run);
      double runLength = run.stream().mapToDouble(e -> e.a().sub(e.b()).horizontal()).sum();
      var frames = frames(patch, run);
      double station = 0;
      for (int i = 0; i < run.size(); i++) {
        var edge = run.get(i);
        double length = edge.a().sub(edge.b()).horizontal(), from = station;
        station += length;
        if (length < 1e-8) continue;
        var middle = edge.a().lerp(edge.b(), .5);
        var candidates = new ArrayList<Candidate>();
        for (var m : local) {
          var path = paths.computeIfAbsent(m.roads().getFirst(), id -> new RoadPath(roads.get(id)));
          var sample = path.closest(middle);
          if (sample.distance() < m.from() * path.length - 1e-6
              || sample.distance() > m.to() * path.length + 1e-6) continue;
          int side = middle.sub(sample.position()).dot(sample.right()) >= 0 ? 1 : -1;
          if (m.side().equals("LEFT") && side < 0 || m.side().equals("RIGHT") && side > 0) continue;
          var original = RoadMeshBuilder.edge(sample, side * path.half(sample), 0);
          double gap = original.sub(middle).horizontal();
          if (gap <= 3.6 && Math.abs(original.y() - middle.y()) <= 1.2)
            candidates.add(new Candidate(m, path, gap));
        }
        candidates.sort(
            Comparator.comparingDouble(Candidate::distance).thenComparing(c -> c.module.id()));
        if (candidates.isEmpty()) continue;
        var a = candidates.getFirst();
        var b =
            candidates.stream()
                .filter(c -> !c.path.road.id().equals(a.path.road.id()))
                .findFirst()
                .orElse(null);
        boolean connected =
            b != null
                && a.module.sameStyle(b.module)
                && patch.connects(a.path.road.id(), b.path.road.id());
        if (!connected && a.distance > .35) continue;
        UUID owner =
            connected && b.module.id().compareTo(a.module.id()) < 0 ? b.module.id() : a.module.id();
        if (!source.id().equals(owner)) continue;
        var made = new ArrayList<RoadMeshBuilder.Quad>();
        var ignored = new ArrayList<Box>();
        var sa = frames.get(i);
        var sb = frames.get(i + 1);
        boolean bollard = source.type().equals("roadside"),
            steel = source.decorationStyle().equals("STEEL") || source.woodenPosts();
        if (!bollard) ModuleMeshBuilder.decorationSpan(source, made, ignored, sa, sb, 0, 0);
        if (steel || bollard || source.type().equals("fence")) {
          double interval = bollard ? 4 : 2.5;
          double originalInterval = interval;
          // Distribute stations around the entire ring instead of leaving a short closing gap.
          if (closed) interval = runLength / Math.max(1, Math.round(runLength / interval));
          double post = Math.ceil((from - 1e-8) / interval) * interval;
          if (post < station - 1e-8) {
            double t = Math.clamp((post - from) / length, 0, 1);
            var head = interpolate(sa, sb, t);
            var forward = sb.position().sub(sa.position()).normalized().mul(.12);
            var tail =
                new RoadSpline.Sample(
                    head.position().add(forward), head.right(), 0, 0, 0, head.bank());
            if (postClear(patch, head.position(), source, local, paths, roads, originalInterval))
              ModuleMeshBuilder.beam(
                  made,
                  ignored,
                  head,
                  tail,
                  -.06,
                  .06,
                  -.06,
                  .06,
                  0,
                  source.type().equals("fence") ? 1.2 : .92,
                  source.woodenPosts() ? 0xff806044 : 0xff000000 | source.decorationColor());
          }
        }
        for (var q : made)
          for (var piece : patch.decorationInside(q)) {
            faces.add(piece);
            ModuleMeshBuilder.bounds(
                collision, List.of(piece.a(), piece.b(), piece.c(), piece.d()));
          }
      }
    }
  }

  private static boolean postClear(
      JunctionMeshBuilder.Patch patch,
      V3 position,
      RoadModule source,
      List<RoadModule> local,
      Map<UUID, RoadPath> paths,
      Map<UUID, RoadSpline> roads,
      double interval) {
    for (var m : local) {
      if (!source.sameStyle(m)) continue;
      var path = paths.computeIfAbsent(m.roads().getFirst(), id -> new RoadPath(roads.get(id)));
      var s = path.closest(position);
      double start = m.from() * path.length;
      double d = start + Math.rint((s.distance() - start) / interval) * interval;
      if (d < start || d >= m.to() * path.length) continue;
      var at = path.at(d);
      for (int side : new int[] {-1, 1}) {
        if (m.side().equals("LEFT") && side < 0 || m.side().equals("RIGHT") && side > 0) continue;
        var original = RoadMeshBuilder.edge(at, side * (path.half(at) - .15), 0);
        if (!patch.decorationRegion(original)
            && original.sub(position).horizontal() < interval * .7) return false;
      }
    }
    return true;
  }

  private static RoadSpline.Sample interpolate(RoadSpline.Sample a, RoadSpline.Sample b, double t) {
    return new RoadSpline.Sample(
        a.position().lerp(b.position(), t),
        a.right().lerp(b.right(), t),
        0,
        0,
        0,
        a.bank() * (1 - t) + b.bank() * t);
  }

  private static boolean closed(List<JunctionMeshBuilder.Patch.Edge> run) {
    return !run.isEmpty() && run.getFirst().a().distance(run.getLast().b()) < 1e-7;
  }

  private static List<RoadSpline.Sample> frames(
      JunctionMeshBuilder.Patch patch, List<JunctionMeshBuilder.Patch.Edge> run) {
    var normals = new ArrayList<V3>();
    for (var edge : run) {
      var d = edge.b().sub(edge.a());
      var n = new V3(d.z(), 0, -d.x()).normalized();
      if (!patch.decorationInterior(edge.a().lerp(edge.b(), .5).add(n.mul(.05)))) n = n.mul(-1);
      normals.add(n);
    }
    boolean closed = closed(run);
    var out = new ArrayList<RoadSpline.Sample>();
    for (int i = 0; i <= run.size(); i++) {
      var n = normals.get(Math.min(i, run.size() - 1));
      if ((i > 0 && i < run.size()) || closed) {
        var previous = normals.get(i == 0 || i == run.size() ? run.size() - 1 : i - 1);
        if (closed && i == run.size()) n = normals.getFirst();
        var sum = previous.add(n);
        double denom = sum.dot(n);
        if (denom > 1e-6) n = sum.mul(1 / denom);
        if (n.horizontal() > 2) n = n.normalized().mul(2);
      }
      var boundary = i == run.size() ? run.getLast().b() : run.get(i).a();
      var p = boundary.add(n.mul(.15));
      double slope =
          (patch.height(p.x() + n.x() * .05, p.z() + n.z() * .05)
                  - patch.height(p.x() - n.x() * .05, p.z() - n.z() * .05))
              / .1;
      out.add(
          new RoadSpline.Sample(
              new V3(p.x(), patch.height(p.x(), p.z()) - RoadMeshBuilder.SURFACE_OFFSET, p.z()),
              n,
              0,
              0,
              0,
              Math.toDegrees(Math.atan(slope))));
    }
    return out;
  }

  private static void appendLegacy(
      RoadModule source,
      RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,
      Collection<RoadModule> modules,
      Map<UUID, RoadSpline> roads,
      List<RoadMeshBuilder.Quad> faces,
      List<Box> collision) {
    if (!source.enabled() || !source.decorative()) return;
    var paths = new HashMap<UUID, RoadPath>();
    for (var patch : patches) {
      var local =
          modules.stream()
              .filter(
                  m ->
                      m.enabled() && m.decorative()
                          && m.roads().size() == 1
                          && patch.roads().contains(m.roads().getFirst())
                          && roads.containsKey(m.roads().getFirst()))
              .sorted(Comparator.comparing(RoadModule::id))
              .toList();
      for (var run : patch.exteriorRuns()) {
        double distance = 0, nextPost = 0;
        for (var edge : run) {
          double length = edge.a().distance(edge.b()), station = distance;
          distance += length;
          if (length < 1e-7) continue;
          var middle = edge.a().lerp(edge.b(), .5);
          if (!patch.roundedDecorationEdge(middle)) continue;
          var candidates = new ArrayList<Candidate>();
          for (var m : local) {
            var r = roads.get(m.roads().getFirst());
            var path = paths.computeIfAbsent(r.id(), id -> new RoadPath(r));
            var s = path.closest(middle);
            if (s.distance() < m.from() * path.length - 1e-6
                || s.distance() > m.to() * path.length + 1e-6) continue;
            int side = middle.sub(s.position()).dot(s.right()) >= 0 ? 1 : -1;
            if (m.side().equals("LEFT") && side < 0 || m.side().equals("RIGHT") && side > 0)
              continue;
            var original = RoadMeshBuilder.edge(s, side * path.half(s), 0);
            double gap = original.sub(middle).horizontal();
            if (gap <= 3.6 && Math.abs(original.y() - middle.y()) <= 1.2)
              candidates.add(new Candidate(m, path, gap));
          }
          candidates.sort(
              Comparator.comparingDouble(Candidate::distance).thenComparing(c -> c.module.id()));
          if (candidates.size() < 2) continue;
          var a = candidates.getFirst();
          var b =
              candidates.stream()
                  .filter(c -> !c.path.road.id().equals(a.path.road.id()))
                  .findFirst()
                  .orElse(null);
          if (b == null
              || !a.module.sameStyle(b.module)
              || !patch.connects(a.path.road.id(), b.path.road.id())) continue;
          UUID owner = a.module.id().compareTo(b.module.id()) < 0 ? a.module.id() : b.module.id();
          if (!owner.equals(source.id())) continue;
          var delta = edge.b().sub(edge.a());
          var right = new V3(delta.z(), 0, -delta.x()).normalized();
          if (!patch.contains(middle.x() + right.x() * .05, middle.z() + right.z() * .05))
            right = right.mul(-1);
          var start = edge.a();
          var end = edge.b();
          if (new V3(delta.z(), 0, -delta.x()).dot(right) < 0) {
            start = edge.b();
            end = edge.a();
          }
          var sa = sample(patch, start, right);
          var sb = sample(patch, end, right);
          boolean steel = source.decorationStyle().equals("STEEL") || source.woodenPosts(),
              bollard = source.type().equals("roadside");
          if (source.type().equals("road_sign")) continue;
          int color = 0xff000000 | source.decorationColor();
          if (!bollard) ModuleMeshBuilder.decorationSpan(source, faces, collision, sa, sb, 0, 0);
          double interval = bollard ? 4 : 2.5;
          if ((steel || bollard || source.type().equals("fence")) && station >= nextPost) {
            nextPost = station + interval;
            var post = sample(patch, middle, right);
            var tail = sample(patch, middle.add(end.sub(start).normalized().mul(.12)), right);
            ModuleMeshBuilder.beam(
                faces,
                collision,
                post,
                tail,
                -.06,
                .06,
                -.06,
                .06,
                0,
                .92,
                source.woodenPosts() ? 0xff806044 : color);
          }
        }
      }
    }
  }

  private static RoadSpline.Sample sample(JunctionMeshBuilder.Patch patch, V3 boundary, V3 inward) {
    var p = boundary.add(inward.mul(.1));
    double y = patch.height(p.x(), p.z()) - RoadMeshBuilder.SURFACE_OFFSET;
    double slope =
        (patch.height(p.x() + inward.x() * .05, p.z() + inward.z() * .05)
                - patch.height(p.x() - inward.x() * .05, p.z() - inward.z() * .05))
            / .1;
    return new RoadSpline.Sample(
        new V3(p.x(), y, p.z()), inward, 0, 0, 0, Math.toDegrees(Math.atan(slope)));
  }
}
