package dev.jonny.createroads.module;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.index.strtree.STRtree;

/**
 * A local union of swept, convex tunnel bores, rather than a box around a pavement junction. Inner
 * skins are trimmed by inner bores and outer skins by outer bores. Uncovered roads only cut an exit
 * aperture: they never inherit a ceiling or walls from a neighboring tunnel. All work is pure
 * geometry, built once on the existing mesh worker and indexed by span.
 */
final class TunnelJunctionClipper {
  private static final double EPS = 1e-7;
  private final RoadModule module;
  private final RoadSpline road;
  private final List<JunctionMeshBuilder.Patch> patches;
  private final STRtree inner = new STRtree(), outer = new STRtree();
  private final STRtree ownInner = new STRtree(), ownOuter = new STRtree();

  private record Portal(RoadMeshBuilder.Quad face, UUID source) {}

  private final List<Portal> apertures = new ArrayList<>();
  private int order;
  private RoadSpline.Sample lastSample;
  private Set<UUID> lastActive = Set.of();
  private final Set<UUID> openRoofs = new HashSet<>();

  private record Plane(V3 origin, V3 normal, double offset, boolean cap) {
    double distance(V3 p) {
      return p.sub(origin).dot(normal) - offset;
    }
  }

  private record Volume(
      int order,
      UUID owner,
      boolean aperture,
      Set<UUID> patches,
      List<Plane> planes,
      Envelope envelope,
      double low,
      double high) {}

  TunnelJunctionClipper(
      RoadModule module,
      RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,
      Collection<RoadModule> modules,
      Map<UUID, RoadSpline> roads) {
    this.module = module;
    this.road = road;
    this.patches = patches;
    if (!module.enclosed()) patches.forEach(p -> openRoofs.add(p.id()));
    var ids = new TreeSet<UUID>();
    patches.forEach(p -> ids.addAll(p.roads()));
    ids.remove(road.id());
    for (var id : ids) {
      var other = roads.get(id);
      if (other == null) continue;
      var path = new RoadPath(other);
      var shells =
          modules.stream()
              .filter(m -> m.type().equals("tunnel") && m.roads().equals(List.of(id)))
              .sorted(Comparator.comparing(RoadModule::id))
              .toList();
      // Split at exact attachment endpoints, so partial tunnel spans keep their authored portals.
      var stations = new TreeSet<Double>();
      int count = Math.max(1, (int) Math.ceil(path.length / .65));
      for (int i = 0; i <= count; i++) stations.add(path.length * i / count);
      for (var shell : shells) {
        stations.add(shell.from() * path.length);
        stations.add(shell.to() * path.length);
      }
      var distances = new ArrayList<>(stations);
      for (int i = 1; i < distances.size(); i++) {
        double start = distances.get(i - 1), end = distances.get(i);
        if (end - start < 1e-7) continue;
        var a = path.at(start);
        var b = path.at(end);
        var mid = path.at((start + end) / 2);
        var local = new HashSet<UUID>();
        for (var patch : patches)
          if (patch.roads().contains(id) && patch.appliesTo(other, mid)) local.add(patch.id());
        if (local.isEmpty()) continue;
        var covering =
            shells.stream()
                .filter(
                    m ->
                        mid.distance() >= m.from() * path.length
                            && mid.distance() <= m.to() * path.length)
                .toList();
        var matching = covering.stream().filter(module::sameStyle).toList();
        if (matching.stream().anyMatch(m -> !m.enclosed())) openRoofs.addAll(local);
        if (matching.isEmpty()) {
          add(path, a, b, module, true, false, local, inner);
          add(path, a, b, module, true, true, local, outer);
        } else
          for (var shell : matching) {
            add(path, a, b, shell, false, false, local, inner);
            add(path, a, b, shell, false, true, local, outer);
          }
      }
    }
    inner.build();
    outer.build();
    if (!apertures.isEmpty()) {
      var path = new RoadPath(road);
      double start = module.from() * path.length, end = module.to() * path.length;
      int count = Math.max(1, (int) Math.ceil((end - start) / .65));
      for (int i = 0; i < count; i++) {
        var a = path.at(start + (end - start) * i / count);
        var b = path.at(start + (end - start) * (i + 1) / count);
        var mid = path.at((a.distance() + b.distance()) / 2);
        var local = new HashSet<UUID>();
        for (var patch : patches) if (patch.appliesTo(road, mid)) local.add(patch.id());
        if (local.isEmpty()) continue;
        add(path, a, b, module, false, false, local, ownInner);
        add(path, a, b, module, false, true, local, ownOuter);
      }
    }
    ownInner.build();
    ownOuter.build();
  }

  private static List<V3> modernProfile(RoadModule module,double half,boolean outside) {
    return TunnelProfile.gallery(module) || TunnelProfile.retained(module)
        ? ModuleMeshBuilder.profile(RoadModule.TunnelStyle.CONCRETE_BOX,half+(outside?.34:0),
            module.height()+(outside?1.5:0))
        : TunnelProfile.shell(module,half,outside);
  }

  private void add(
      RoadPath path,
      RoadSpline.Sample a,
      RoadSpline.Sample b,
      RoadModule shell,
      boolean aperture,
      boolean outside,
      Set<UUID> local,
      STRtree index) {
    // Virtual road apertures use the inner bore on BOTH skins, leaving a solid portal lip.
    double expand = outside && !aperture ? .35 : 0;
    double half = path.road.settings().width() / 2;
    boolean modern = TunnelProfile.modern(shell);
    double scaleA=modern?1:(path.half(a)+.7)/(half+.7), scaleB=modern?1:(path.half(b)+.7)/(half+.7);
    var profileA=modern ? modernProfile(shell,path.half(a),outside&&!aperture) :
        ModuleMeshBuilder.profile(shell.style(),half+.7+expand,shell.height()+expand);
    var profileB=modern ? modernProfile(shell,path.half(b),outside&&!aperture) : profileA;
    var av = new ArrayList<V3>();
    var bv = new ArrayList<V3>();
    for (int i = 0; i < profileA.size(); i++) {
      double lift=i==0||i==profileA.size()-1?-.4:0;
      av.add(ModuleMeshBuilder.point(a,profileA.get(i).add(0,lift,0),scaleA));
      bv.add(ModuleMeshBuilder.point(b,profileB.get(i).add(0,lift,0),scaleB));
    }
    if (aperture && !outside)
      for (int i = 1; i < av.size(); i++)
        apertures.add(
            new Portal(
                new RoadMeshBuilder.Quad(
                    av.get(i - 1), av.get(i), bv.get(i), bv.get(i - 1), 0xffb6b7b0),
                path.road.id()));
    var origin = a.position().lerp(b.position(), .5);
    var vertices = new ArrayList<>(av);
    vertices.addAll(bv);
    V3 center = new V3(0, 0, 0);
    for (var v : vertices) center = center.add(v.sub(origin));
    center = origin.add(center.mul(1.0 / vertices.size()));
    var planes = new ArrayList<Plane>();
    for (int i = 0; i < av.size(); i++) {
      int j = (i + 1) % av.size();
      support(planes, av.get(i), bv.get(i), bv.get(j), center, vertices);
      support(planes, av.get(i), bv.get(j), av.get(j), center, vertices);
    }
    // Neighboring spans share these cross-section planes, including on slopes and banks.
    planes.add(new Plane(a.position(), forward(a).mul(-1), EPS, true));
    planes.add(new Plane(b.position(), forward(b), EPS, true));
    var envelope = new Envelope();
    double low = Double.POSITIVE_INFINITY, high = -low;
    for (var v : vertices) {
      envelope.expandToInclude(v.x(), v.z());
      low = Math.min(low, v.y());
      high = Math.max(high, v.y());
    }
    envelope.expandBy(EPS);
    var volume =
        new Volume(
            order++,
            aperture ? path.road.id() : shell.id(),
            aperture,
            Set.copyOf(local),
            List.copyOf(planes),
            envelope,
            low,
            high);
    index.insert(envelope, volume);
  }

  private static V3 forward(RoadSpline.Sample s) {
    return new V3(-s.right().z(), 0, s.right().x());
  }

  private static V3 cross(V3 a, V3 b) {
    return new V3(
        a.y() * b.z() - a.z() * b.y(),
        a.z() * b.x() - a.x() * b.z(),
        a.x() * b.y() - a.y() * b.x());
  }

  private static void support(List<Plane> planes, V3 a, V3 b, V3 c, V3 center, List<V3> vertices) {
    var normal = cross(b.sub(a), c.sub(a));
    if (normal.length() < 1e-9) return;
    normal = normal.normalized();
    if (center.sub(a).dot(normal) > 0) normal = normal.mul(-1);
    double offset = 0;
    for (var v : vertices) offset = Math.max(offset, v.sub(a).dot(normal));
    planes.add(new Plane(a, normal, offset, false));
  }

  List<RoadMeshBuilder.Quad> outside(
      RoadMeshBuilder.Quad face, RoadSpline.Sample sample, boolean exterior) {
    return outside(face, sample, exterior, null);
  }

  private List<RoadMeshBuilder.Quad> outside(
      RoadMeshBuilder.Quad face, RoadSpline.Sample sample, boolean exterior, UUID apertureSource) {
    if (sample != lastSample) {
      var current = new HashSet<UUID>();
      for (var patch : patches) if (patch.appliesTo(road, sample)) current.add(patch.id());
      lastActive = Set.copyOf(current);
      lastSample = sample;
    }
    var active = lastActive;
    if (active.isEmpty()) return List.of(face);
    var faces = List.of(face);
    // Preserve the existing explicit open-junction setting without rebuilding flat chambers.
    if (Math.abs(face.normal().y()) > .01)
      for (var patch : patches)
        if (active.contains(patch.id()) && openRoofs.contains(patch.id())) {
          var remaining = new ArrayList<RoadMeshBuilder.Quad>();
          for (var q : faces) remaining.addAll(patch.outside(q));
          faces = remaining;
        }
    var out = new ArrayList<RoadMeshBuilder.Quad>();
    for (var q : faces) out.addAll(outsideClosed(q, active, exterior, apertureSource));
    return out;
  }

  @SuppressWarnings("unchecked")
  private List<RoadMeshBuilder.Quad> outsideClosed(
      RoadMeshBuilder.Quad face, Set<UUID> active, boolean exterior, UUID apertureSource) {
    var envelope = new Envelope();
    double low = Double.POSITIVE_INFINITY, high = -low;
    for (var v : List.of(face.a(), face.b(), face.c(), face.d())) {
      envelope.expandToInclude(v.x(), v.z());
      low = Math.min(low, v.y());
      high = Math.max(high, v.y());
    }
    var candidates = new ArrayList<Volume>((exterior ? outer : inner).query(envelope));
    candidates.sort(Comparator.comparingInt(Volume::order));
    var pieces = new ArrayList<List<V3>>();
    pieces.add(List.of(face.a(), face.b(), face.c(), face.d()));
    boolean changed = false;
    for (var volume : candidates) {
      if (volume.aperture && volume.owner.equals(apertureSource)) continue;
      if (volume.high < low - EPS
          || volume.low > high + EPS
          || Collections.disjoint(active, volume.patches)) continue;
      var next = new ArrayList<List<V3>>();
      for (var piece : pieces) {
        if (disjoint(piece, volume) || keepCoincident(piece, volume)) next.add(piece);
        else {
          changed = true;
          subtract(piece, volume.planes, next);
        }
      }
      pieces = next;
      if (pieces.isEmpty()) break;
    }
    if (!changed) return List.of(face);
    return triangles(pieces, face.color());
  }

  private static List<RoadMeshBuilder.Quad> triangles(List<List<V3>> pieces, int color) {
    var result = new ArrayList<RoadMeshBuilder.Quad>();
    for (var piece : pieces)
      for (int i = 2; i < piece.size(); i++) {
        var a = piece.getFirst();
        var b = piece.get(i - 1);
        var c = piece.get(i);
        if (cross(b.sub(a), c.sub(a)).length() > 1e-9)
          result.add(new RoadMeshBuilder.Quad(a, b, c, c, color));
      }
    return result;
  }

  /** Close the thickness exposed by an exit cut, without putting a slab across its opening. */
  @SuppressWarnings("unchecked")
  List<RoadMeshBuilder.Quad> portalLips() {
    if (apertures.isEmpty()) return List.of();
    var out = new ArrayList<RoadMeshBuilder.Quad>();
    var path = new RoadPath(road);
    for (var portal : apertures) {
      var face = portal.face;
      var envelope = new Envelope();
      for (var v : List.of(face.a(), face.b(), face.c(), face.d()))
        envelope.expandToInclude(v.x(), v.z());
      var pieces = new ArrayList<List<V3>>();
      var volumes = new ArrayList<Volume>(ownOuter.query(envelope));
      volumes.sort(Comparator.comparingInt(Volume::order));
      for (var volume : volumes) {
        List<V3> polygon = List.of(face.a(), face.b(), face.c(), face.d());
        for (var plane : volume.planes) {
          if (polygon.isEmpty()) break;
          polygon = half(polygon, plane, true);
        }
        if (polygon.size() >= 3) pieces.add(polygon);
      }
      var bores = new ArrayList<Volume>(ownInner.query(envelope));
      bores.sort(Comparator.comparingInt(Volume::order));
      for (var volume : bores) {
        var next = new ArrayList<List<V3>>();
        for (var polygon : pieces) {
          if (disjoint(polygon, volume)) next.add(polygon);
          else subtract(polygon, volume.planes, next);
        }
        pieces = next;
        if (pieces.isEmpty()) break;
      }
      // Respect other connected openings and explicit open-junction roofs too.
      for (var q : triangles(pieces, face.color())) {
        var point = q.a().lerp(q.c(), .5);
        var sample = path.closest(point);
        out.addAll(outside(q, sample, false, portal.source));
      }
    }
    return out;
  }

  private static boolean disjoint(List<V3> polygon, Volume volume) {
    for (var plane : volume.planes)
      if (polygon.stream().allMatch(p -> plane.distance(p) > EPS)) return true;
    return false;
  }

  private boolean keepCoincident(List<V3> polygon, Volume volume) {
    // An uncovered ramp must not erase a coincident main-tunnel ceiling. Real tunnels share
    // coincident faces with a stable UUID owner, so there is only one visible surface.
    if (!volume.aperture && module.id().compareTo(volume.owner) > 0) return false;
    for (var plane : volume.planes)
      if (!plane.cap && polygon.stream().allMatch(p -> Math.abs(plane.distance(p)) < EPS))
        return true;
    return false;
  }

  private static void subtract(List<V3> polygon, List<Plane> planes, List<List<V3>> result) {
    var inside = polygon;
    for (var plane : planes) {
      if (inside.isEmpty()) return;
      double min = Double.POSITIVE_INFINITY, max = -min;
      for (var point : inside) {
        double d = plane.distance(point);
        min = Math.min(min, d);
        max = Math.max(max, d);
      }
      if (max <= EPS) continue;
      if (min >= -EPS) {
        result.add(inside);
        return;
      }
      var outside = half(inside, plane, false);
      if (outside.size() >= 3) result.add(outside);
      inside = half(inside, plane, true);
    }
    // The remainder is inside the neighboring bore, so it is an internal shell face.
  }

  private static List<V3> half(List<V3> input, Plane plane, boolean inside) {
    var out = new ArrayList<V3>();
    for (int i = 0; i < input.size(); i++) {
      var a = input.get(i);
      var b = input.get((i + 1) % input.size());
      double da = plane.distance(a), db = plane.distance(b);
      boolean ia = inside ? da <= 0 : da >= 0, ib = inside ? db <= 0 : db >= 0;
      if (ia) out.add(a);
      if (ia != ib) out.add(a.lerp(b, da / (da - db)));
    }
    return out;
  }
}
