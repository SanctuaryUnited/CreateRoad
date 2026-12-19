package dev.jonny.createroads.road;

import dev.jonny.createroads.math.V3;
import java.util.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.overlayng.*;

/** Geometry-derived approach paint. Only explicit graph connections provide turning exits. */
public final class JunctionPaintBuilder {
  private static final GeometryFactory GF = new GeometryFactory();

  public enum Turn {
    LEFT,
    STRAIGHT,
    RIGHT
  }

  public record Approach(
      UUID road,
      UUID junction,
      int sign,
      List<Integer> incoming,
      Set<Turn> turns,
      double crosswalkNear,
      double crosswalkFar,
      double stop,
      double arrow,
      boolean stopVisible) {}

  public record Paint(
      Geometry white, Geometry clear, List<Approach> approaches, Map<Integer, Geometry> layers) {}

  private record Arm(RoadSpline road, RoadPath path, double anchor, int sign, V3 outward) {}

  /** A single shallow ramp joins a road that continues through the node in both directions. */
  static UUID mergeMainline(RoadJunction junction, Map<UUID, RoadSpline> roads) {
    if (junction.attachments().size() != 2) return null;
    RoadJunction.Attachment middle = null, end = null;
    for (var attachment : junction.attachments()) {
      var road = roads.get(attachment.road());
      if (road == null) return null;
      boolean endpoint = attachment.segment() == 0 && attachment.t() < 1e-6
          || attachment.segment() == road.segments() - 1 && attachment.t() > 1 - 1e-6;
      if (endpoint) end = attachment;
      else middle = attachment;
    }
    if (middle == null || end == null || middle.road().equals(end.road())) return null;
    if (junction.kind().equals("RAMP")) return middle.road();
    var a = roads.get(middle.road()).tangent(middle.segment(),middle.t());
    var b = roads.get(end.road()).tangent(end.segment(),end.t());
    var across = new V3(a.x(),0,a.z()).normalized();
    var ramp = new V3(b.x(),0,b.z()).normalized();
    return Math.abs(across.dot(ramp)) >= Math.cos(Math.toRadians(30)) ? middle.road() : null;
  }

  public static Paint build(
      Map<UUID, RoadSpline> roads,
      Collection<RoadJunction> junctions,
      V3 origin,
      Geometry footprint,
      Geometry mask,
      Geometry core) {
    List<Geometry> white = new ArrayList<>(), clear = new ArrayList<>();
    List<Approach> layouts = new ArrayList<>();
    Map<Integer, List<Geometry>> layers = new LinkedHashMap<>();
    Map<UUID, RoadPath> paths = new HashMap<>();
    for (var junction : junctions) {
      List<Arm> arms = new ArrayList<>();
      for (var a : junction.attachments()) {
        var r = roads.get(a.road());
        if (r == null) continue;
        var path = paths.computeIfAbsent(r.id(), id -> new RoadPath(r));
        double d = path.distance(a.segment(), a.t());
        V3 tangent = r.tangent(a.segment(), a.t());
        if (d > .2) arms.add(new Arm(r, path, d, -1, tangent.mul(-1)));
        if (d < path.length - .2) arms.add(new Arm(r, path, d, 1, tangent));
      }
      if (arms.size() < 3) continue;
      var mainline = mergeMainline(junction,roads);
      var guidePaint = junction.showLaneGuides()
          ? guides(arms, junction, origin, core, footprint, mainline) : List.<Geometry>of();
      white.addAll(guidePaint);
      layers
          .computeIfAbsent(arms.getFirst().road.paint().line(0xfff3f1e8), k -> new ArrayList<>())
          .addAll(guidePaint);
      if (junction.kind().equals("RAMP") || mainline != null) {
        var gore = chevrons(arms, origin, footprint);
        white.addAll(gore);
        layers
            .computeIfAbsent(arms.getFirst().road.paint().line(0xfff3f1e8), k -> new ArrayList<>())
            .addAll(gore);
        continue; // Freeway merges do not receive automatic crosswalks, stop bars or turn arrows.
      }
      for (var arm : arms) {
        int paintStart = white.size();
        double available = arm.sign > 0 ? arm.path.length - arm.anchor : arm.anchor;
        double near = 0;
        for (; near < Math.min(96, available); near += .5) {
          var sample = arm.path.at(arm.anchor + arm.sign * near);
          V3 l = RoadMeshBuilder.edge(sample, -arm.path.half(sample), 0),
              r = RoadMeshBuilder.edge(sample, arm.path.half(sample), 0);
          if (near > 1
              && !core.intersects(
                  GF.createLineString(new Coordinate[] {c(l, origin), c(r, origin)}))) break;
        }
        near += .65;
        var manual =
            junction.markingOverrides().get(JunctionApproachStyle.key(arm.road.id(), arm.sign));
        if (manual != null && manual.crosswalk() >= 0) near = manual.crosswalk();
        double far = near + (manual == null ? 2.4 : manual.depth()),
            stop = manual != null && manual.stop() >= 0 ? manual.stop() : far + .8,
            arrow = manual != null && manual.arrow() >= 0 ? manual.arrow() : Math.max(far, stop) + 3;
        if (far + .3 >= available) continue;
        // Internal short links between clustered intersections must remain clear.
        boolean internal = false;
        for (var other : junctions)
          if (!other.id().equals(junction.id()))
            for (var a : other.attachments())
              if (a.road().equals(arm.road.id())) {
                double delta = (arm.path.distance(a.segment(), a.t()) - arm.anchor) * arm.sign;
                if (delta > 0 && delta < arrow + 4) internal = true;
              }
        if (internal) continue;
        var settings = arm.road.settings();
        var flags = settings.junctionMarkings();
        List<Integer> incoming = new ArrayList<>();
        Set<Turn> turns = EnumSet.noneOf(Turn.class);
        V3 forward = arm.outward.mul(-1);
        for (var exit : arms)
          if (exit != arm && hasOutgoingLane(exit)) {
            double dot = forward.dot(exit.outward);
            if (dot < -.9) continue;
            Turn turn = classifyTurn(forward, exit.outward);
            if (!junction.turningRestrictions().contains(turn.name())) turns.add(turn);
          }
        for (int lane = 0; lane < laneCount(arm); lane++)
          if (open(arm, lane) && arm.road.laneDirection(lane) == -arm.sign) incoming.add(lane);
        boolean stopVisible = flags.stopLines() && (manual == null || manual.stopVisible())
            && !incoming.isEmpty() && stop + .35 < available;
        layouts.add(
            new Approach(
                arm.road.id(),
                junction.id(),
                arm.sign,
                List.copyOf(incoming),
                Set.copyOf(turns),
                near,
                far,
                stop,
                arrow,
                stopVisible));
        double half = arm.path.laneCount(arm.path.at(arm.anchor)) * settings.laneWidth() / 2;
        if (flags.crosswalks() && (manual == null || manual.crosswalkVisible())) {
          clear.add(band(arm, 0, far + .1, -half, half, origin));
          for (double x = -half + .15;
              x < half - .1;
              x += manual == null ? .95 : manual.stripe() + manual.gap())
            white.add(
                band(
                    arm,
                    near,
                    far,
                    x,
                    Math.min(x + (manual == null ? .5 : manual.stripe()), half - .1),
                    origin));
        }
        if (stopVisible) {
          int first = Collections.min(incoming), last = Collections.max(incoming);
          white.add(
              band(
                  arm,
                  stop,
                  stop + .3,
                  arm.path.boundary(first, arm.path.at(arm.anchor)) + .07,
                  arm.path.boundary(last + 1, arm.path.at(arm.anchor)) - .07,
                  origin));
        }
        if (flags.arrows() && !incoming.isEmpty() && arrow + 3 < available) {
          // Order lanes from the median toward the outside in travel coordinates.
          incoming.sort(
              Comparator.comparingDouble(
                  lane -> Math.abs(arm.path.laneOffset(lane, arm.path.at(arm.anchor)))));
          for (int i = 0; i < incoming.size(); i++) {
            Set<Turn> laneTurns = EnumSet.copyOf(turns);
            if (incoming.size() > 1) {
              Turn inner =
                  settings.trafficSide() == RoadSettings.TrafficSide.RIGHT ? Turn.LEFT : Turn.RIGHT;
              Turn outer = inner == Turn.LEFT ? Turn.RIGHT : Turn.LEFT;
              if (i > 0) laneTurns.remove(inner);
              if (i < incoming.size() - 1) laneTurns.remove(outer);
              if (laneTurns.isEmpty()) laneTurns.addAll(turns);
            }
            double offset = arm.path.laneOffset(incoming.get(i), arm.path.at(arm.anchor));
            var sample = arm.path.at(arm.anchor + arm.sign * (arrow + 3));
            V3 base = RoadMeshBuilder.edge(sample, offset, 0);
            V3 f = arm.road.tangent(sample.segment(), sample.t()).mul(-arm.sign);
            V3 rr = new V3(-f.z(), 0, f.x()).normalized();
            for (Turn turn : laneTurns) white.add(arrow(base, f, rr, turn, origin));
          }
        }
        if (white.size() > paintStart)
          layers
              .computeIfAbsent(arm.road.paint().line(0xfff3f1e8), k -> new ArrayList<>())
              .addAll(white.subList(paintStart, white.size()));
      }
    }
    Geometry clip = OverlayNGRobust.overlay(footprint, mask, OverlayNG.INTERSECTION);
    Map<Integer, Geometry> colored = new LinkedHashMap<>();
    layers.forEach(
        (color, parts) ->
            colored.put(
                color, OverlayNGRobust.overlay(union(parts), clip, OverlayNG.INTERSECTION)));
    return new Paint(
        OverlayNGRobust.overlay(union(white), clip, OverlayNG.INTERSECTION),
        union(clear),
        List.copyOf(layouts),
        Map.copyOf(colored));
  }

  private static List<Geometry> guides(
      List<Arm> arms, RoadJunction junction, V3 origin, Geometry core, Geometry footprint, UUID mainline) {
    List<Geometry> out = new ArrayList<>();
    for (var from : arms) {
      if (!from.road.paint().guides()) continue;
      List<Integer> incoming = new ArrayList<>();
      for (int lane = 0; lane < laneCount(from); lane++)
        if (open(from, lane) && from.road.laneDirection(lane) == -from.sign) incoming.add(lane);
      incoming.sort(
          Comparator.comparingDouble(
              i -> Math.abs(from.path.laneOffset(i, from.path.at(from.anchor)))));
      for (var to : arms) {
        if (to == from || from.outward.mul(-1).dot(to.outward) < -.9) continue;
        if (from.road.id().equals(mainline) && to.road.id().equals(mainline)) continue;
        var turn = classifyTurn(from.outward.mul(-1), to.outward);
        if (junction.turningRestrictions().contains(turn.name())) continue;
        boolean through =
            arms.stream()
                .anyMatch(
                    exit ->
                        exit != from
                            && hasOutgoingLane(exit)
                            && classifyTurn(from.outward.mul(-1), exit.outward) == Turn.STRAIGHT
                            && !junction.turningRestrictions().contains(Turn.STRAIGHT.name()));
        // Default paint guides the through lanes. Drawing every possible turning trajectory
        // simultaneously makes a busy intersection unreadable; Y/fork-only exits still curve.
        if (through && turn != Turn.STRAIGHT) continue;
        List<Integer> outgoing = new ArrayList<>();
        for (int lane = 0; lane < laneCount(to); lane++)
          if (open(to, lane) && to.road.laneDirection(lane) == to.sign) outgoing.add(lane);
        outgoing.sort(
            Comparator.comparingDouble(
                i -> Math.abs(to.path.laneOffset(i, to.path.at(to.anchor)))));
        if (outgoing.isEmpty()) continue;
        for (int rank = 0; rank < incoming.size(); rank++) {
          boolean inner =
              from.road.settings().trafficSide() == RoadSettings.TrafficSide.RIGHT
                  ? turn == Turn.LEFT
                  : turn == Turn.RIGHT;
          boolean outer =
              from.road.settings().trafficSide() == RoadSettings.TrafficSide.RIGHT
                  ? turn == Turn.RIGHT
                  : turn == Turn.LEFT;
          if (incoming.size() > 1 && (inner && rank != 0 || outer && rank != incoming.size() - 1))
            continue;
          double reach =
              Math.max(from.road.settings().maxWidth(), to.road.settings().maxWidth()) * .7 + 2;
          var sa = from.path.at(from.anchor + from.sign * reach);
          var sb = to.path.at(to.anchor + to.sign * reach);
          double la = from.path.laneOffset(incoming.get(rank), sa),
              lb = to.path.laneOffset(outgoing.get(Math.min(rank, outgoing.size() - 1)), sb);
          V3 a = RoadMeshBuilder.edge(sa, la, 0), d = RoadMeshBuilder.edge(sb, lb, 0);
          double handle = a.distance(d) * .42;
          V3 b = a.add(from.road.tangent(sa.segment(), sa.t()).mul(-from.sign * handle)),
              c = d.add(to.road.tangent(sb.segment(), sb.t()).mul(-to.sign * handle));
          V3 prev = a;
          double distance = 0;
          int steps = Math.max(8, (int) Math.ceil(a.distance(d) / .4));
          for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps, u = 1 - t;
            V3 v =
                a.mul(u * u * u)
                    .add(b.mul(3 * u * u * t))
                    .add(c.mul(3 * u * t * t))
                    .add(d.mul(t * t * t));
            if (((int) (distance / .8)) % 2 == 0)
              out.add(
                  GF.createLineString(new Coordinate[] {c(prev, origin), c(v, origin)})
                      .buffer(.045, 2));
            distance += v.distance(prev);
            prev = v;
          }
        }
      }
    }
    var clip = OverlayNGRobust.overlay(core.buffer(2, 4), footprint, OverlayNG.INTERSECTION);
    if (out.isEmpty()) return out;
    return List.of(OverlayNGRobust.overlay(union(out), clip, OverlayNG.INTERSECTION));
  }

  private static List<Geometry> chevrons(List<Arm> arms, V3 origin, Geometry footprint) {
    List<Geometry> out = new ArrayList<>();
    for (int i = 0; i < arms.size(); i++)
      for (int j = 0; j < i; j++) {
        var a = arms.get(i);
        var b = arms.get(j);
        if (a.road.id().equals(b.road.id())
            || !a.road.paint().chevrons()
            || !b.road.paint().chevrons()
            || a.outward.dot(b.outward) < .65) continue;
        for (double d = 3; d < 32; d += 1.4) {
          var sa = a.path.at(a.anchor + a.sign * d);
          var sb = b.path.at(b.anchor + b.sign * d);
          double gap = sa.position().distance(sb.position()) - (a.path.half(sa) + b.path.half(sb));
          if (gap > 2.5) break;
          if (gap < -.6) continue;
          V3 between = sb.position().sub(sa.position()).normalized();
          V3 left = sa.position().add(between.mul(a.path.half(sa) - .3)),
              right = sb.position().sub(between.mul(b.path.half(sb) - .3));
          if (left.distance(right) < .3) continue;
          V3 mid = left.lerp(right, .5).sub(a.outward.add(b.outward).normalized().mul(.6));
          out.add(
              GF.createLineString(
                      new Coordinate[] {c(left, origin), c(mid, origin), c(right, origin)})
                  .buffer(.10, 2));
        }
      }
    return out.isEmpty()
        ? out
        : List.of(OverlayNGRobust.overlay(union(out), footprint, OverlayNG.INTERSECTION));
  }

  public static Turn classifyTurn(V3 forward, V3 exit) {
    V3 right = new V3(-forward.z(), 0, forward.x());
    return forward.dot(exit) > .85 ? Turn.STRAIGHT : right.dot(exit) > 0 ? Turn.RIGHT : Turn.LEFT;
  }

  private static int laneCount(Arm arm) {
    return arm.road.settings().maxLanes();
  }

  private static boolean open(Arm arm, int lane) {
    return arm.path.laneWidth(lane, arm.path.at(arm.anchor))
        >= arm.road.settings().laneWidth() - 1e-6;
  }

  private static boolean hasOutgoingLane(Arm arm) {
    for (int lane = 0; lane < laneCount(arm); lane++)
      if (open(arm, lane) && arm.road.laneDirection(lane) == arm.sign) return true;
    return false;
  }

  private static Geometry band(Arm arm, double from, double to, double l, double r, V3 origin) {
    var a = arm.path.at(arm.anchor + arm.sign * from);
    var b = arm.path.at(arm.anchor + arm.sign * to);
    return polygon(
        List.of(
            RoadMeshBuilder.edge(a, l, 0),
            RoadMeshBuilder.edge(b, l, 0),
            RoadMeshBuilder.edge(b, r, 0),
            RoadMeshBuilder.edge(a, r, 0)),
        origin);
  }

  private static Geometry arrow(V3 base, V3 f, V3 r, Turn turn, V3 origin) {
    List<Geometry> parts = new ArrayList<>();
    double top = turn == Turn.STRAIGHT ? 2.45 : 1.56;
    parts.add(
        local(base, f, r, origin, new double[][] {{-.12, 0}, {.12, 0}, {.12, top}, {-.12, top}}));
    if (turn == Turn.STRAIGHT) {
      parts.add(local(base, f, r, origin, new double[][] {{-.45, 2.3}, {.45, 2.3}, {0, 3}}));
    } else {
      double sign = turn == Turn.RIGHT ? 1 : -1;
      parts.add(
          local(
              base,
              f,
              r,
              origin,
              new double[][] {{0, 1.32}, {sign * .55, 1.32}, {sign * .55, 1.56}, {0, 1.56}}));
      parts.add(
          local(
              base,
              f,
              r,
              origin,
              new double[][] {{sign * .4, .95}, {sign * .9, 1.44}, {sign * .4, 1.93}}));
    }
    return union(parts);
  }

  private static Geometry local(V3 base, V3 f, V3 r, V3 origin, double[][] xy) {
    return polygon(
        Arrays.stream(xy).map(p -> base.add(r.mul(p[0])).add(f.mul(p[1]))).toList(), origin);
  }

  private static Geometry polygon(List<V3> points, V3 origin) {
    List<Coordinate> cs = new ArrayList<>();
    points.forEach(p -> cs.add(c(p, origin)));
    cs.add(cs.getFirst());
    return GF.createPolygon(cs.toArray(Coordinate[]::new)).buffer(0);
  }

  private static Coordinate c(V3 p, V3 origin) {
    return new Coordinate(p.x() - origin.x(), p.z() - origin.z());
  }

  private static Geometry union(List<Geometry> shapes) {
    return shapes.isEmpty() ? GF.createPolygon() : OverlayNGRobust.union(shapes, GF);
  }
}
