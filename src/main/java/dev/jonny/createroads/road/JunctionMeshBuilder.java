package dev.jonny.createroads.road;

import dev.jonny.createroads.math.V3;
import java.util.*;
import java.util.function.ToDoubleFunction;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.prep.*;
import org.locationtech.jts.geom.util.GeometryFixer;
import org.locationtech.jts.index.strtree.STRtree;
import org.locationtech.jts.operation.overlayng.*;
import org.locationtech.jts.triangulate.polygon.PolygonTriangulator;

/** Local, topology-driven planar unions. All geometry uses coordinates relative to an anchor. */
public final class JunctionMeshBuilder {
  private static final GeometryFactory GF = new GeometryFactory();
  private static final double EPS = 1e-8;

  private record RoadShape(
      List<RoadControlPoint> points, RoadSettings settings, RoadPaint paint, int direction) {}

  private record Input(
      List<RoadJunction> junctions, Map<UUID, RoadShape> roads, List<RoadJunction> limits) {}

  private record Node(RoadJunction junction, Set<UUID> roads, double radius) {}

  private record Span(RoadSpline.Sample a, RoadSpline.Sample b) {}

  private record HeightKey(double x, double z) {}

  private static double memoHeight(
      java.util.concurrent.ConcurrentMap<HeightKey, Double> cache,
      List<Profile> profiles,
      V3 origin,
      double x,
      double z) {
    var key = new HeightKey(x, z);
    var previous = cache.get(key);
    if (previous != null) return previous;
    double value =
        blendedHeight(profiles, new Coordinate(x - origin.x(), z - origin.z())) + origin.y();
    if (cache.size() < 8192) cache.putIfAbsent(key, value);
    return value;
  }

  public static final class Patch {
    private final UUID id;
    private final Input input;
    private java.util.concurrent.ConcurrentMap<HeightKey, Double> heightMemo =
        new java.util.concurrent.ConcurrentHashMap<>();
    private final V3 origin;
    private final Geometry mask, footprint;
    private Geometry exposed, shellMask, full, lanes, shoulders, core, paintCore, rounding;
    private Map<UUID, Geometry> mainlinePaintCores;
    private PreparedGeometry roundingPrepared;
    private List<List<Edge>> decorationRuns;
    private volatile List<List<Edge>> joinedDecorationRuns;
    private final PreparedGeometry decorationMaskPrepared;
    private final PreparedGeometry footprintPrepared;
    private PreparedGeometry shellPrepared;
    private List<RoadMeshBuilder.Quad> deck;
    private List<JunctionPaintBuilder.Approach> approaches = List.of();

    public List<JunctionPaintBuilder.Approach> approaches() {
      return approaches;
    }
    private final List<Profile> profiles;
    private final List<RoadMeshBuilder.Quad> quads;
    private final List<RoadMeshBuilder.Section> sections;
    private final Set<UUID> roads;

    private Patch(
        UUID id,
        Input input,
        V3 origin,
        Geometry mask,
        Geometry footprint,
        List<Profile> profiles,
        List<RoadMeshBuilder.Quad> quads) {
      this.id = id;
      this.input = input;
      this.origin = origin;
      this.mask = mask;
      this.decorationMaskPrepared = PreparedGeometryFactory.prepare(mask);
      this.footprintPrepared = PreparedGeometryFactory.prepare(footprint);
      this.footprint = footprint;
      this.profiles = List.copyOf(profiles);
      this.quads = List.copyOf(quads);
      this.sections = RoadMeshBuilder.sections(quads);
      this.roads = Set.copyOf(input.roads.keySet());
    }

    /** Paint/traffic revisions do not change structural module clipping. */
    public boolean sameBoundary(Patch other) {
      return sameBoundary(other.input);
    }

    private boolean sameBoundary(Input other) {
      if (!input.junctions.stream()
              .map(v -> v.withMarkings(Map.of()))
              .toList()
              .equals(other.junctions.stream().map(v -> v.withMarkings(Map.of())).toList())
          || !input.roads.keySet().equals(other.roads.keySet())
          || !input.limits.equals(other.limits)) return false;
      for (var e : input.roads.entrySet()) {
        var a = e.getValue();
        var b = other.roads.get(e.getKey());
        if (!a.points.equals(b.points) || !a.settings.sameDimensions(b.settings)) return false;
      }
      return true;
    }

    public List<RoadMeshBuilder.Quad> deck() {
      return deck;
    }

    public record Edge(V3 a, V3 b) {}

    public List<Edge> exteriorEdges() {
      List<Edge> edges = new ArrayList<>();
      lines(
          exposed,
          coordinates -> {
            for (int i = 1; i < coordinates.length; i++) {
              var a = coordinates[i - 1];
              var b = coordinates[i];
              V3 start = world(a, origin, height(a.x + origin.x(), a.y + origin.z()));
              V3 end = world(b, origin, height(b.x + origin.x(), b.y + origin.z()));
              int n = Math.max(1, (int) Math.ceil(start.distance(end) / .5));
              for (int k = 0; k < n; k++)
                edges.add(
                    new Edge(
                        start.lerp(end, (double) k / n), start.lerp(end, (double) (k + 1) / n)));
            }
          });
      return List.copyOf(edges);
    }

    public List<RoadMeshBuilder.Quad> roof(double height) {
      List<RoadMeshBuilder.Quad> out = new ArrayList<>();
      tiled(
          footprint,
          1.5,
          origin,
          c -> height(c.x + origin.x(), c.y + origin.z()) + height,
          0xff92958f,
          out);
      return out;
    }

    public boolean isIntersection() {
      return input.junctions.stream().anyMatch(j -> j.attachments().stream().mapToInt(a -> {
        var road=input.roads.get(a.road());
        return a.segment()==0&&a.t()<=1e-6 || a.segment()==road.points().size()-2&&a.t()>=1-1e-6 ? 1 : 2;
      }).sum()>=3);
    }

    public boolean crosswalkLanding(V3 point) {
      for(var a:approaches) {
        var profile=profiles.stream().filter(p->p.road.id().equals(a.road())).findFirst().orElseThrow();
        var junction=input.junctions.stream().filter(j->j.id().equals(a.junction())).findFirst().orElseThrow();
        var override=junction.markingOverrides().get(JunctionApproachStyle.key(a.road(),a.sign()));
        if(!profile.road.settings().junctionMarkings().crosswalks()
            || override!=null&&!override.crosswalkVisible()) continue;
        var anchor=junction.attachments().stream().filter(link->link.road().equals(a.road())).findFirst().orElseThrow();
        var path=profile.path;
        double start=path.distance(anchor.segment(),anchor.t());
        var sample=path.closest(point);
        double distance=(sample.distance()-start)*a.sign();
        double offset=Math.abs(point.sub(sample.position()).dot(sample.right()));
        if(distance>=a.crosswalkNear()-.45&&distance<=a.crosswalkFar()+.45
            &&Math.abs(offset-path.half(sample))<.75) return true;
      }
      return false;
    }

    /** Bridge shoulder tops exclude both original road ribbons and their junction asphalt. */
    public List<RoadMeshBuilder.Quad> bridgeWings(
        Map<UUID, RoadSpline> originals,
        List<Patch> originalPatches,
        Collection<dev.jonny.createroads.module.RoadModule> modules) {
      var masks = new ArrayList<Geometry>();
      for (var profile : profiles) {
        var road = originals.get(profile.road.id());
        if (road != null)
          masks.add(
              ribbonFootprint(profile.spans, road.settings(), new RoadPath(road).length, false));
      }
      for (var patch : originalPatches) for (var q : patch.deck()) masks.add(polygon(q, origin));
      var mask = union(masks);
      var prepared = PreparedGeometryFactory.prepare(mask);
      var out = new ArrayList<RoadMeshBuilder.Quad>();
      for (var q : roof(0, modules)) out.addAll(outside(q, mask, prepared));
      return List.copyOf(out);
    }

    /**
     * Junction structure is bounded to actual module spans, including endpoints inside the patch.
     */
    public List<RoadMeshBuilder.Quad> roof(
        double elevation, Collection<dev.jonny.createroads.module.RoadModule> modules) {
      if (roads.stream()
          .allMatch(
              id ->
                  modules.stream()
                      .anyMatch(m -> m.roads().contains(id) && m.from() == 0 && m.to() == 1)))
        return roof(elevation); // The cached footprint already represents this exact full coverage.
      List<Geometry> ribbons = new ArrayList<>();
      for (var m : modules)
        for (var profile : profiles) {
          if (!m.roads().contains(profile.road.id())) continue;
          var path = new RoadPath(profile.road);
          double from = m.from() * path.length, to = m.to() * path.length;
          List<Span> spans = new ArrayList<>();
          var last = relative(path.at(from), origin);
          for (double d = from + .5; d < to; d += .5) {
            var next = relative(path.at(d), origin);
            spans.add(new Span(last, next));
            last = next;
          }
          spans.add(new Span(last, relative(path.at(to), origin)));
          ribbons.add(ribbonFootprint(spans, profile.road.settings(), path.length, false));
        }
      Geometry shape = overlay(close(union(ribbons), .5), footprint, OverlayNG.INTERSECTION);
      List<RoadMeshBuilder.Quad> out = new ArrayList<>();
      tiled(
          shape,
          1.5,
          origin,
          c -> height(c.x + origin.x(), c.y + origin.z()) + elevation,
          0xff92958f,
          out);
      return out;
    }

    private static RoadSpline.Sample relative(RoadSpline.Sample p, V3 origin) {
      return new RoadSpline.Sample(
          p.position().sub(origin), p.right(), p.distance(), p.segment(), p.t(), p.bank());
    }

    /** Clip a shell face at the same shared footprint used by the pavement. */
    public List<RoadMeshBuilder.Quad> outside(RoadMeshBuilder.Quad q) {
      return outside(q, shellMask, shellPrepared);
    }

    public List<RoadMeshBuilder.Quad> tunnelRoofOutside(RoadMeshBuilder.Quad face) {
      return decorationOrientation(face,outside(face,footprint,footprintPrepared));
    }

    /** Exact area removed by outside(), for parking entrance previews. */
    public List<RoadMeshBuilder.Quad> inside(RoadMeshBuilder.Quad q) {
      if (!quadEnvelope(q, origin).intersects(shellMask.getEnvelopeInternal())) return List.of();
      var poly = polygon(q, origin);
      if (poly.getArea() < EPS) return List.of();
      var cut = overlay(poly, shellMask, OverlayNG.INTERSECTION);
      var out = new ArrayList<RoadMeshBuilder.Quad>();
      triangles(
          cut, origin, c -> quadHeight(q, c.x + origin.x(), c.y + origin.z()), q.color(), out);
      return List.copyOf(out);
    }

    private List<RoadMeshBuilder.Quad> outside(
        RoadMeshBuilder.Quad q, Geometry clip, PreparedGeometry prepared) {
      if (!quadEnvelope(q, origin).intersects(clip.getEnvelopeInternal())) return List.of(q);
      Geometry poly = polygon(q, origin);
      List<RoadMeshBuilder.Quad> out = new ArrayList<>();
      if (poly.getArea() >= EPS && prepared.covers(poly)) return List.of();
      if (poly.getArea() < EPS) return subtractVertical(q, origin, clip, prepared);
      if (prepared.disjoint(poly)) return List.of(q);
      var rest = overlay(poly, clip, OverlayNG.DIFFERENCE);
      if (Math.abs(rest.getArea() - poly.getArea()) < EPS) return List.of(q);
      triangles(
          rest, origin, c -> quadHeight(q, c.x + origin.x(), c.y + origin.z()), q.color(), out);
      return out;
    }

    /**
     * Decorations retain their own spline geometry. Only another connected drivable arm can cut a
     * gap.
     */
    public List<RoadMeshBuilder.Quad> trimDecoration(
        RoadSpline road, RoadSpline.Sample sample, List<RoadMeshBuilder.Quad> faces) {
      if (!appliesTo(road, sample) || faces.isEmpty()) return faces;
      var point = coord(sample.position(), origin);
      var remaining = faces;
      for (var profile : profiles) {
        if (profile.road.id().equals(road.id())
            || Math.abs(
                    profile.sample(point)[0]
                        + origin.y()
                        - sample.position().y()
                        - RoadMeshBuilder.SURFACE_OFFSET)
                > 1.2) continue;
        // The small margin also clears the outer lip/posts where two shoulders coincide.
        var clip = profile.clip;
        var prepared = profile.clipPrepared;
        var next = new ArrayList<RoadMeshBuilder.Quad>();
        for (var face : remaining) next.addAll(outside(face, clip, prepared));
        remaining = next;
      }
      if (!rounding.isEmpty()) {
        var next = new ArrayList<RoadMeshBuilder.Quad>();
        for (var face : remaining) next.addAll(outside(face, rounding, roundingPrepared));
        remaining = next;
      }
      return remaining;
    }

    /** Complementary clips let original ribbons and shared boundary prisms meet at one cut. */
    public List<RoadMeshBuilder.Quad> decorationOutside(RoadMeshBuilder.Quad face) {
      return decorationOrientation(face, outside(face, mask, decorationMaskPrepared));
    }

    public List<RoadMeshBuilder.Quad> decorationInside(RoadMeshBuilder.Quad face) {
      if (!quadEnvelope(face, origin).intersects(mask.getEnvelopeInternal())) return List.of();
      var poly = polygon(face, origin);
      if (poly.getArea() < EPS) return clipVertical(face, origin, mask, true);
      var out = new ArrayList<RoadMeshBuilder.Quad>();
      triangles(
          overlay(poly, mask, OverlayNG.INTERSECTION),
          origin,
          c -> quadHeight(face, c.x + origin.x(), c.y + origin.z()),
          face.color(),
          out);
      return decorationOrientation(face, out);
    }

    private static List<RoadMeshBuilder.Quad> decorationOrientation(
        RoadMeshBuilder.Quad source, List<RoadMeshBuilder.Quad> pieces) {
      var normal = source.normal();
      return pieces.stream()
          .map(
              q ->
                  normal.dot(q.normal()) < 0
                      ? new RoadMeshBuilder.Quad(q.d(), q.c(), q.b(), q.a(), q.color())
                      : q)
          .toList();
    }

    public boolean decorationInterior(V3 point) {
      return full.covers(GF.createPoint(coord(point, origin)));
    }

    public boolean decorationRegion(V3 point) {
      return mask.covers(GF.createPoint(coord(point, origin)));
    }

    public synchronized List<List<Edge>> joinedDecorationRuns() {
      if (joinedDecorationRuns != null) return joinedDecorationRuns;
      Geometry boundary = overlay(full.getBoundary(), mask.buffer(.7, 4), OverlayNG.INTERSECTION);
      boundary = overlay(boundary, endCaps(profiles, false).buffer(.02, 2), OverlayNG.DIFFERENCE);
      joinedDecorationRuns = runs(boundary);
      return joinedDecorationRuns;
    }

    public boolean connects(UUID a, UUID b) {
      return input.junctions.stream()
          .anyMatch(
              j ->
                  j.attachments().stream().anyMatch(v -> v.road().equals(a))
                      && j.attachments().stream().anyMatch(v -> v.road().equals(b)));
    }

    public List<RoadJunction> junctions() {
      return input.junctions;
    }

    public double roadFraction(RoadJunction.Attachment anchor) {
      var profile=profiles.stream().filter(p->p.road.id().equals(anchor.road())).findFirst().orElseThrow();
      var path=profile.path;
      return path.distance(anchor.segment(),anchor.t())/path.length;
    }

    public boolean roundedDecorationEdge(V3 p) {
      return !rounding.isEmpty() && roundingPrepared.covers(GF.createPoint(coord(p, origin)));
    }

    public List<List<Edge>> exteriorRuns() {
      if (decorationRuns != null) return decorationRuns;
      return runs(exposed);
    }

    private List<List<Edge>> runs(Geometry boundary) {
      var runs = new ArrayList<List<Edge>>();
      lines(
          boundary,
          cs -> {
            var run = new ArrayList<Edge>();
            for (int i = 1; i < cs.length; i++) {
              var a =
                  world(
                      cs[i - 1],
                      origin,
                      height(cs[i - 1].x + origin.x(), cs[i - 1].y + origin.z()));
              var b = world(cs[i], origin, height(cs[i].x + origin.x(), cs[i].y + origin.z()));
              int n = Math.max(1, (int) Math.ceil(a.distance(b) / .35));
              for (int k = 0; k < n; k++)
                run.add(new Edge(a.lerp(b, (double) k / n), a.lerp(b, (double) (k + 1) / n)));
            }
            if (!run.isEmpty()) runs.add(List.copyOf(run));
          });
      return List.copyOf(runs);
    }

    /** Used by discrete roadside fixtures: test the actual pole, not the road centerline. */
    public boolean blocksDecoration(RoadSpline road, RoadSpline.Sample sample, V3 position) {
      if (!appliesTo(road, sample)) return false;
      var point = coord(position, origin);
      var probe = GF.createPoint(point);
      for (var profile : profiles)
        if (!profile.road.id().equals(road.id())
            && profile.decorationPrepared.covers(probe)
            && Math.abs(
                    profile.sample(point)[0]
                        + origin.y()
                        - sample.position().y()
                        - RoadMeshBuilder.SURFACE_OFFSET)
                <= 1.2) return true;
      return false;
    }

    /** Test an entire structural footprint against the connected arms at its elevation. */
    public boolean blocksStructure(RoadSpline road, RoadSpline.Sample sample, V3... corners) {
      if (!appliesTo(road, sample)) return false;
      var coords = Arrays.stream(corners).map(p -> coord(p, origin)).toArray(Coordinate[]::new);
      Geometry base = GF.createMultiPointFromCoords(coords).convexHull();
      for (var profile : profiles) {
        if (profile.road.id().equals(road.id()) || !profile.lanes.intersects(base)) continue;
        Geometry overlap = overlay(base, profile.lanes, OverlayNG.INTERSECTION);
        if (overlap.isEmpty() || overlap.getArea() < 1e-5) continue;
        var point = overlap.getInteriorPoint().getCoordinate();
        if (Math.abs(profile.sample(point)[0] + origin.y()
            - sample.position().y() - RoadMeshBuilder.SURFACE_OFFSET) <= 1.2) return true;
      }
      return false;
    }

    /** Reject another elevation of the same spline before clipping a shell strip. */
    public boolean appliesTo(RoadSpline road, RoadSpline.Sample sample) {
      Profile profile =
          profiles.stream().filter(p -> p.road.id().equals(road.id())).findFirst().orElse(null);
      if (profile == null) return false;
      var point = coord(sample.position(), origin);
      if (Math.abs(
              profile.sample(point)[0]
                  + origin.y()
                  - sample.position().y()
                  - RoadMeshBuilder.SURFACE_OFFSET)
          > .75) return false;
      return shellMask.distance(GF.createPoint(point)) <= road.settings().maxWidth() / 2 + 1;
    }

    public UUID id() {
      return id;
    }

    public Set<UUID> roads() {
      return roads;
    }

    public List<RoadMeshBuilder.Quad> quads() {
      return quads;
    }

    public List<RoadMeshBuilder.Section> sections() {
      return sections;
    }

    public double area() {
      return footprint.getArea();
    }

    public boolean contains(double x, double z) {
      return footprint.covers(GF.createPoint(new Coordinate(x - origin.x(), z - origin.z())));
    }

    public double height(double x, double z) {
      return memoHeight(heightMemo, profiles, origin, x, z);
    }

    public V3 origin() {
      return origin;
    }
  }

  private static final class Profile {
    final RoadSpline road;
    final RoadPath path;
    final List<Span> spans;
    final Geometry full, lanes, clip, decorationClip;
    final PreparedGeometry prepared, clipPrepared, decorationPrepared;
    final STRtree spanIndex;

    Profile(RoadSpline road, List<Span> spans, Geometry full, Geometry lanes, Geometry mask) {
      this.road = road;
      path = new RoadPath(road);
      this.spans = spans;
      this.full = full;
      this.lanes = lanes;
      prepared = PreparedGeometryFactory.prepare(full);
      clip = overlay(mask, full, OverlayNG.INTERSECTION);
      clipPrepared = PreparedGeometryFactory.prepare(clip);
      decorationClip = clip.buffer(.15, 2);
      decorationPrepared = PreparedGeometryFactory.prepare(decorationClip);
      spanIndex = new STRtree();
      for (int i = 0; i < spans.size(); i++) {
        var span = spans.get(i);
        var a = span.a.position();
        var b = span.b.position();
        spanIndex.insert(new Envelope(a.x(), b.x(), a.z(), b.z()), new IndexedSpan(i, span));
      }
      spanIndex.build();
    }

    Profile(RoadSpline road, Profile previous) {
      this.road = road;
      path = previous.path;
      spans = previous.spans;
      full = previous.full;
      lanes = previous.lanes;
      prepared = previous.prepared;
      clip = previous.clip;
      clipPrepared = previous.clipPrepared;
      decorationClip = previous.decorationClip;
      decorationPrepared = previous.decorationPrepared;
      spanIndex = previous.spanIndex;
    }

    private record IndexedSpan(int order, Span span) {}

    private static double fraction(Span span, Coordinate p) {
      V3 a = span.a.position(), b = span.b.position();
      double dx = b.x() - a.x(), dz = b.z() - a.z();
      return Math.clamp(
          ((p.x - a.x()) * dx + (p.y - a.z()) * dz) / Math.max(EPS, dx * dx + dz * dz), 0, 1);
    }

    private static double distance(Span span, Coordinate p, double t) {
      V3 a = span.a.position(), b = span.b.position();
      return Math.hypot(p.x - (a.x() + (b.x() - a.x()) * t), p.y - (a.z() + (b.z() - a.z()) * t));
    }

    @SuppressWarnings("unchecked")
    double[] sample(Coordinate p) {
      List<IndexedSpan> candidates;
      if (spans.size() > 24) {
        var nearest =
            (IndexedSpan)
                spanIndex.nearestNeighbour(
                    new Envelope(p),
                    p,
                    (a, b) -> {
                      var span =
                          (IndexedSpan)
                              (a.getItem() instanceof IndexedSpan ? a.getItem() : b.getItem());
                      var point =
                          (Coordinate)
                              (a.getItem() instanceof Coordinate ? a.getItem() : b.getItem());
                      return distance(span.span, point, fraction(span.span, point));
                    });
        double radius = distance(nearest.span, p, fraction(nearest.span, p)) + 1e-8;
        candidates =
            spanIndex.query(new Envelope(p.x - radius, p.x + radius, p.y - radius, p.y + radius));
      } else {
        candidates = new ArrayList<>();
        for (int i = 0; i < spans.size(); i++) candidates.add(new IndexedSpan(i, spans.get(i)));
      }
      double best = Double.POSITIVE_INFINITY, bestT = 0;
      IndexedSpan chosen = null;
      for (var candidate : candidates) {
        double t = fraction(candidate.span, p), d = distance(candidate.span, p, t);
        if (d < best || (d == best && (chosen == null || candidate.order < chosen.order))) {
          best = d;
          bestT = t;
          chosen = candidate;
        }
      }
      var span = chosen.span;
      double t = bestT;
      V3 a = span.a.position(), b = span.b.position();
      V3 right = span.a.right().lerp(span.b.right(), t).normalized();
      double lateral =
          (p.x - (a.x() + (b.x() - a.x()) * t)) * right.x()
              + (p.y - (a.z() + (b.z() - a.z()) * t)) * right.z();
      double bank = span.a.bank() * (1 - t) + span.b.bank() * t;
      double y = a.y() + (b.y() - a.y()) * t + Math.tan(Math.toRadians(bank)) * lateral;
      return new double[] {
        y + RoadMeshBuilder.SURFACE_OFFSET,
        best,
        lateral,
        span.a.distance() + (span.b.distance() - span.a.distance()) * t
      };
    }
  }

  public static List<Patch> build(
      Map<UUID, RoadSpline> roads, Collection<RoadJunction> junctions, Collection<Patch> previous) {
    List<Node> nodes = new ArrayList<>();
    for (RoadJunction j : junctions) {
      Set<UUID> ids = new TreeSet<>();
      boolean complete = j.attachments().size() >= 2;
      double width = 0;
      for (var a : j.attachments()) {
        RoadSpline r = roads.get(a.road());
        if (r == null
            || a.segment() < 0
            || a.segment() >= r.segments()
            || !Double.isFinite(a.t())
            || a.t() < 0
            || a.t() > 1
            || r.at(a.segment(), a.t()).distance(a.position(j)) > 0.1) {
          complete = false;
          break;
        }
        ids.add(r.id());
        width = Math.max(width, r.settings().maxWidth());
      }
      if (complete && ids.size() >= 2) nodes.add(new Node(j, ids, junctionRadius(j, roads, width)));
    }
    nodes.sort(Comparator.comparing(n -> n.junction.id()));
    List<List<Node>> groups = new ArrayList<>();
    for (Node n : nodes) {
      List<Node> combined = new ArrayList<>();
      combined.add(n);
      for (Iterator<List<Node>> it = groups.iterator(); it.hasNext(); ) {
        List<Node> group = it.next();
        if (group.stream().anyMatch(a -> overlaps(a, n, roads))) {
          combined.addAll(group);
          it.remove();
        }
      }
      groups.add(combined);
    }
    Map<UUID, Patch> old = new HashMap<>();
    previous.forEach(p -> old.put(p.id, p));
    List<Patch> result = new ArrayList<>();
    for (List<Node> group : groups) {
      group.sort(Comparator.comparing(n -> n.junction.id()));
      Set<UUID> ids = new TreeSet<>();
      group.forEach(n -> ids.addAll(n.roads));
      Map<UUID, RoadShape> shapes = new LinkedHashMap<>();
      for (UUID id : ids) {
        var r = roads.get(id);
        shapes.put(id, new RoadShape(r.points(), r.settings(), r.paint(), r.oneWayDirection()));
      }
      // A shared ramp belongs to both decks, but each patch owns only its local arc domain.
      // Include the other attachment limits in the cache key so moving/removing one invalidates
      // the neighbouring partition even when this group's own node did not change.
      var limits =
          nodes.stream()
              .filter(n -> !group.contains(n) && !Collections.disjoint(n.roads, ids))
              .map(n -> n.junction.withMarkings(Map.of()))
              .toList();
      Input input =
          new Input(group.stream().map(Node::junction).toList(), Map.copyOf(shapes), limits);
      UUID id = group.getFirst().junction.id();
      Patch cached = old.get(id);
      if (cached != null && cached.input.equals(input)) result.add(cached);
      else result.add(buildPatch(id, input, group, roads, cached));
    }
    return List.copyOf(result);
  }

  private record Arm(UUID road, V3 direction, double halfWidth) {}

  private static boolean hasIntersectionArms(Node node, Map<UUID, RoadSpline> roads) {
    int arms = 0;
    var outward = new ArrayList<V3>();
    for (var attachment : node.junction.attachments()) {
      var road = roads.get(attachment.road());
      var direction = road.tangent(attachment.segment(), attachment.t());
      direction = new V3(direction.x(), 0, direction.z()).normalized();
      if (attachment.segment() > 0 || attachment.t() > 1e-6) {
        arms++;
        outward.add(direction.mul(-1));
      }
      if (attachment.segment() < road.segments() - 1 || attachment.t() < 1 - 1e-6) {
        arms++;
        outward.add(direction);
      }
    }
    // Two approaching endpoints with near-parallel outward arms overlap as a merge/fork.
    // Opposite arms of a normal A→B→C continuation retain connected stripes.
    return arms >= 3 || arms == 2 && outward.get(0).dot(outward.get(1)) > .5;
  }

  /** Older saves can describe a shared parent with several pairwise nodes. */
  private static Set<UUID> paintParticipants(
      Node seed, List<Node> nodes, Map<UUID, RoadSpline> roads) {
    var attachments = new LinkedHashSet<>(seed.junction.attachments());
    var visited = new HashSet<UUID>();
    visited.add(seed.junction.id());
    boolean grew;
    do {
      grew = false;
      for (var node : nodes) {
        if (visited.contains(node.junction.id())
            || node.junction.position().distance(seed.junction.position()) > .02) continue;
        boolean shared =
            node.junction.attachments().stream()
                .anyMatch(
                    a ->
                        attachments.stream()
                            .anyMatch(
                                b ->
                                    a.road().equals(b.road())
                                        && a.segment() == b.segment()
                                        && a.lane() == b.lane()
                                        && Math.abs(a.t() - b.t()) < 1e-6));
        if (!shared) continue;
        visited.add(node.junction.id());
        attachments.addAll(node.junction.attachments());
        grew = true;
      }
    } while (grew);
    var combined =
        new Node(
            new RoadJunction(
                seed.junction.id(),
                seed.junction.position(),
                List.copyOf(attachments),
                seed.junction.kind(),
                Set.of(),
                ""),
            attachments.stream()
                .map(RoadJunction.Attachment::road)
                .collect(java.util.stream.Collectors.toSet()),
            seed.radius);
    return hasIntersectionArms(combined, roads) ? combined.roads : Set.of();
  }

  private static double junctionRadius(
      RoadJunction junction, Map<UUID, RoadSpline> roads, double width) {
    List<Arm> arms = new ArrayList<>();
    for (var attachment : junction.attachments()) {
      RoadSpline road = roads.get(attachment.road());
      V3 direction = road.tangent(attachment.segment(), attachment.t());
      direction = new V3(direction.x(), 0, direction.z()).normalized();
      if (attachment.segment() > 0 || attachment.t() > 1e-6)
        arms.add(new Arm(road.id(), direction.mul(-1), road.settings().maxWidth() / 2));
      if (attachment.segment() < road.segments() - 1 || attachment.t() < 1 - 1e-6)
        arms.add(new Arm(road.id(), direction, road.settings().maxWidth() / 2));
    }
    double radius = width * 2 + 2;
    for (int i = 0; i < arms.size(); i++)
      for (int j = 0; j < i; j++) {
        Arm a = arms.get(i), b = arms.get(j);
        if (a.road.equals(b.road) || a.direction.dot(b.direction) <= 0) continue;
        double sine =
            Math.abs(a.direction.x() * b.direction.z() - a.direction.z() * b.direction.x());
        radius =
            Math.max(radius, Math.min(128, (a.halfWidth + b.halfWidth) / Math.max(0.04, sine) + 3));
      }
    return radius;
  }

  private static double distanceAt(List<RoadSpline.Sample> samples, int segment, double t) {
    RoadSpline.Sample previous = samples.getFirst();
    for (var sample : samples) {
      if (sample.segment() == segment && sample.t() >= t) {
        double start = previous.segment() == segment ? previous.t() : 0;
        double factor = (t - start) / Math.max(EPS, sample.t() - start);
        return previous.distance()
            + (sample.distance() - previous.distance()) * Math.clamp(factor, 0, 1);
      }
      previous = sample;
    }
    return samples.getLast().distance();
  }

  /** Two branches on one continuous hillside are one surface, unlike the ends of a deck ramp. */
  private static boolean sharesThroughRoad(Node a, Node b, Map<UUID, RoadSpline> roads) {
    for (var first : a.junction.attachments())
      for (var second : b.junction.attachments())
        if (first.road().equals(second.road())) {
          int segments = roads.get(first.road()).segments();
          double u = first.segment() + first.t(), v = second.segment() + second.t();
          if (u > EPS && u < segments - EPS && v > EPS && v < segments - EPS) return true;
        }
    return false;
  }

  private static boolean overlaps(Node a, Node b, Map<UUID, RoadSpline> roads) {
    return !Collections.disjoint(a.roads, b.roads)
        && (Math.abs(a.junction.position().y() - b.junction.position().y())
                <= RoadJunction.MAX_VERTICAL_OFFSET * 2
            || sharesThroughRoad(a, b, roads))
        && a.junction.position().sub(b.junction.position()).horizontal() < a.radius + b.radius;
  }

  private static Patch buildPatch(
      UUID id, Input input, List<Node> nodes, Map<UUID, RoadSpline> roads, Patch cached) {
    V3 origin = nodes.getFirst().junction.position();
    boolean reuse = cached != null && cached.sameBoundary(input);
    List<Geometry> masks = new ArrayList<>();
    if (!reuse)
      for (Node n : nodes)
        masks.add(GF.createPoint(coord(n.junction.position(), origin)).buffer(n.radius, 16));
    Geometry mask = reuse ? cached.mask : union(masks);
    Envelope localBounds = mask.getEnvelopeInternal();
    localBounds.expandBy(5);
    List<Profile> profiles = new ArrayList<>();
    for (UUID rid : input.roads.keySet()) {
      RoadSpline road = roads.get(rid);
      if (reuse) {
        var previous =
            cached.profiles.stream().filter(p -> p.road.id().equals(rid)).findFirst().orElseThrow();
        profiles.add(new Profile(road, previous));
        continue;
      }
      var samples = road.samples(0.5);
      List<Span> spans = new ArrayList<>();

      double half = road.settings().maxWidth() / 2,
          lh = road.settings().lanes() * road.settings().laneWidth() / 2;
      List<double[]> reaches = new ArrayList<>();
      for (Node node : nodes)
        for (var attachment : node.junction.attachments())
          if (attachment.road().equals(rid)) {
            double arc = distanceAt(samples, attachment.segment(), attachment.t());
            double reach = node.radius * 2 + half + 8;
            double from = arc - reach, to = arc + reach;
            for (var limit : input.limits)
              for (var other : limit.attachments())
                if (other.road().equals(rid)) {
                  double outside = distanceAt(samples, other.segment(), other.t());
                  if (outside < arc - EPS) from = Math.max(from, (outside + arc) / 2);
                  if (outside > arc + EPS) to = Math.min(to, (outside + arc) / 2);
                }
            reaches.add(new double[] {from, to});
          }
      reaches.sort(Comparator.comparingDouble(r -> r[0]));
      List<double[]> domains = new ArrayList<>();
      for (var reach : reaches) {
        if (!domains.isEmpty() && reach[0] <= domains.getLast()[1] + EPS)
          domains.getLast()[1] = Math.max(domains.getLast()[1], reach[1]);
        else domains.add(reach.clone());
      }
      for (int i = 1; i < samples.size(); i++) {
        var a = local(samples.get(i - 1), origin);
        var b = local(samples.get(i), origin);
        Envelope e =
            new Envelope(a.position().x(), b.position().x(), a.position().z(), b.position().z());
        e.expandBy(half + 5);
        if (!e.intersects(localBounds)) continue;
        for (var domain : domains) {
          double from = Math.max(a.distance(), domain[0]), to = Math.min(b.distance(), domain[1]);
          if (to - from > EPS) spans.add(new Span(atDistance(a, b, from), atDistance(a, b, to)));
        }
      }
      if (!spans.isEmpty())
        profiles.add(
            new Profile(
                road,
                spans,
                ribbonFootprint(spans, road.settings(), samples.getLast().distance(), false),
                ribbonFootprint(spans, road.settings(), samples.getLast().distance(), true),
                mask));
    }
    if (profiles.size() < 2)
      throw new IllegalArgumentException("Junction needs two valid local road profiles");
    Geometry full, lanes, footprint, shoulders, core, paintCore, rounding;
    Map<UUID, Geometry> mainlinePaintCores;
    if (reuse) {
      full = cached.full;
      lanes = cached.lanes;
      footprint = cached.footprint;
      shoulders = cached.shoulders;
      core = cached.core;
      paintCore = cached.paintCore;
      mainlinePaintCores = cached.mainlinePaintCores;
      rounding = cached.rounding;
    } else {
      double fillet =
          Math.min(
              3,
              profiles.stream().mapToDouble(p -> p.road.settings().maxWidth()).min().orElse(7)
                  * 0.3);
      var unrounded = union(profiles.stream().map(p -> p.full).toList());
      full = close(unrounded, fillet);
      var added = overlay(full, unrounded, OverlayNG.DIFFERENCE);
      var zones = new ArrayList<Geometry>();
      for (int i = 0; i < profiles.size(); i++)
        for (int j = 0; j < i; j++)
          zones.add(
              overlay(
                  profiles.get(i).full.buffer(fillet + .2, 4),
                  profiles.get(j).full.buffer(fillet + .2, 4),
                  OverlayNG.INTERSECTION));
      added = overlay(added, union(zones), OverlayNG.INTERSECTION);
      rounding = added.getArea() < 1e-6 ? GF.createPolygon() : added.buffer(.18, 4);
      lanes = close(union(profiles.stream().map(p -> p.lanes).toList()), fillet);
      // Independently closing the wider shoulder and narrower lane ribbons can leave a large
      // brown island in a merge gore. Bound the shared shoulder by the actual exterior offset,
      // while retaining every original drivable lane and any intentionally wider participant.
      double shoulder =
          profiles.stream().mapToDouble(p -> p.road.settings().shoulder()).max().orElse(0);
      lanes = overlay(lanes, full.buffer(-shoulder, 8), OverlayNG.UNION);
      footprint = overlay(full, mask, OverlayNG.INTERSECTION);
      shoulders = overlay(footprint, lanes, OverlayNG.DIFFERENCE);
      List<Geometry> overlaps = new ArrayList<>(), paintOverlaps = new ArrayList<>();
      record PaintConnection(Set<UUID> roads, UUID mainline) {}
      var intersections =
          nodes.stream()
              .map(n -> new PaintConnection(paintParticipants(n, nodes, roads),
                  JunctionPaintBuilder.mergeMainline(n.junction,roads)))
              .filter(connection -> !connection.roads.isEmpty())
              .toList();
      Map<UUID,List<Geometry>> protectedCores = new HashMap<>();
      for (var connection : intersections)
        if (connection.mainline != null)
          protectedCores.putIfAbsent(connection.mainline,new ArrayList<>());
      for (int i = 0; i < profiles.size(); i++)
        for (int j = 0; j < i; j++) {
          Geometry overlap =
              overlay(profiles.get(i).full, profiles.get(j).full, OverlayNG.INTERSECTION);
          if (!overlap.isEmpty()) {
            overlaps.add(overlap);
            UUID a = profiles.get(i).road.id(), b = profiles.get(j).road.id();
            // An ordinary endpoint join has no crossing traffic to clear paint for. Test each
            // topology node: a nearby real intersection can share this same cached patch.
            var participating = intersections.stream()
                .filter(connection -> connection.roads.contains(a) && connection.roads.contains(b)).toList();
            if (!participating.isEmpty()) {
              paintOverlaps.add(overlap);
              protectedCores.forEach((mainline, clears) -> {
                if (participating.stream().anyMatch(connection -> !mainline.equals(connection.mainline)))
                  clears.add(overlap);
              });
            }
          }
        }
      core = union(overlaps).buffer(0.65, 6);
      paintCore =
          paintOverlaps.size() == overlaps.size() ? core : union(paintOverlaps).buffer(.65, 6);
      mainlinePaintCores = new HashMap<>();
      for (var entry : protectedCores.entrySet())
        mainlinePaintCores.put(entry.getKey(),union(entry.getValue()).buffer(.65,6));
    }
    List<RoadMeshBuilder.Quad> quads = new ArrayList<>();
    var heightMemo =
        reuse ? cached.heightMemo : new java.util.concurrent.ConcurrentHashMap<HeightKey, Double>();
    ToDoubleFunction<Coordinate> height =
        p -> memoHeight(heightMemo, profiles, origin, p.x + origin.x(), p.y + origin.z());
    var connectedColors = connectedColors(profiles, nodes, roads, origin, footprint, lanes);
    RoadSpline material = roads.get(nodes.getFirst().junction.attachments().getFirst().road());
    // One base surface. Paint and shoulder overlays have explicit offsets, never duplicate asphalt.
    boolean sameMaterial = reuse;
    if (reuse)
      for (var e : input.roads.entrySet()) {
        var before = cached.input.roads.get(e.getKey());
        var after = e.getValue();
        if (before.settings.surface() != after.settings.surface()
            || before.paint.asphalt() != after.paint.asphalt()
            || before.paint.strength() != after.paint.strength()
            || !before.paint.laneColors().equals(after.paint.laneColors())
            || !before.paint.artwork().coats().equals(after.paint.artwork().coats()))
          sameMaterial = false;
      }
    if (sameMaterial) quads.addAll(cached.deck);
    else {
      int uniform =
          material
              .paint()
              .tint(
                  RoadMeshBuilder.surfaceColor(material.settings().surface()),
                  material.paint().asphalt());
      boolean constant =
          profiles.stream()
              .allMatch(
                  p ->
                      p.road.paint().laneColors().isEmpty()
                          && p.road.paint().artwork().coats().isEmpty()
                          && p.road
                                  .paint()
                                  .tint(
                                      RoadMeshBuilder.surfaceColor(p.road.settings().surface()),
                                      p.road.paint().asphalt())
                              == uniform);
      if (constant) tiled(footprint, 1.5, origin, height, uniform, quads);
      else {
        // Paint is a partition, never weighted RGB interpolation. The drivable junction core
        // stays neutral; approach lane ribbons retain exact colors up to that boundary.
        Geometry available = overlay(footprint, paintCore, OverlayNG.DIFFERENCE);
        Geometry occupied = GF.createPolygon();
        for (var entry : connectedColors.entrySet()) {
          var region = overlay(entry.getValue(), occupied, OverlayNG.DIFFERENCE);
          if (!region.isEmpty()) {
            tiled(region, 1.5, origin, height, entry.getKey(), quads);
            occupied = overlay(occupied, region, OverlayNG.UNION);
          }
        }
        var ordered = profiles.stream().sorted(Comparator.comparing(p -> p.road.id())).toList();
        for (var profile : ordered) {
          Map<Integer, List<Geometry>> regions = new LinkedHashMap<>();
          for (var q : RoadMeshBuilder.materialFaces(profile.road)) {
            var poly = polygon(q, origin);
            if (!poly.getEnvelopeInternal().intersects(profile.clip.getEnvelopeInternal()))
              continue;
            poly = overlay(poly, profile.clip, OverlayNG.INTERSECTION);
            if (!poly.isEmpty())
              regions.computeIfAbsent(q.color(), k -> new ArrayList<>()).add(poly);
          }
          for (var entry : regions.entrySet()) {
            var region =
                overlay(
                    overlay(union(entry.getValue()), available, OverlayNG.INTERSECTION),
                    occupied,
                    OverlayNG.DIFFERENCE);
            if (region.isEmpty()) continue;
            tiled(region, 1.5, origin, height, entry.getKey(), quads);
            occupied = overlay(occupied, region, OverlayNG.UNION);
          }
        }
        var neutral = overlay(footprint, occupied, OverlayNG.DIFFERENCE);
        tiled(
            neutral,
            1.5,
            origin,
            height,
            RoadMeshBuilder.surfaceColor(material.settings().surface()),
            quads);
      }
    }
    for (int i = 0; i < quads.size(); i++)
      quads.set(
          i, quads.get(i).textured(RoadMeshBuilder.materialTexture(material.settings().surface())));
    List<RoadMeshBuilder.Quad> deck = List.copyOf(quads);
    DeckIndex indexedDeck = new DeckIndex(deck, origin);
    var junctionPaint =
        JunctionPaintBuilder.build(
            roads,
            nodes.stream().map(n -> n.junction).toList(),
            origin,
            footprint,
            mask,
            paintCore);
    List<RoadMeshBuilder.Quad> shoulderFaces = new ArrayList<>();
    drape(shoulders, indexedDeck, origin, .006, 0xff55534f, shoulderFaces);
    for (var q : shoulderFaces) {
      V3 mid = q.a().add(q.b()).add(q.c()).add(q.d()).mul(.25);
      var point = new Coordinate(mid.x() - origin.x(), mid.z() - origin.z());
      Profile closest = null;
      double[] sample = null;
      for (var profile : profiles) {
        var value = profile.sample(point);
        if (sample == null || value[1] < sample[1]) {
          sample = value;
          closest = profile;
        }
      }
      int side = sample[2] >= 0 ? 1 : -1;
      if (closest.road.paint().shoulderVisible(side))
        quads.add(
            new RoadMeshBuilder.Quad(
                q.a(),
                q.b(),
                q.c(),
                q.d(),
                closest.road.paint().shoulderColor(side, 0xff55534f),
                RoadMeshBuilder.materialTexture(closest.road.settings().surface()),
                .006));
    }
    // Saving an explicit copy of the default must not switch off shared curved edges.
    // Only a common visible solid style is continued; distinct/dashed styles retain their
    // authored independent clipping and dash layout.
    var sharedEdge = material.paint().boundary(-1, material.settings());
    boolean continuousEdges =
        sharedEdge.visible()
            && sharedEdge.pattern() == RoadPaint.Pattern.SOLID
            && profiles.stream()
                .allMatch(
                    p -> {
                      var left = p.road.paint().boundary(-1, p.road.settings());
                      var right = p.road.paint().boundary(-2, p.road.settings());
                      return sameSolidEdge(sharedEdge, left) && sameSolidEdge(sharedEdge, right);
                    });
    Geometry connectedEdgeClear = connectedInteriorEdges(profiles, connectedColors, origin);
    Map<Integer, List<Geometry>> paintLayers = new HashMap<>();
    Geometry laneCaps = endCaps(profiles, true).buffer(.26, 2);
    if (continuousEdges) {
      Geometry stripe =
          overlay(
              lanes.buffer(-.12 + sharedEdge.width() / 2, 8),
              lanes.buffer(-.12 - sharedEdge.width() / 2, 8),
              OverlayNG.DIFFERENCE);
      stripe = overlay(stripe, laneCaps, OverlayNG.DIFFERENCE);
      stripe = overlay(stripe, mask, OverlayNG.INTERSECTION);
      stripe = overlay(stripe, junctionPaint.clear(), OverlayNG.DIFFERENCE);
      // This stripe already follows the merged lane perimeter. Color bridges may erase
      // original interior stripes, but must not punch gaps in this shared exterior line.
      paintLayers
          .computeIfAbsent(0xff000000 | sharedEdge.rgb(), k -> new ArrayList<>())
          .add(stripe);
    }

    Geometry laneBoundary = lanes.getBoundary();
    Map<Double, Geometry> edgeBands = new HashMap<>();
    for (Profile profile : profiles)
      for (int boundaryId : BoundaryMeshBuilder.ids(profile.road.settings())) {
        var stripeClear = boundaryId < 0 ? paintCore : mainlinePaintCores.getOrDefault(profile.road.id(),paintCore);
        Geometry edgeBand = null;
        if (boundaryId < 0 && !continuousEdges) {
          var style = profile.road.paint().boundary(boundaryId, profile.road.settings());
          boolean paired =
              switch (style.pattern()) {
                case DOUBLE_SOLID, DOUBLE_DASHED, SOLID_DASHED, DASHED_SOLID -> true;
                default -> false;
              };
          double extent = .12 + style.width() / 2 + (paired ? style.separation() / 2 : 0) + .02;
          edgeBand = edgeBands.computeIfAbsent(extent, width -> laneBoundary.buffer(width, 4));
        }
        for (var q : BoundaryMeshBuilder.build(profile.road, List.of(boundaryId))) {
          Geometry paint = polygon(q, origin);
          // The shared exterior already supplies default edge lines. Restore original strips
          // only at open ribbon cuts; restoring whole strips reintroduces edges inside the gore.
          if (continuousEdges && boundaryId < 0) {
            if (!paint.getEnvelopeInternal().intersects(laneCaps.getEnvelopeInternal())) continue;
            paint = overlay(paint, laneCaps, OverlayNG.INTERSECTION);
            if (paint.isEmpty()) continue;
          }
          if (edgeBand != null) {
            paint = overlay(paint, edgeBand, OverlayNG.INTERSECTION);
            if (paint.isEmpty()) continue;
          }
          if (!paint.getEnvelopeInternal().intersects(mask.getEnvelopeInternal())) continue;
          paint =
              overlay(
                  overlay(paint, profile.clip, OverlayNG.INTERSECTION),
                  stripeClear,
                  OverlayNG.DIFFERENCE);
          // Explicit edge styles must obey the same exterior as default shared edge lines.
          // An ordinary angled/offset endpoint join may have no intersection paintCore.
          // Keep each style intact outside the other connected road's drivable surface.
          if (boundaryId < 0 && !paint.isEmpty()) {
            var point = paint.getCentroid().getCoordinate();
            double ownHeight = profile.sample(point)[0];
            for (var other : profiles) {
              if (other == profile
                  || !other.lanes.getEnvelopeInternal().intersects(paint.getEnvelopeInternal())
                  || Math.abs(other.sample(point)[0] - ownHeight) > 1.2) continue;
              paint = overlay(paint, other.lanes, OverlayNG.DIFFERENCE);
              if (paint.isEmpty()) break;
            }
          }
          paint = overlay(paint, junctionPaint.clear(), OverlayNG.DIFFERENCE);
          if (boundaryId < 0) paint = overlay(paint, connectedEdgeClear, OverlayNG.DIFFERENCE);
          if (!paint.isEmpty())
            paintLayers.computeIfAbsent(q.color(), k -> new ArrayList<>()).add(paint);
        }
      }
    var artworkClear =
        union(
            profiles.stream()
                .flatMap(
                    p -> dev.jonny.createroads.paint.ArtworkMesh.clearanceFaces(p.road).stream())
                .map(q -> polygon(q, origin))
                .toList());
    paintLayers.forEach(
        (color, parts) ->
            drape(
                overlay(union(parts), artworkClear, OverlayNG.DIFFERENCE),
                indexedDeck,
                origin,
                color == 0xffeeeedd ? 0.015 : 0.018,
                color,
                quads));
    junctionPaint
        .layers()
        .forEach(
            (color, area) ->
                drape(
                    overlay(area, artworkClear, OverlayNG.DIFFERENCE),
                    indexedDeck,
                    origin,
                    .025,
                    color,
                    quads));
    Geometry boundary = overlay(full.getBoundary(), mask, OverlayNG.INTERSECTION);
    // Profile ends are open connections, not exterior roadside walls.
    boundary = overlay(boundary, endCaps(profiles, false).buffer(.02, 2), OverlayNG.DIFFERENCE);
    lines(
        boundary,
        points -> {
          for (int i = 1; i < points.length; i++) {
            V3 a = world(points[i - 1], origin, height.applyAsDouble(points[i - 1])),
                b = world(points[i], origin, height.applyAsDouble(points[i]));
            quads.add(
                new RoadMeshBuilder.Quad(a, a.add(0, -0.18, 0), b.add(0, -0.18, 0), b, 0xff24262a));
          }
        });
    var patch = new Patch(id, input, origin, mask, footprint, profiles, quads);
    patch.full = full;
    patch.lanes = lanes;
    patch.heightMemo = heightMemo;
    patch.shoulders = shoulders;
    patch.core = core;
    patch.paintCore = paintCore;
    patch.mainlinePaintCores = mainlinePaintCores;
    patch.rounding = rounding;
    patch.roundingPrepared = PreparedGeometryFactory.prepare(rounding);
    patch.exposed = boundary;
    patch.decorationRuns = patch.exteriorRuns();
    patch.deck = deck;
    patch.approaches = junctionPaint.approaches();
    patch.shellMask = footprint.buffer(.12, 4);
    patch.shellPrepared = PreparedGeometryFactory.prepare(patch.shellMask);
    return patch;
  }

  /** Only matching colors at an actual graph attachment can bridge the shared drivable area. */
  private static Map<Integer, Geometry> connectedColors(
      List<Profile> profiles,
      List<Node> nodes,
      Map<UUID, RoadSpline> roads,
      V3 origin,
      Geometry footprint,
      Geometry lanes) {
    if (profiles.stream()
        .noneMatch(
            p ->
                p.road.paint().asphalt() >= 0
                    || !p.road.paint().laneColors().isEmpty()
                    || !p.road.paint().artwork().coats().isEmpty())) return Map.of();
    Map<UUID, Map<Integer, Geometry>> regions = new HashMap<>();
    for (var profile : profiles) {
      Map<Integer, List<Geometry>> parts = new TreeMap<>();
      for (var q : RoadMeshBuilder.materialFaces(profile.road)) {
        if (!quadEnvelope(q, origin).intersects(profile.clip.getEnvelopeInternal())) continue;
        var poly = overlay(polygon(q, origin), profile.lanes, OverlayNG.INTERSECTION);
        poly = overlay(poly, profile.clip, OverlayNG.INTERSECTION);
        if (!poly.isEmpty()) parts.computeIfAbsent(q.color(), k -> new ArrayList<>()).add(poly);
      }
      var colors = new TreeMap<Integer, Geometry>();
      parts.forEach((c, p) -> colors.put(c, union(p)));
      regions.put(profile.road.id(), colors);
    }
    Map<Integer, List<Geometry>> joined = new TreeMap<>();
    for (var node : nodes) {
      var attachments = node.junction.attachments();
      for (int i = 0; i < attachments.size(); i++)
        for (int j = 0; j < i; j++) {
          var a = attachments.get(i);
          var b = attachments.get(j);
          var ra = roads.get(a.road());
          var rb = roads.get(b.road());
          if (ra == null
              || rb == null
              || !regions.containsKey(a.road())
              || !regions.containsKey(b.road())) continue;
          if (Math.abs(ra.at(a.segment(), a.t()).y() - rb.at(b.segment(), b.t()).y()) > 1.2)
            continue;
          var ca = attachmentColors(ra, a);
          var cb = attachmentColors(rb, b);
          for (int color : ca) {
            if (!cb.contains(color)) continue;
            if (color == RoadMeshBuilder.surfaceColor(ra.settings().surface())
                && color == RoadMeshBuilder.surfaceColor(rb.settings().surface())) continue;
            var ga = regions.get(a.road()).get(color);
            var gb = regions.get(b.road()).get(color);
            if (ga == null || gb == null) continue;
            var candidate =
                close(
                    union(List.of(ga, gb)),
                    Math.max(ra.settings().maxWidth(), rb.settings().maxWidth()));
            candidate = overlay(candidate, lanes, OverlayNG.INTERSECTION);
            var others = new ArrayList<Geometry>();
            for (var r : regions.values())
              for (var e : r.entrySet()) if (e.getKey() != color) others.add(e.getValue());
            candidate = overlay(candidate, union(others), OverlayNG.DIFFERENCE);
            candidate = overlay(candidate, footprint, OverlayNG.INTERSECTION);
            if (!candidate.isEmpty())
              joined.computeIfAbsent(color, k -> new ArrayList<>()).add(candidate);
          }
        }
    }
    Map<Integer, Geometry> result = new LinkedHashMap<>();
    joined.forEach((c, p) -> result.put(c, union(p)));
    return result;
  }

  private static Set<Integer> attachmentColors(RoadSpline road, RoadJunction.Attachment a) {
    var path = new RoadPath(road);
    var at = path.closest(road.at(a.segment(), a.t()));
    Set<Integer> colors = new TreeSet<>();
    for (int lane = 0; lane < road.settings().maxLanes(); lane++) {
      if (a.lane() >= 0 && a.lane() != lane || path.laneWidth(lane, at) < .1) continue;
      colors.add(
          road.paint()
              .laneColor(
                  lane,
                  RoadMeshBuilder.surfaceColor(road.settings().surface()),
                  at.distance() / path.length));
    }
    return colors;
  }

  private static boolean sameSolidEdge(RoadPaint.Boundary a, RoadPaint.Boundary b) {
    return b.visible()
        && b.pattern() == RoadPaint.Pattern.SOLID
        && a.rgb() == b.rgb()
        && a.width() == b.width();
  }

  private static Geometry connectedInteriorEdges(
      List<Profile> profiles, Map<Integer, Geometry> colors, V3 origin) {
    if (colors.isEmpty()) return GF.createPolygon();
    var original = new ArrayList<Geometry>();
    for (var p : profiles)
      for (var q : RoadMeshBuilder.materialFaces(p.road))
        if (colors.containsKey(q.color()))
          original.add(overlay(polygon(q, origin), p.lanes, OverlayNG.INTERSECTION));
    var bridges =
        overlay(union(new ArrayList<>(colors.values())), union(original), OverlayNG.DIFFERENCE);
    return bridges.isEmpty() ? bridges : bridges.buffer(.3, 4);
  }

  private static RoadSpline.Sample atDistance(RoadSpline.Sample a, RoadSpline.Sample b, double d) {
    if (d <= a.distance()) return a;
    if (d >= b.distance()) return b;
    double t = (d - a.distance()) / (b.distance() - a.distance());
    return new RoadSpline.Sample(
        a.position().lerp(b.position(), t),
        a.right().lerp(b.right(), t),
        d,
        b.segment(),
        (a.segment() == b.segment() ? a.t() : 0) * (1 - t) + b.t() * t,
        a.bank() * (1 - t) + b.bank() * t);
  }

  /** Transverse cuts of each contiguous local ribbon; never paint or decorate these caps. */
  private static Geometry endCaps(List<Profile> profiles, boolean lanesOnly) {
    List<Geometry> caps = new ArrayList<>();
    for (var profile : profiles) {
      double total = profile.road.samples(.5).getLast().distance();
      for (int i = 0; i < profile.spans.size(); i++) {
        var span = profile.spans.get(i);
        if (i == 0 || !profile.spans.get(i - 1).b.equals(span.a))
          caps.add(endCap(span.a, profile.road.settings(), total, lanesOnly));
        if (i == profile.spans.size() - 1 || !span.b.equals(profile.spans.get(i + 1).a))
          caps.add(endCap(span.b, profile.road.settings(), total, lanesOnly));
      }
    }
    return union(caps);
  }

  private static Geometry endCap(
      RoadSpline.Sample sample, RoadSettings settings, double total, boolean lanesOnly) {
    double half =
        settings.widthAt(sample.distance(), total) / 2 - (lanesOnly ? settings.shoulder() : 0);
    var a = sample.position().add(sample.right().mul(-half));
    var b = sample.position().add(sample.right().mul(half));
    return GF.createLineString(
        new Coordinate[] {new Coordinate(a.x(), a.z()), new Coordinate(b.x(), b.z())});
  }

  private static RoadSpline.Sample local(RoadSpline.Sample s, V3 origin) {
    return new RoadSpline.Sample(
        s.position().sub(origin), s.right(), s.distance(), s.segment(), s.t(), s.bank());
  }

  private static double blendedHeight(List<Profile> profiles, Coordinate p) {
    Point point = GF.createPoint(p);
    double y = 0, total = 0, best = Double.POSITIVE_INFINITY, fallback = 0;
    for (Profile profile : profiles) {
      double[] sample = profile.sample(p);
      if (sample[1] < best) {
        best = sample[1];
        fallback = sample[0];
      }
      double outside = profile.prepared.covers(point) ? 0 : profile.full.distance(point);
      double t = Math.clamp(outside / 2, 0, 1);
      double support = 1 - t * t * (3 - 2 * t);
      if (support > 0) {
        double weight = support / (0.25 + sample[1] * sample[1]);
        y += sample[0] * weight;
        total += weight;
      }
    }
    return total > 0 ? y / total : fallback;
  }

  public static List<RoadMeshBuilder.Quad> clearArtworkPaint(
      RoadSpline road, List<RoadMeshBuilder.Quad> faces) {
    var cuts = dev.jonny.createroads.paint.ArtworkMesh.clearanceFaces(road);
    if (cuts.isEmpty()) return List.copyOf(faces);
    var origin = road.points().getFirst().position();
    var clear = union(cuts.stream().map(q -> polygon(q, origin)).toList());
    var prepared = PreparedGeometryFactory.prepare(clear);
    var out = new ArrayList<RoadMeshBuilder.Quad>();
    for (var q : faces) {
      var poly = polygon(q, origin);
      if (prepared.disjoint(poly)) {
        out.add(q);
        continue;
      }
      var rest = overlay(poly, clear, OverlayNG.DIFFERENCE);
      triangles(
          rest, origin, c -> quadHeight(q, c.x + origin.x(), c.y + origin.z()), q.color(), out);
    }
    return List.copyOf(out);
  }

  public static List<RoadMeshBuilder.Quad> trim(
      RoadSpline road, RoadMeshBuilder.Quad quad, List<Patch> patches) {
    List<RoadMeshBuilder.Quad> current = List.of(quad);
    for (Patch patch : patches) {
      List<RoadMeshBuilder.Quad> next = new ArrayList<>();
      for (var q : current) {
        int from = next.size();
        trimOne(road, q, patch, next);
        for (int i = from; i < next.size(); i++)
          next.set(i, next.get(i).textured(q.texture()).raised(q.offset()));
      }
      current = next;
      if (current.isEmpty()) break;
    }
    return current;
  }

  private static void trimOne(
      RoadSpline road, RoadMeshBuilder.Quad q, Patch p, List<RoadMeshBuilder.Quad> out) {
    if (!p.roads.contains(road.id())) {
      out.add(q);
      return;
    }
    if (!quadEnvelope(q, p.origin).intersects(p.mask.getEnvelopeInternal())) {
      out.add(q);
      return;
    }
    Profile profile =
        p.profiles.stream().filter(v -> v.road.id().equals(road.id())).findFirst().orElseThrow();
    double wx = (q.a().x() + q.b().x() + q.c().x() + q.d().x()) / 4;
    double wz = (q.a().z() + q.b().z() + q.c().z() + q.d().z()) / 4;
    double wy = (q.a().y() + q.b().y() + q.c().y() + q.d().y()) / 4;
    // Test against this road's own parametric arm, never the already blended junction deck.
    double ownHeight =
        profile.sample(new Coordinate(wx - p.origin.x(), wz - p.origin.z()))[0] + p.origin.y();
    if (Math.abs(wy - ownHeight) > 1) {
      out.add(q);
      return;
    }
    // The patch owns the entire merged surface, including areas outside this arm's
    // sampled ribbon. Keeping that arm's residual triangles here leaves shoulder wedges
    // over the replacement asphalt when curve tessellations differ at a cut.
    Geometry clipMask = p.footprint;
    var prepared = p.footprintPrepared;
    Geometry poly = polygon(q, p.origin);
    if (poly.getArea() < EPS) {
      out.addAll(subtractVertical(q, p.origin, clipMask, prepared));
      return;
    }
    if (prepared.covers(poly)) return;
    if (prepared.disjoint(poly)) {
      out.add(q);
      return;
    }
    Geometry rest = overlay(poly, clipMask, OverlayNG.DIFFERENCE);
    if (Math.abs(rest.getArea() - poly.getArea()) < EPS) {
      out.add(q);
      return;
    }
    triangles(
        rest, p.origin, c -> quadHeight(q, c.x + p.origin.x(), c.y + p.origin.z()), q.color(), out);
  }

  public static double heightOn(RoadMeshBuilder.Quad q, double x, double z) {
    return quadHeight(q, x, z);
  }

  private static double quadHeight(RoadMeshBuilder.Quad q, double x, double z) {
    double[] first = bary(q.a(), q.b(), q.c(), x, z);
    // A draped face is a triangle stored as a quad with c == d. Robust polygon clipping can
    // round a vertex a few ulps outside a thin triangle. Continue its supporting plane rather
    // than falling through to the degenerate second triangle and returning the first height.
    if (first != null && q.c().equals(q.d()))
      return first[0] * q.a().y() + first[1] * q.b().y() + (1 - first[0] - first[1]) * q.c().y();
    if (first != null && first[0] >= -1e-6 && first[1] >= -1e-6 && first[0] + first[1] <= 1 + 1e-6)
      return first[0] * q.a().y() + first[1] * q.b().y() + (1 - first[0] - first[1]) * q.c().y();
    double[] second = bary(q.a(), q.c(), q.d(), x, z);
    if (second == null) return q.a().y();
    return second[0] * q.a().y() + second[1] * q.c().y() + (1 - second[0] - second[1]) * q.d().y();
  }

  private static double[] bary(V3 a, V3 b, V3 c, double x, double z) {
    double det = (b.z() - c.z()) * (a.x() - c.x()) + (c.x() - b.x()) * (a.z() - c.z());
    if (det == 0) return null;
    return new double[] {
      ((b.z() - c.z()) * (x - c.x()) + (c.x() - b.x()) * (z - c.z())) / det,
      ((c.z() - a.z()) * (x - c.x()) + (a.x() - c.x()) * (z - c.z())) / det
    };
  }

  private static double fraction(Coordinate c, V3 a, V3 b, V3 o) {
    double x = c.x + o.x() - a.x(), z = c.y + o.z() - a.z(), dx = b.x() - a.x(), dz = b.z() - a.z();
    return Math.clamp((x * dx + z * dz) / Math.max(EPS, dx * dx + dz * dz), 0, 1);
  }

  /**
   * A simple ribbon already has an exact perimeter; avoid unioning hundreds of adjoining cells.
   * Folded/self-intersecting strips retain the original robust polygon-union fallback.
   */
  private static Geometry ribbonFootprint(
      List<Span> spans, RoadSettings settings, double total, boolean lanesOnly) {
    List<Geometry> runs = new ArrayList<>();
    for (int from = 0; from < spans.size(); ) {
      int to = from + 1;
      while (to < spans.size() && spans.get(to - 1).b.equals(spans.get(to).a)) to++;
      List<RoadSpline.Sample> samples = new ArrayList<>();
      samples.add(spans.get(from).a);
      for (int i = from; i < to; i++) samples.add(spans.get(i).b);
      Coordinate[] ring = new Coordinate[samples.size() * 2 + 1];
      double sumArea = 0;
      for (int i = 0; i < samples.size(); i++) {
        var sample = samples.get(i);
        double half =
            settings.widthAt(sample.distance(), total) / 2 - (lanesOnly ? settings.shoulder() : 0);
        ring[i] = coord(sample.position().add(sample.right().mul(-half)), new V3(0, 0, 0));
        ring[ring.length - 2 - i] =
            coord(sample.position().add(sample.right().mul(half)), new V3(0, 0, 0));
        if (i > 0) {
          Coordinate a = ring[i - 1],
              b = ring[i],
              c = ring[ring.length - 2 - i],
              d = ring[ring.length - 1 - i];
          sumArea +=
              Math.abs(
                  (a.x * b.y - b.x * a.y + b.x * c.y - c.x * b.y + c.x * d.y - d.x * c.y + d.x * a.y
                          - a.x * d.y)
                      / 2);
        }
      }
      ring[ring.length - 1] = ring[0];
      Polygon outline = GF.createPolygon(ring);
      if (outline.isValid() && Math.abs(outline.getArea() - sumArea) < 1e-6) runs.add(outline);
      else {
        List<Geometry> pieces = new ArrayList<>();
        for (int i = from; i < to; i++) {
          var span = spans.get(i);
          double
              ha =
                  settings.widthAt(span.a.distance(), total) / 2
                      - (lanesOnly ? settings.shoulder() : 0),
              hb =
                  settings.widthAt(span.b.distance(), total) / 2
                      - (lanesOnly ? settings.shoulder() : 0);
          pieces.add(ribbonPolygon(span.a, span.b, ha, hb));
        }
        runs.add(union(pieces));
      }
      from = to;
    }
    return runs.size() == 1 ? runs.getFirst() : union(runs);
  }

  private static Geometry ribbonPolygon(
      RoadSpline.Sample a, RoadSpline.Sample b, double halfA, double halfB) {
    V3 p = a.position().add(a.right().mul(-halfA)),
        q = b.position().add(b.right().mul(-halfB)),
        r = b.position().add(b.right().mul(halfB)),
        s = a.position().add(a.right().mul(halfA));
    return GF.createPolygon(
            new Coordinate[] {
              coord(p, new V3(0, 0, 0)),
              coord(q, new V3(0, 0, 0)),
              coord(r, new V3(0, 0, 0)),
              coord(s, new V3(0, 0, 0)),
              coord(p, new V3(0, 0, 0))
            })
        .buffer(0);
  }

  private static Geometry polygon(RoadMeshBuilder.Quad q, V3 o) {
    Coordinate a = coord(q.a(), o), b = coord(q.b(), o), c = coord(q.c(), o), d = coord(q.d(), o);
    Polygon polygon = GF.createPolygon(new Coordinate[] {a, b, c, d, a});
    // A folded strip can produce a zero-area bow-tie. It still needs repair before overlay.
    if (!polygon.isValid()) return GeometryFixer.fix(polygon);
    return polygon.getArea() < EPS ? GF.createPolygon() : polygon;
  }

  private static Envelope quadEnvelope(RoadMeshBuilder.Quad q, V3 origin) {
    var e = new Envelope();
    for (var v : List.of(q.a(), q.b(), q.c(), q.d())) e.expandToInclude(coord(v, origin));
    return e;
  }

  private static List<RoadMeshBuilder.Quad> subtractVertical(
      RoadMeshBuilder.Quad q, V3 origin, Geometry clip, PreparedGeometry prepared) {
    return clipVertical(q, origin, clip, false);
  }

  private static List<RoadMeshBuilder.Quad> clipVertical(
      RoadMeshBuilder.Quad q, V3 origin, Geometry clip, boolean inside) {
    var vertices = List.of(q.a(), q.b(), q.c(), q.d());
    V3 a = q.a(), b = q.a();
    double longest = 0;
    for (var x : vertices)
      for (var y : vertices) {
        double d = x.sub(y).horizontal();
        if (d > longest) {
          longest = d;
          a = x;
          b = y;
        }
      }
    if (longest < 1e-7)
      return (org.locationtech.jts.algorithm.locate.SimplePointInAreaLocator.locate(
                      coord(a, origin), clip)
                  != org.locationtech.jts.geom.Location.EXTERIOR)
              != inside
          ? List.of()
          : List.of(q);
    var line = GF.createLineString(new Coordinate[] {coord(a, origin), coord(b, origin)});
    // Relate-based prepared covers/disjoint can throw a side-location conflict for
    // nearly collinear caps. The robust overlay already handles both quick-path cases.
    if (!line.getEnvelopeInternal().intersects(clip.getEnvelopeInternal()))
      return inside ? List.of() : List.of(q);
    final V3 start = a, end = b;
    var out = new ArrayList<RoadMeshBuilder.Quad>();
    lines(
        overlay(line, clip, inside ? OverlayNG.INTERSECTION : OverlayNG.DIFFERENCE),
        cs -> {
          for (int i = 1; i < cs.length; i++) {
            double t0 = fraction(cs[i - 1], start, end, origin),
                t1 = fraction(cs[i], start, end, origin);
            var piece = clipStation(vertices, start, end, Math.min(t0, t1), true);
            piece = clipStation(piece, start, end, Math.max(t0, t1), false);
            for (int k = 2; k < piece.size(); k++) {
              var p = piece.getFirst();
              var r = piece.get(k - 1);
              var v = piece.get(k);
              var u = r.sub(p);
              var w = v.sub(p);
              double nx = u.y() * w.z() - u.z() * w.y(),
                  ny = u.z() * w.x() - u.x() * w.z(),
                  nz = u.x() * w.y() - u.y() * w.x();
              if (nx * nx + ny * ny + nz * nz > 1e-18)
                out.add(new RoadMeshBuilder.Quad(p, r, v, v, q.color()));
            }
          }
        });
    return out;
  }

  private static List<V3> clipStation(
      List<V3> polygon, V3 start, V3 end, double station, boolean after) {
    var out = new ArrayList<V3>();
    if (polygon.isEmpty()) return out;
    var axis = end.sub(start);
    double length = axis.x() * axis.x() + axis.z() * axis.z();
    V3 a = polygon.getLast();
    double da =
        ((a.x() - start.x()) * axis.x() + (a.z() - start.z()) * axis.z()) / length - station;
    if (!after) da = -da;
    for (var b : polygon) {
      double db =
          ((b.x() - start.x()) * axis.x() + (b.z() - start.z()) * axis.z()) / length - station;
      if (!after) db = -db;
      if ((da >= -1e-9) != (db >= -1e-9)) out.add(a.lerp(b, Math.clamp(da / (da - db), 0, 1)));
      if (db >= -1e-9) out.add(b);
      a = b;
      da = db;
    }
    return out;
  }

  private static Coordinate coord(V3 p, V3 origin) {
    return new Coordinate(p.x() - origin.x(), p.z() - origin.z());
  }

  private static V3 world(Coordinate c, V3 origin, double y) {
    return new V3(c.x + origin.x(), y, c.y + origin.z());
  }

  private static Geometry close(Geometry geometry, double radius) {
    Geometry rounded = geometry.buffer(radius, 8).buffer(-radius, 8);
    // Retain every original footprint point: numerical erosion must never create a seam.
    return overlay(geometry, rounded, OverlayNG.UNION);
  }

  private static Geometry union(Collection<Geometry> geometries) {
    return geometries.isEmpty() ? GF.createPolygon() : OverlayNGRobust.union(geometries, GF);
  }

  private static Geometry overlay(Geometry a, Geometry b, int op) {
    return OverlayNGRobust.overlay(homogeneous(a), homogeneous(b), op);
  }

  /**
   * Touching paint can return polygons plus isolated lines/points; overlay accepts one dimension.
   */
  private static Geometry homogeneous(Geometry geometry) {
    if (geometry.getClass() != GeometryCollection.class) return geometry;
    List<Geometry> parts = new ArrayList<>();
    collectDimension(geometry, geometry.getDimension(), parts);
    return GF.buildGeometry(parts);
  }

  private static void collectDimension(Geometry geometry, int dimension, List<Geometry> out) {
    if (geometry instanceof GeometryCollection) {
      for (int i = 0; i < geometry.getNumGeometries(); i++)
        collectDimension(geometry.getGeometryN(i), dimension, out);
    } else if (!geometry.isEmpty() && geometry.getDimension() == dimension) out.add(geometry);
  }

  private record DeckFace(int order, RoadMeshBuilder.Quad quad, Geometry polygon) {}

  private static final class DeckIndex {
    final STRtree index = new STRtree();

    DeckIndex(List<RoadMeshBuilder.Quad> deck, V3 origin) {
      for (int i = 0; i < deck.size(); i++) {
        var shape = polygon(deck.get(i), origin);
        index.insert(shape.getEnvelopeInternal(), new DeckFace(i, deck.get(i), shape));
      }
      index.build();
    }

    @SuppressWarnings("unchecked")
    List<DeckFace> query(Envelope envelope) {
      List<DeckFace> faces = new ArrayList<>(index.query(envelope));
      faces.sort(Comparator.comparingInt(DeckFace::order));
      return faces;
    }
  }

  private static void drape(
      Geometry area,
      DeckIndex deck,
      V3 origin,
      double offset,
      int color,
      List<RoadMeshBuilder.Quad> out) {
    int firstOutput = out.size();
    area = homogeneous(area);
    if (area.isEmpty() || area.getDimension() < 2) return;
    PreparedGeometry prepared = PreparedGeometryFactory.prepare(area);
    for (var indexed : deck.query(area.getEnvelopeInternal())) {
      Geometry triangle = indexed.polygon;
      if (!prepared.intersects(triangle)) continue;
      Geometry clipped =
          prepared.covers(triangle) ? triangle : overlay(area, triangle, OverlayNG.INTERSECTION);
      var face = indexed.quad;
      triangles(
          clipped,
          origin,
          c -> quadHeight(face, c.x + origin.x(), c.y + origin.z()) + offset,
          color,
          out);
    }
    for (int i = firstOutput; i < out.size(); i++) out.set(i, out.get(i).raised(offset));
  }

  private static void tiled(
      Geometry area,
      double spacing,
      V3 origin,
      ToDoubleFunction<Coordinate> height,
      int color,
      List<RoadMeshBuilder.Quad> out) {
    tiled(area, spacing, origin, height, c -> color, out);
  }

  private static void tiled(
      Geometry area,
      double spacing,
      V3 origin,
      ToDoubleFunction<Coordinate> height,
      java.util.function.ToIntFunction<Coordinate> color,
      List<RoadMeshBuilder.Quad> out) {
    Envelope e = area.getEnvelopeInternal();
    spacing = Math.max(spacing, Math.sqrt(area.getArea() / 2048));
    PreparedGeometry prepared = PreparedGeometryFactory.prepare(area);
    for (double x = Math.floor(e.getMinX() / spacing) * spacing; x < e.getMaxX(); x += spacing)
      for (double z = Math.floor(e.getMinY() / spacing) * spacing; z < e.getMaxY(); z += spacing) {
        Geometry tile = GF.toGeometry(new Envelope(x, x + spacing, z, z + spacing));
        boolean inside = prepared.covers(tile);
        if (inside || prepared.intersects(tile))
          triangles(
              inside ? tile : overlay(area, tile, OverlayNG.INTERSECTION),
              origin,
              height,
              color.applyAsInt(new Coordinate(x + spacing / 2, z + spacing / 2)),
              out);
      }
  }

  private static void triangles(
      Geometry area,
      V3 origin,
      ToDoubleFunction<Coordinate> height,
      int color,
      List<RoadMeshBuilder.Quad> out) {
    for (int i = 0; i < area.getNumGeometries(); i++) {
      Geometry part = area.getGeometryN(i);
      if (!(part instanceof Polygon) || part.getArea() < EPS) continue;
      Geometry tris = PolygonTriangulator.triangulate(part);
      for (int j = 0; j < tris.getNumGeometries(); j++) {
        Coordinate[] c = tris.getGeometryN(j).getCoordinates();
        V3 a = world(c[0], origin, height.applyAsDouble(c[0])),
            b = world(c[1], origin, height.applyAsDouble(c[1])),
            v = world(c[2], origin, height.applyAsDouble(c[2]));
        // JTS polygon winding is independent of the Minecraft face orientation.
        // Deck and paint triangles must face upward for shader-pack lighting.
        var triangle = new RoadMeshBuilder.Quad(a, b, v, v, color);
        out.add(triangle.normal().y() < 0 ? new RoadMeshBuilder.Quad(a, v, b, b, color) : triangle);
      }
    }
  }

  private static void lines(Geometry geometry, java.util.function.Consumer<Coordinate[]> consumer) {
    for (int i = 0; i < geometry.getNumGeometries(); i++) {
      Geometry part = geometry.getGeometryN(i);
      if (part instanceof LineString) consumer.accept(part.getCoordinates());
      else if (part instanceof GeometryCollection) lines(part, consumer);
    }
  }
}
