package dev.jonny.createroads.road;

import dev.jonny.createroads.math.*;
import java.util.*;
import java.util.function.Predicate;

/**
 * Shared placement search and transactional connection planning. Never moves an existing spline.
 */
public final class RoadConnections {
  private RoadConnections() {}

  public record Target(RoadSpline road, RoadSpline.Hit hit) {
    public Request request(int point) {
      return new Request(point, road.id(), road.revision(), hit.segment(), hit.t());
    }
  }

  public record Request(int point, UUID road, long revision, int segment, double t, int lane) {
    public Request(int point, UUID road, long revision, int segment, double t) {
      this(point, road, revision, segment, t, -1);
    }
  }

  public record Plan(
      Map<UUID, RoadSpline> roads, List<RoadJunction> junctions, Set<UUID> removedJunctions) {
    public Plan(Map<UUID, RoadSpline> roads, List<RoadJunction> junctions) {
      this(roads, junctions, Set.of());
    }

    public Plan {
      roads = Map.copyOf(roads);
      junctions = List.copyOf(junctions);
      removedJunctions = Set.copyOf(removedJunctions);
    }
  }

  private record Entry(
      RoadSpline road,
      List<RoadSpline.Sample> samples,
      V3 min,
      V3 max,
      RoadCrossings.CurveIndex curves) {}

  /**
   * Cached curve samples and conservative Bezier bounds: no whole-road resampling per hover tick.
   */
  public static final class Index {
    private Map<UUID, Entry> entries = new TreeMap<>();

    public Index copy() {
      Index copy = new Index();
      copy.entries.putAll(entries);
      return copy;
    }

    public void replaceWith(Index ready) {
      entries = ready.entries;
    }

    public void clear() {
      entries.clear();
    }

    public void remove(UUID id) {
      entries.remove(id);
    }

    public void put(RoadSpline road) {
      Entry old = entries.get(road.id());
      if (old != null && old.road.equals(road)) return;
      if (old != null && old.road.points().equals(road.points())) {
        entries.put(road.id(), new Entry(road, old.samples, old.min, old.max, old.curves));
        return;
      }
      List<V3> hull = new ArrayList<>();
      road.points().forEach(p -> hull.add(p.position()));
      for (int i = 0; i < road.segments(); i++) {
        hull.add(road.handle(i, false));
        hull.add(road.handle(i, true));
      }
      V3 min =
          new V3(
              hull.stream().mapToDouble(V3::x).min().orElse(0),
              hull.stream().mapToDouble(V3::y).min().orElse(0),
              hull.stream().mapToDouble(V3::z).min().orElse(0));
      V3 max =
          new V3(
              hull.stream().mapToDouble(V3::x).max().orElse(0),
              hull.stream().mapToDouble(V3::y).max().orElse(0),
              hull.stream().mapToDouble(V3::z).max().orElse(0));
      entries.put(
          road.id(),
          new Entry(road, road.samples(1), min, max, new RoadCrossings.CurveIndex(road)));
    }

    public List<RoadCrossings.Crossing> crossings(RoadSpline road, UUID excluded) {
      var source = new RoadCrossings.CurveIndex(road);
      List<RoadCrossings.Crossing> found = new ArrayList<>();
      for (Entry e : entries.values()) {
        if (e.road.id().equals(excluded)) continue;
        // CurveIndex retains the geometry's original revision; refresh the candidate identity.
        for (var c : source.intersections(e.curves)) {
          found.add(
              new RoadCrossings.Crossing(
                  e.road,
                  c.segment(),
                  c.t(),
                  c.otherSegment(),
                  c.otherT(),
                  c.onRoad(),
                  c.onOther()));
          if (found.size() > 64)
            throw new IllegalArgumentException(
                "Too many intersections. Build shorter road sections (maximum 64 per edit).");
        }
      }
      return List.copyOf(found);
    }

    public List<RoadSpline.Sample> samples(RoadSpline road) {
      put(road);
      return entries.get(road.id()).samples;
    }

    public boolean nearRay(RoadSpline road, V3 eye, V3 direction, double length) {
      put(road);
      Entry e = entries.get(road.id());
      double pad = road.settings().maxWidth() / 2 + .3, lo = 0, hi = length;
      double[] a = {eye.x(), eye.y(), eye.z()},
          d = {direction.x(), direction.y(), direction.z()},
          min = {e.min.x() - pad, e.min.y() - pad, e.min.z() - pad},
          max = {e.max.x() + pad, e.max.y() + pad, e.max.z() + pad};
      for (int i = 0; i < 3; i++) {
        if (Math.abs(d[i]) < 1e-9) {
          if (a[i] < min[i] || a[i] > max[i]) return false;
        } else {
          double x = (min[i] - a[i]) / d[i], y = (max[i] - a[i]) / d[i];
          lo = Math.max(lo, Math.min(x, y));
          hi = Math.min(hi, Math.max(x, y));
          if (lo > hi) return false;
        }
      }
      return true;
    }

    public Target nearest(V3 point, UUID excluded, Predicate<RoadSpline> allowed) {
      Target best = null;
      double distance = Double.POSITIVE_INFINITY;
      for (Entry e : entries.values()) {
        if (e.road.id().equals(excluded) || !allowed.test(e.road)) continue;
        double r = RoadJunction.MAX_HORIZONTAL_OFFSET, y = RoadJunction.MAX_VERTICAL_OFFSET;
        if (point.x() < e.min.x() - r
            || point.x() > e.max.x() + r
            || point.z() < e.min.z() - r
            || point.z() > e.max.z() + r
            || point.y() < e.min.y() - y
            || point.y() > e.max.y() + y) continue;
        var hit = e.road.nearest(point, e.samples);
        if (hit != null && near(point, hit.position()) && hit.distance() < distance - 1e-8) {
          distance = hit.distance();
          best = new Target(e.road, hit);
        }
      }
      return best;
    }
  }

  public static V3 lanePoint(RoadSpline road, int lane, int segment, double t) {
    if (lane < 0 || lane >= road.settings().maxLanes())
      throw new IllegalArgumentException("Invalid lane.");
    var tangent = road.tangent(segment, t);
    double offset = (lane + .5 - road.settings().lanes() / 2d) * road.settings().laneWidth();
    if (road.settings().transitioning()) {
      var path = new RoadPath(road);
      var sample = path.at(path.distance(segment, t));
      if (path.laneWidth(lane, sample) < road.settings().laneWidth() - 1e-6)
        throw new IllegalArgumentException(
            "This lane has not opened here. Choose another merge position.");
      offset = path.laneOffset(lane, sample);
    }
    double bank =
        road.points().get(segment).bank() * (1 - t) + road.points().get(segment + 1).bank() * t;
    return road.at(segment, t)
        .add(new V3(tangent.z(), 0, -tangent.x()).normalized().mul(offset))
        .add(0, Math.tan(Math.toRadians(bank)) * offset, 0);
  }

  public static boolean near(V3 a, V3 b) {
    V3 d = a.sub(b);
    return d.horizontal() <= RoadJunction.MAX_HORIZONTAL_OFFSET + 1e-6
        && Math.abs(d.y()) <= RoadJunction.MAX_VERTICAL_OFFSET + 1e-6;
  }

  public static boolean changed(RoadSpline old, RoadSpline road, int i) {
    return old == null
        || i >= old.points().size()
        || old.points().get(i).position().distance(road.points().get(i).position()) > 1e-7;
  }

  public static RoadSpline snapChanges(RoadSpline road, RoadSpline old) {
    return snapChanges(road, old, false);
  }

  /** Explicit ramp-angle presets constrain handles while all anchors remain on the grid. */
  public static RoadSpline snapChanges(
      RoadSpline road, RoadSpline old, boolean explicitRampHeading) {
    List<RoadControlPoint> points = new ArrayList<>(road.points());
    for (int i = 0; i < points.size(); i++)
      if (changed(old, road, i)) {
        var p = points.get(i);
        var s = road.settings();
        points.set(
            i,
            new RoadControlPoint(
                Snapping.position(p.position(), s.grid(), s.verticalGrid()),
                explicitRampHeading ? Snapping.wrap(p.yaw()) : Snapping.yaw(p.yaw(), s.yawStep()),
                p.bank(),
                p.grade(),
                p.tension(),
                p.transition(),
                p.anchor()));
      }
    return new RoadSpline(
        road.id(),
        road.owner(),
        road.revision(),
        points,
        road.settings(),
        road.junctions(),
        road.paint(),
        road.oneWayDirection());
  }

  /**
   * Validate every request before returning a mutation plan. The caller authorizes all
   * participants.
   */
  public static Plan plan(
      RoadSpline road,
      RoadSpline old,
      Map<UUID, RoadSpline> network,
      Collection<RoadJunction> existing,
      List<Request> requests) {
    return plan(road, old, network, existing, requests, List.of());
  }

  public static Plan plan(
      RoadSpline road,
      RoadSpline old,
      Map<UUID, RoadSpline> network,
      Collection<RoadJunction> existing,
      List<Request> requests,
      List<RoadCrossings.Crossing> crossings) {
    if (requests.size() > 64) throw new IllegalArgumentException("Too many connections.");
    Map<UUID, RoadSpline> changed = new LinkedHashMap<>();
    changed.put(road.id(), road);
    List<RoadJunction> junctions = new ArrayList<>();
    Map<Integer, V3> points = new HashMap<>();
    Set<UUID> removed = new LinkedHashSet<>();
    for (Request request : requests) {
      if (request.point < 0 || request.point >= road.points().size())
        throw new IllegalArgumentException("Connection references a missing control point.");
      RoadSpline other = network.get(request.road);
      if (other == null || other.id().equals(road.id()))
        throw new IllegalArgumentException("Connection road no longer exists.");
      if (other.revision() != request.revision)
        throw new IllegalArgumentException("Connection road changed. Cancel and select it again.");
      if (request.segment < 0
          || request.segment >= other.segments()
          || !Double.isFinite(request.t)
          || request.t < 0
          || request.t > 1) throw new IllegalArgumentException("Invalid connection parameter.");
      V3 anchor = road.points().get(request.point).position(),
          attach = other.at(request.segment, request.t);
      if (request.lane < -1 || request.lane >= other.settings().maxLanes())
        throw new IllegalArgumentException("Invalid lane attachment.");
      V3 laneAttach =
          request.lane < 0 ? attach : lanePoint(other, request.lane, request.segment, request.t);
      var previous = points.putIfAbsent(request.point, laneAttach);
      if (previous != null && previous.distance(laneAttach) > .02)
        throw new IllegalArgumentException(
            "One endpoint cannot connect to different anchor positions. Select one destination.");
      if (!near(anchor, laneAttach))
        throw new IllegalArgumentException(
            "Road connection is too far away or at a different elevation.");
      boolean duplicate =
          existing.stream()
              .anyMatch(
                  j ->
                      j.attachments().stream()
                              .anyMatch(
                                  a ->
                                      a.road().equals(road.id())
                                          && a.position(j).distance(anchor) < .02)
                          && j.attachments().stream().anyMatch(a -> a.road().equals(other.id())));
      if (duplicate) continue;
      if (!changed(old, road, request.point))
        throw new IllegalArgumentException("Place or move a point to add a connection.");
      int segment = Math.min(request.point, road.segments() - 1);
      double t = request.point == road.points().size() - 1 ? 1 : 0;
      RoadJunction j =
          new RoadJunction(
              UUID.randomUUID(),
              anchor,
              List.of(
                  new RoadJunction.Attachment(
                      other.id(), request.segment, request.t, attach.sub(anchor), request.lane),
                  new RoadJunction.Attachment(road.id(), segment, t)),
              "GRID_CONNECTION",
              Set.of(),
              "");
      join(j, changed, network, junctions, existing, removed);
    }
    for (var c : crossings) {
      RoadSpline other = network.get(c.other().id());
      if (other == null || other.id().equals(road.id()) || other.revision() != c.other().revision())
        throw new IllegalArgumentException("Crossing road changed. Try applying again.");
      boolean duplicate =
          java.util.stream.Stream.concat(existing.stream(), junctions.stream())
              .anyMatch(
                  j ->
                      j.attachments().stream()
                              .anyMatch(
                                  a ->
                                      a.road().equals(road.id())
                                          && a.position(j).distance(c.onRoad())
                                              < (j.kind().equals("GRID_CONNECTION") ? 1.51 : .02))
                          && j.attachments().stream()
                              .anyMatch(
                                  a ->
                                      a.road().equals(other.id())
                                          && a.position(j).distance(c.onOther())
                                              < (j.kind().equals("GRID_CONNECTION") ? 1.51 : .02)));
      if (duplicate) continue;
      V3 node = c.position();
      var j =
          new RoadJunction(
              UUID.randomUUID(),
              node,
              List.of(
                  new RoadJunction.Attachment(road.id(), c.segment(), c.t(), c.onRoad().sub(node)),
                  new RoadJunction.Attachment(
                      other.id(), c.otherSegment(), c.otherT(), c.onOther().sub(node))),
              "INTERSECTION",
              Set.of(),
              "");
      add(j, changed, network, junctions);
    }
    return new Plan(changed, junctions, removed);
  }

  /** Co-located references to the same port form one reusable node, not duplicate endpoints. */
  private static void join(
      RoadJunction incoming,
      Map<UUID, RoadSpline> changed,
      Map<UUID, RoadSpline> network,
      List<RoadJunction> planned,
      Collection<RoadJunction> existing,
      Set<UUID> removed) {
    var candidates = new ArrayList<RoadJunction>();
    existing.stream()
        .filter(j -> !removed.contains(j.id()))
        .sorted(Comparator.comparing(RoadJunction::id))
        .forEach(candidates::add);
    candidates.addAll(planned);
    var members = new LinkedHashSet<>(incoming.attachments());
    var matched = new LinkedHashMap<UUID, RoadJunction>();
    boolean grew;
    do {
      grew = false;
      for (var node : candidates) {
        if (matched.containsKey(node.id()) || node.position().distance(incoming.position()) > .02)
          continue;
        boolean shared =
            node.attachments().stream()
                .anyMatch(
                    a ->
                        members.stream()
                            .anyMatch(
                                b ->
                                    a.road().equals(b.road())
                                        && a.lane() == b.lane()
                                        && a.segment() == b.segment()
                                        && Math.abs(a.t() - b.t()) < 1e-6));
        if (!shared) continue;
        matched.put(node.id(), node);
        for (var a : node.attachments())
          members.add(
              new RoadJunction.Attachment(
                  a.road(),
                  a.segment(),
                  a.t(),
                  a.position(node).sub(incoming.position()),
                  a.lane()));
        grew = true;
      }
    } while (grew);
    if (matched.isEmpty()) {
      add(incoming, changed, network, planned);
      return;
    }
    var survivor = matched.values().iterator().next();
    var restrictions = new LinkedHashSet<>(incoming.turningRestrictions());
    var markings = new LinkedHashMap<String, JunctionApproachStyle>();
    for (var node : matched.values()) {
      restrictions.addAll(node.turningRestrictions());
      markings.putAll(node.markingOverrides());
      if (!node.id().equals(survivor.id())) removed.add(node.id());
    }
    planned.removeIf(j -> matched.containsKey(j.id()));
    // Normalize duplicate attachment records after rebasing offsets.
    var distinct = new ArrayList<RoadJunction.Attachment>();
    for (var a : members)
      if (distinct.stream()
          .noneMatch(
              b ->
                  a.road().equals(b.road())
                      && a.segment() == b.segment()
                      && Math.abs(a.t() - b.t()) < 1e-6
                      && a.lane() == b.lane())) distinct.add(a);
    var merged =
        new RoadJunction(
            survivor.id(),
            incoming.position(),
            distinct,
            survivor.kind(),
            restrictions,
            survivor.signalMetadata(),
            markings);
    for (UUID id : distinct.stream().map(RoadJunction.Attachment::road).distinct().toList()) {
      var base = changed.getOrDefault(id, network.get(id));
      var ids = new ArrayList<>(base.junctions());
      ids.removeIf(matched::containsKey);
      ids.add(merged.id());
      changed.put(
          id,
          new RoadSpline(
              base.id(),
              base.owner(),
              changed.containsKey(id) ? base.revision() : base.revision() + 1,
              base.points(),
              base.settings(),
              ids,
              base.paint(),
              base.oneWayDirection()));
    }
    planned.add(merged);
  }

  private static void add(
      RoadJunction j,
      Map<UUID, RoadSpline> changed,
      Map<UUID, RoadSpline> network,
      List<RoadJunction> junctions) {
    if (junctions.size() >= 64)
      throw new IllegalArgumentException("Too many connections (maximum 64 per edit).");
    junctions.add(j);
    for (UUID id :
        j.attachments().stream().map(RoadJunction.Attachment::road).distinct().toList()) {
      RoadSpline base = changed.getOrDefault(id, network.get(id));
      var ids = new ArrayList<>(base.junctions());
      ids.add(j.id());
      changed.put(
          id,
          new RoadSpline(
              base.id(),
              base.owner(),
              changed.containsKey(id) ? base.revision() : base.revision() + 1,
              base.points(),
              base.settings(),
              ids,
              base.paint(),
              base.oneWayDirection()));
    }
  }
}
