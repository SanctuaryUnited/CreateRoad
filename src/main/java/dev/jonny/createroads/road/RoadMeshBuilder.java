package dev.jonny.createroads.road;

import dev.jonny.createroads.math.V3;
import java.util.*;

/** Builds immutable colored ribbons. No world access, terrain edits, or frame-dependent work. */
public final class RoadMeshBuilder {
  public static final double SURFACE_OFFSET = 0.0625;
  public static final int SECTION_SIZE = 16;

  public record Quad(V3 a, V3 b, V3 c, V3 d, int color, int texture, double offset) {
    public Quad(V3 a, V3 b, V3 c, V3 d, int color) {
      this(a, b, c, d, color, 0, 0);
    }

    public Quad textured(int value) {
      return texture == value ? this : new Quad(a, b, c, d, color, value, offset);
    }

    public Quad raised(double value) {
      return offset == value ? this : new Quad(a, b, c, d, color, texture, value);
    }

    /** Area-weighted face normal, including triangles stored with c == d. */
    public V3 normal() {
      V3 ab = b.sub(a), ac = c.sub(a), ad = d.sub(a);
      V3 n =
          new V3(
              ab.y() * ac.z() - ab.z() * ac.y() + ac.y() * ad.z() - ac.z() * ad.y(),
              ab.z() * ac.x() - ab.x() * ac.z() + ac.z() * ad.x() - ac.x() * ad.z(),
              ab.x() * ac.y() - ab.y() * ac.x() + ac.x() * ad.y() - ac.y() * ad.x());
      return n.length() < 1e-9 ? new V3(0, 1, 0) : n.normalized();
    }
  }

  public record Section(int chunkX, int chunkZ, List<Quad> quads, V3 min, V3 max) {
    public double originX() {
      return (double) chunkX * SECTION_SIZE;
    }

    public double originZ() {
      return (double) chunkZ * SECTION_SIZE;
    }
  }

  public static V3 edge(RoadSpline.Sample s, double offset, double up) {
    return s.position()
        .add(s.right().mul(offset))
        .add(0, SURFACE_OFFSET + up + Math.tan(Math.toRadians(s.bank())) * offset, 0);
  }

  public static List<Section> build(RoadSpline road, double spacing) {
    return sections(quads(road, spacing));
  }

  public static List<Section> build(
      RoadSpline road, double spacing, List<JunctionMeshBuilder.Patch> patches) {
    if (patches.isEmpty()) return build(road, spacing);
    List<Quad> output = new ArrayList<>();
    // Fixed tessellation on connected roads keeps patch seams identical at every LOD.
    for (Quad quad : quads(road, Math.min(spacing, 0.5))) {
      if (Thread.currentThread().isInterrupted())
        throw new java.util.concurrent.CancellationException();
      output.addAll(JunctionMeshBuilder.trim(road, quad, patches));
    }
    return sections(output);
  }

  public static List<Section> surface(
      RoadSpline road, double spacing, List<JunctionMeshBuilder.Patch> patches) {
    var faces = raw(road, patches.isEmpty() ? spacing : Math.min(spacing, .5), false);
    return sections(trim(road, faces, patches));
  }

  public static List<Section> paintLayer(RoadSpline road, List<JunctionMeshBuilder.Patch> patches) {
    var faces = new ArrayList<>(BoundaryMeshBuilder.build(road));
    var painted = new ArrayList<>(trim(road, faces, patches));
    painted.addAll(
        dev.jonny.createroads.paint.ArtworkMesh.build(road, patches).stream()
            .map(q -> q.raised(.027))
            .toList());
    return sections(painted);
  }

  private static List<Quad> trim(
      RoadSpline road, List<Quad> faces, List<JunctionMeshBuilder.Patch> patches) {
    if (patches.isEmpty()) return faces;
    var out = new ArrayList<Quad>();
    for (var face : faces) out.addAll(JunctionMeshBuilder.trim(road, face, patches));
    return List.copyOf(out);
  }

  public static boolean sameSurface(RoadSpline a, RoadSpline b) {
    return a != null
        && b != null
        && a.points().equals(b.points())
        && a.settings().sameDimensions(b.settings())
        && a.settings().surface() == b.settings().surface()
        && a.paint().asphalt() == b.paint().asphalt()
        && a.paint().shoulder() == b.paint().shoulder()
        && a.paint().strength() == b.paint().strength()
        && a.paint().laneColors().equals(b.paint().laneColors())
        && a.paint().artwork().coats().equals(b.paint().artwork().coats())
        && a.paint().leftShoulder() == b.paint().leftShoulder()
        && a.paint().rightShoulder() == b.paint().rightShoulder();
  }

  public static List<Quad> quads(RoadSpline road, double spacing) {
    var out = new ArrayList<>(raw(road, spacing, false));
    out.addAll(BoundaryMeshBuilder.build(road));
    return List.copyOf(out);
  }

  public static List<Quad> markings(RoadSpline road, double spacing) {
    return BoundaryMeshBuilder.build(road);
  }

  private static List<Quad> raw(RoadSpline road, double spacing, boolean paintOnly) {
    List<Quad> buckets = new ArrayList<>();
    List<RoadSpline.Sample> samples = surfaceSamples(road, spacing);
    RoadSettings set = road.settings();
    double total = samples.getLast().distance();
    int asphalt = surfaceColor(set.surface());
    for (int i = 1; i < samples.size(); i++) {
      if (Thread.currentThread().isInterrupted())
        throw new java.util.concurrent.CancellationException();
      var a = samples.get(i - 1);
      var b = samples.get(i);
      double countA = set.laneCountAt(a.distance(), total),
          countB = set.laneCountAt(b.distance(), total);
      double lanesA = countA * set.laneWidth() / 2, lanesB = countB * set.laneWidth() / 2;
      double halfA = lanesA + set.shoulder(), halfB = lanesB + set.shoulder();
      if (!paintOnly) {
        if (road.paint().laneColors().isEmpty() && road.paint().artwork().coats().isEmpty())
          add(
              buckets,
              ribbon(
                  a,
                  b,
                  -lanesA,
                  lanesA,
                  -lanesB,
                  lanesB,
                  0,
                  road.paint().tint(asphalt, road.paint().asphalt())));
        else
          for (int lane = 0; lane < set.maxLanes(); lane++) {
            double la = set.laneBoundaryAt(lane, a.distance(), total),
                ra = set.laneBoundaryAt(lane + 1, a.distance(), total);
            double lb = set.laneBoundaryAt(lane, b.distance(), total),
                rb = set.laneBoundaryAt(lane + 1, b.distance(), total);
            if (ra - la > 1e-7 || rb - lb > 1e-7)
              add(
                  buckets,
                  ribbon(
                      a,
                      b,
                      la,
                      ra,
                      lb,
                      rb,
                      0,
                      road.paint()
                          .laneColor(lane, asphalt, (a.distance() + b.distance()) / (2 * total))));
          }
      }
      if (!paintOnly && set.shoulder() > 0) {
        if (road.paint().shoulderVisible(-1))
          add(
              buckets,
              ribbon(
                  a,
                  b,
                  -halfA,
                  -lanesA,
                  -halfB,
                  -lanesB,
                  0,
                  road.paint().shoulderColor(-1, 0xff55534f)));
        if (road.paint().shoulderVisible(1))
          add(
              buckets,
              ribbon(
                  a,
                  b,
                  lanesA,
                  halfA,
                  lanesB,
                  halfB,
                  0,
                  road.paint().shoulderColor(1, 0xff55534f)));
      }
      // Thin side walls make elevated overlays legible without building supporting blocks.
      if (!paintOnly)
        for (int sign : new int[] {-1, 1})
          add(
              buckets,
              new Quad(
                  edge(a, sign * halfA, 0),
                  sign < 0 ? edge(a, sign * halfA, -0.18) : edge(b, sign * halfB, 0),
                  edge(b, sign * halfB, -0.18),
                  sign < 0 ? edge(b, sign * halfB, 0) : edge(a, sign * halfA, -0.18),
                  0xff24262a));
    }
    return buckets.stream().map(q -> q.textured(materialTexture(set.surface()))).toList();
  }

  public static List<RoadSpline.Sample> surfaceSamples(RoadSpline road, double spacing) {
    var samples = road.samples(spacing);
    if (road.paint().artwork().coats().isEmpty()) return samples;
    var path = new RoadPath(road);
    var cuts = new TreeMap<Double, RoadSpline.Sample>();
    for (var sample : samples) cuts.put(sample.distance(), sample);
    for (var coat : road.paint().artwork().coats())
      for (double at : new double[] {coat.from(), coat.to()}) {
        double distance = at * path.length;
        cuts.put(distance, path.at(distance));
      }
    return List.copyOf(cuts.values());
  }

  /** Top faces for crisp junction material partitions; no markings or duplicate base deck. */
  public static List<Quad> materialFaces(RoadSpline road) {
    return raw(road, .5, false).stream().filter(q -> q.normal().y() > .05).toList();
  }

  public static final int MAX_SECTION_QUADS = 512;

  public static List<Section> sections(List<Quad> source) {
    Map<Long, List<Quad>> buckets = new LinkedHashMap<>();
    for (Quad q : source) {
      int x = (int) Math.floor((q.a.x() + q.b.x() + q.c.x() + q.d.x()) / 64);
      int z = (int) Math.floor((q.a.z() + q.b.z() + q.c.z() + q.d.z()) / 64);
      buckets.computeIfAbsent(((long) x << 32) | (z & 0xffffffffL), k -> new ArrayList<>()).add(q);
    }
    List<Section> output = new ArrayList<>();
    buckets.forEach(
        (key, quads) -> {
          for (int from = 0; from < quads.size(); from += MAX_SECTION_QUADS) {
            var slice = quads.subList(from, Math.min(from + MAX_SECTION_QUADS, quads.size()));
            double ax = Double.POSITIVE_INFINITY, ay = ax, az = ax, bx = -ax, by = -ax, bz = -ax;
            for (var q : slice)
              for (var v : List.of(q.a, q.b, q.c, q.d)) {
                ax = Math.min(ax, v.x());
                ay = Math.min(ay, v.y());
                az = Math.min(az, v.z());
                bx = Math.max(bx, v.x());
                by = Math.max(by, v.y());
                bz = Math.max(bz, v.z());
              }
            output.add(
                new Section(
                    (int) (key >> 32),
                    (int) (long) key,
                    List.copyOf(slice),
                    new V3(ax, ay, az),
                    new V3(bx, by, bz)));
          }
        });
    return List.copyOf(output);
  }

  private static Quad ribbon(
      RoadSpline.Sample a, RoadSpline.Sample b, double lo, double hi, double up, int color) {
    return ribbon(a, b, lo, hi, lo, hi, up, color);
  }

  private static Quad ribbon(
      RoadSpline.Sample a,
      RoadSpline.Sample b,
      double loA,
      double hiA,
      double loB,
      double hiB,
      double up,
      int color) {
    return new Quad(edge(a, loA, up), edge(b, loB, up), edge(b, hiB, up), edge(a, hiA, up), color);
  }

  private static void add(List<Quad> list, Quad quad) {
    list.add(quad);
  }

  public static int grain(int color, V3 position) {
    long hash =
        (long) Math.floor(position.x() * 2) * 73428767L
            ^ (long) Math.floor(position.z() * 2) * 912931L;
    int delta = (int) (Math.floorMod(hash, 7)) - 3, out = 0xff000000;
    for (int shift : new int[] {0, 8, 16})
      out |= Math.clamp(((color >>> shift) & 255) + delta, 0, 255) << shift;
    return out;
  }

  public static int materialTexture(RoadSettings.Surface surface) {
    return surface.asphalt()
        ? 1
        : surface == RoadSettings.Surface.CONCRETE ? 2 : 3;
  }

  public static int surfaceColor(RoadSettings.Surface surface) {
    return switch (surface) {
      case ASPHALT, RACETRACK_ASPHALT -> 0xff000000 | net.minecraft.world.item.DyeColor.GRAY.getTextureDiffuseColor();
      case CONCRETE ->
          0xff000000 | net.minecraft.world.item.DyeColor.LIGHT_GRAY.getTextureDiffuseColor();
      case DIRT, RACETRACK_DIRT -> 0xff806044;
    };
  }
}
