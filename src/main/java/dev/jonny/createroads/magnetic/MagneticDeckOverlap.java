package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadMeshBuilder;
import dev.jonny.createroads.road.RoadMeshBuilder.Quad;
import dev.jonny.createroads.road.RoadMeshBuilder.Section;
import java.util.*;
import java.util.function.Function;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

/** Gives the magnetic deck the shared footprint at grade, without cutting stacked roads. */
public final class MagneticDeckOverlap {
  public static final double DECK_THICKNESS = MagneticDeckMesh.THICKNESS;
  private static final double ABOVE = .08;
  private static final double BELOW = DECK_THICKNESS + .025;
  private static final double EPS = 1e-8;
  private static final V3 UP = new V3(0, 1, 0);
  public static final MagneticDeckOverlap EMPTY = new MagneticDeckOverlap(List.of(), track -> List.of());

  private record Plane(V3 origin, V3 inward) {
    double distance(V3 point) { return point.sub(origin).dot(inward); }
  }

  private record Cut(AABB bounds, List<Plane> planes) {}
  record RailOpening(double center, double radius) {
    boolean contains(double station) { return Math.abs(station - center) < radius; }
  }
  private final Map<Long, List<Cut>> chunks;

  public MagneticDeckOverlap(Collection<MagneticTrack> tracks,
      Function<MagneticTrack, List<MagneticJunctions.Exit>> exits) {
    this(tracks,exits,track -> MagneticApproach.NONE);
  }

  public MagneticDeckOverlap(Collection<MagneticTrack> tracks,
      Function<MagneticTrack, List<MagneticJunctions.Exit>> exits,
      Function<MagneticTrack, MagneticApproach> approaches) {
    var buckets = new HashMap<Long, List<Cut>>();
    for (var track : tracks) {
      var frames = deckFrames(track, exits.apply(track),approaches.apply(track));
      for (int i = 1; i < frames.size(); i++) {
        var a = frames.get(i - 1);
        var b = frames.get(i);
        double halfA = track.widthAt(a.distance()) / 2, halfB = track.widthAt(b.distance()) / 2;
        var p = a.point(-halfA, 0);
        var q = b.point(-halfB, 0);
        var r = b.point(halfB, 0);
        var s = a.point(halfA, 0);
        add(buckets, p, q, r);
        add(buckets, p, r, s);
      }
    }
    buckets.replaceAll((chunk, cuts) -> List.copyOf(cuts));
    chunks = Map.copyOf(buckets);
  }

  /** Use the same cross sections for cutting the ordinary deck and drawing the magnetic deck. */
  public static List<Frame> deckFrames(MagneticTrack track, List<MagneticJunctions.Exit> exits) {
    return deckFrames(track,exits,MagneticApproach.NONE);
  }

  static List<Frame> deckFrames(MagneticTrack track, List<MagneticJunctions.Exit> exits,
      MagneticApproach approach) {
    var stations = new TreeSet<Double>();
    for (var frame : track.frames) stations.add(frame.distance());
    var boost = track.style.boost();
    if (boost != null) {
      stations.add(boost.from() * track.length);
      stations.add(boost.to() * track.length);
    }
    for (var opening : railOpenings(track, exits)) {
      stations.add(Math.max(0, opening.center() - opening.radius()));
      stations.add(Math.min(track.length, opening.center() + opening.radius()));
    }
    for (double d = 1; d < track.length; d++) stations.add(d);
    if (track.style.dividers())
      for (var marking : List.of(track.style.medianMarking(),track.style.dividerMarking())) {
        if (!marking.dashed(0) && !marking.dashed(1)) continue;
        for (double d = 0; d < track.length; d += marking.cycle()) {
          addStation(stations,track,d);
          addStation(stations,track,d+marking.dash());
        }
      }
    if (boost != null || track.style.legacyBoost()) {
      for (double d = 0; d < track.length; d += 1.5) {
        addStation(stations,track,d+.18);
        addStation(stations,track,d+.49);
      }
      if (boost == null)
        for (double d = 0; d < track.length; d += 12) {
          addStation(stations,track,d+6);
          addStation(stations,track,d+8);
        }
    }
    for (double d : new double[] {0,1.13,1.40,1.70,1.97,2}) {
      if (!track.startMagnetic()) addStation(stations,track,approach.startClearance()+d);
      if (!track.endMagnetic()) addStation(stations,track,track.length-approach.endClearance()-d);
    }
    if (track.style.endLanes() != track.style.lanes()) {
      double length = Math.min(track.length,track.style.taper());
      int parts = Math.max(4, Math.abs(track.style.endLanes()-track.style.lanes()) * 4);
      for (int i=0;i<parts;i++) addStation(stations,track,track.length-length+length*i/parts);
    }
    return stations.stream().map(track::at).toList();
  }

  /** Measure a connected, same-grade overlap without treating a later crossing as part of the join. */
  static double clearance(MagneticTrack track, boolean start, List<dev.jonny.createroads.road.RoadSpline> roads) {
    if (roads.isEmpty()) return 0;
    var buckets = new HashMap<Long,List<Cut>>();
    for (var road : roads)
      for (var q : RoadMeshBuilder.materialFaces(road)) {
        add(buckets,q.a(),q.b(),q.c(),BELOW,BELOW);
        if (!q.c().equals(q.d())) add(buckets,q.a(),q.c(),q.d(),BELOW,BELOW);
      }
    double lastOverlap = 0;
    final double step = .25;
    for (double from = 0; from < track.length; from += step) {
      double to = Math.min(track.length,from+step);
      var a = MagneticDeckMesh.section(track,start ? from : track.length-from);
      var b = MagneticDeckMesh.section(track,start ? to : track.length-to);
      var points = List.of(a.at(-a.halfWidth(),0),b.at(-b.halfWidth(),0),
          b.at(b.halfWidth(),0),a.at(a.halfWidth(),0));
      var box = bounds(points);
      var candidates = new LinkedHashSet<Cut>();
      for (int x = chunk(box.minX); x <= chunk(box.maxX); x++)
        for (int z = chunk(box.minZ); z <= chunk(box.maxZ); z++)
          candidates.addAll(buckets.getOrDefault(ChunkPos.asLong(x,z),List.of()));
      if (candidates.stream().anyMatch(cut -> overlaps(cut.bounds,box) &&
          (subtract(points.subList(0,3),cut,0,new ArrayList<>()) ||
           subtract(List.of(points.get(0),points.get(2),points.get(3)),cut,0,new ArrayList<>())))) {
        lastOverlap = to;
      } else if (to - lastOverlap >= .5) break;
    }
    return lastOverlap == 0 ? 0 : Math.min(track.length,lastOverlap + .25);
  }

  private static void addStation(Set<Double> stations, MagneticTrack track,double at) {
    if (at > 1e-7 && at < track.length - 1e-7) stations.add(at);
  }

  static List<RailOpening> railOpenings(MagneticTrack track, List<MagneticJunctions.Exit> exits) {
    var openings = new ArrayList<RailOpening>();
    for (var exit : exits) {
      if (MagneticJunctions.directContinuation(track, exit, exits)) continue;
      double radius = railOpening(track, exit);
      if (radius > 0) openings.add(new RailOpening(exit.station(), radius));
    }
    return openings;
  }

  public static double railOpening(MagneticTrack track, MagneticJunctions.Exit exit) {
    var a = track.at(exit.station());
    var b = exit.track().at(exit.entry());
    var source = exit.station() < .05 ? MagneticJunctions.outward(track, exit.station(), 1)
        : exit.station() > track.length - .05 ? MagneticJunctions.outward(track, exit.station(), -1)
        : a.forward();
    var branch = MagneticJunctions.outward(exit.track(), exit.entry(), exit.direction());
    return Math.abs(source.dot(branch)) > .955 && a.up().dot(b.up()) > .98
        ? 0 : Math.max(2, Math.min(6, exit.track().widthAt(exit.entry()) * .63));
  }

  private static void add(Map<Long, List<Cut>> buckets, V3 a, V3 b, V3 c) {
    add(buckets,a,b,c,ABOVE,ABOVE);
  }

  private static void add(Map<Long, List<Cut>> buckets, V3 a, V3 b, V3 c, double above, double below) {
    var normal = MagneticTrack.cross(b.sub(a), c.sub(a));
    if (normal.y() <= EPS || normal.y() < normal.length() * .5) return;
    normal = normal.mul(1 / normal.y());
    var bounds = bounds(List.of(a, b, c));
    var cut = new Cut(new AABB(bounds.minX, bounds.minY - below, bounds.minZ,
        bounds.maxX, bounds.maxY + above, bounds.maxZ), List.of(
        edge(a, b), edge(b, c), edge(c, a),
        new Plane(a.sub(UP.mul(below)), normal),
        new Plane(a.add(UP.mul(above)), normal.mul(-1))));
    for (int x = chunk(bounds.minX); x <= chunk(bounds.maxX); x++)
      for (int z = chunk(bounds.minZ); z <= chunk(bounds.maxZ); z++)
        buckets.computeIfAbsent(ChunkPos.asLong(x, z), key -> new ArrayList<>()).add(cut);
  }

  private static Plane edge(V3 a, V3 b) {
    var d = b.sub(a);
    return new Plane(a, new V3(d.z(), 0, -d.x()).normalized());
  }

  private static int chunk(double coordinate) {
    return (int) Math.floor(coordinate / RoadMeshBuilder.SECTION_SIZE);
  }

  private List<Cut> nearby(AABB bounds) {
    if (chunks.isEmpty()) return List.of();
    int minX = chunk(bounds.minX), maxX = chunk(bounds.maxX);
    int minZ = chunk(bounds.minZ), maxZ = chunk(bounds.maxZ);
    if (minX == maxX && minZ == maxZ) return chunks.getOrDefault(ChunkPos.asLong(minX, minZ), List.of());
    var found = new LinkedHashSet<Cut>();
    for (int x = minX; x <= maxX; x++)
      for (int z = minZ; z <= maxZ; z++)
        found.addAll(chunks.getOrDefault(ChunkPos.asLong(x, z), List.of()));
    return List.copyOf(found);
  }

  public List<List<Section>> clipLevels(List<List<Section>> levels) {
    if (chunks.isEmpty()) return levels;
    return levels.stream().map(this::clipSections).toList();
  }

  public List<Section> clipSections(List<Section> sections) {
    if (chunks.isEmpty()) return sections;
    var result = new ArrayList<Section>();
    for (var section : sections) {
      var box = bounds(List.of(section.min(), section.max()));
      if (nearby(box).isEmpty()) {
        result.add(section);
        continue;
      }
      var faces = new ArrayList<Quad>();
      for (var quad : section.quads()) {
        if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
        faces.addAll(clip(quad));
      }
      if (faces.equals(section.quads())) result.add(section);
      else result.addAll(RoadMeshBuilder.sections(faces));
    }
    return List.copyOf(result);
  }

  private List<Quad> clip(Quad face) {
    var box = bounds(List.of(face.a(), face.b(), face.c(), face.d()));
    if (face.offset() != 0) box = box.move(0, -face.offset(), 0);
    var candidates = nearby(box);
    if (candidates.isEmpty()) return List.of(face);
    var parts = new ArrayList<List<V3>>();
    parts.add(List.of(face.a(), face.b(), face.c()));
    if (!face.c().equals(face.d())) parts.add(List.of(face.a(), face.c(), face.d()));
    boolean changed = false;
    for (var cut : candidates) {
      if (!overlaps(cut.bounds, box)) continue;
      var remaining = new ArrayList<List<V3>>();
      for (var part : parts) changed |= subtract(part, cut, face.offset(), remaining);
      parts = remaining;
      if (parts.isEmpty()) break;
    }
    if (!changed) return List.of(face);
    var result = new ArrayList<Quad>();
    for (var part : parts)
      for (int i = 1; i + 1 < part.size(); i++) {
        var a = part.getFirst();
        var b = part.get(i);
        var c = part.get(i + 1);
        if (MagneticTrack.cross(b.sub(a), c.sub(a)).length() > EPS)
          result.add(new Quad(a, b, c, c, face.color(), face.texture(), face.offset()));
      }
    return result;
  }

  private static boolean subtract(List<V3> polygon, Cut cut, double lift, List<List<V3>> output) {
    var inside = polygon;
    var outside = new ArrayList<List<V3>>();
    for (var plane : cut.planes) {
      var next = new ArrayList<V3>();
      var remainder = new ArrayList<V3>();
      V3 a = inside.getLast();
      double da = plane.distance(a.add(0, -lift, 0));
      for (var b : inside) {
        double db = plane.distance(b.add(0, -lift, 0));
        if ((da < -EPS) != (db < -EPS)) {
          var crossing = a.lerp(b, Math.clamp(da / (da - db), 0, 1));
          next.add(crossing);
          remainder.add(crossing);
        }
        (db < -EPS ? remainder : next).add(b);
        a = b;
        da = db;
      }
      if (next.size() < 3 || !hasArea(next)) {
        output.add(polygon);
        return false;
      }
      if (remainder.size() >= 3 && hasArea(remainder)) outside.add(remainder);
      inside = next;
    }
    output.addAll(outside);
    return true;
  }

  private static boolean hasArea(List<V3> polygon) {
    var origin = polygon.getFirst();
    for (int i = 1; i + 1 < polygon.size(); i++)
      if (MagneticTrack.cross(polygon.get(i).sub(origin), polygon.get(i + 1).sub(origin)).length() > EPS)
        return true;
    return false;
  }

  private static boolean overlaps(AABB a, AABB b) {
    return a.maxX >= b.minX && a.minX <= b.maxX && a.maxY >= b.minY && a.minY <= b.maxY
        && a.maxZ >= b.minZ && a.minZ <= b.maxZ;
  }

  private static AABB bounds(List<V3> points) {
    double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
    double maxX = -minX, maxY = maxX, maxZ = maxX;
    for (var p : points) {
      minX = Math.min(minX, p.x());
      minY = Math.min(minY, p.y());
      minZ = Math.min(minZ, p.z());
      maxX = Math.max(maxX, p.x());
      maxY = Math.max(maxY, p.y());
      maxZ = Math.max(maxZ, p.z());
    }
    return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
  }
}
