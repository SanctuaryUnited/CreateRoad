package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.MagneticDecor;
import dev.jonny.createroads.module.RoadModule;
import java.util.*;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.geom.prep.PreparedGeometry;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;
import org.locationtech.jts.operation.buffer.VariableBuffer;
import org.locationtech.jts.operation.overlayng.OverlayNGRobust;
import org.locationtech.jts.operation.overlayng.OverlayNG;
import org.locationtech.jts.triangulate.polygon.ConstrainedDelaunayTriangulator;

/** A single draped deck at a shared anchor, in the plane of that anchor's magnetic surface. */
public final class MagneticJunctionDeck {
  public record Triangle(V3 a, V3 b, V3 c) {}
  public record Edge(V3 a, V3 b) {}
  private record Mouth(Coordinate left, Coordinate right, double cut, V3 normal, double shoulder) {}
  private record Sample(Coordinate a, Coordinate b, Coordinate c) {
    double height(Coordinate p) {
      double area = cross(a, b, c);
      double u = cross(p, b, c) / area;
      double v = cross(a, p, c) / area;
      double w = 1 - u - v;
      return Math.min(u, Math.min(v, w)) >= -1e-6 ? u * a.getZ() + v * b.getZ() + w * c.getZ() : Double.NaN;
    }
  }

  private static final GeometryFactory GEOMETRY = new GeometryFactory();
  private final V3 origin, along, across;
  public final V3 up;
  public final UUID owner;
  public final List<Triangle> triangles;
  public final List<Triangle> shoulders;
  public final List<Edge> edges;
  final List<Triangle> innerLeds, outerLeds;
  private final Map<UUID, Mouth> mouths;
  private final List<Sample> samples;
  private final PreparedGeometry footprint;

  private MagneticJunctionDeck(V3 origin, V3 along, V3 across, V3 up, UUID owner,
      Map<UUID, Mouth> mouths, List<Sample> samples, Geometry outline) {
    this.origin = origin;
    this.along = along;
    this.across = across;
    this.up = up;
    this.owner = owner;
    this.mouths = Map.copyOf(mouths);
    this.samples = List.copyOf(samples);
    footprint = PreparedGeometryFactory.prepare(outline);
    var perimeter = outline.getBoundary();
    var boundary = new ArrayList<Edge>();
    var bands = new ArrayList<Geometry>();
    var exteriorSegments = new ArrayList<Geometry>();
    boolean hasShoulders = mouths.values().stream().anyMatch(mouth -> mouth.shoulder > 0);
    for (int i = 0; i < perimeter.getNumGeometries(); i++) {
      var ring = perimeter.getGeometryN(i).getCoordinates();
      for (int j = 1; j < ring.length; j++) {
        var a = ring[j - 1];
        var b = ring[j];
        boolean opening = mouths.values().stream().anyMatch(mouth ->
            onEdge(a, mouth.left, mouth.right) && onEdge(b, mouth.left, mouth.right));
        if (!opening) {
          boolean outer = isShell(perimeter.getGeometryN(i),outline);
          boolean clockwise = !org.locationtech.jts.algorithm.Orientation.isCCW(ring);
          boolean reverse = outer ? !clockwise : clockwise;
          boundary.add(reverse ? new Edge(lift(b),lift(a)) : new Edge(lift(a),lift(b)));
          if (a.distance(b) > 1e-7) {
            var line = GEOMETRY.createLineString(new Coordinate[]{a,b});
            exteriorSegments.add(line);
            if (hasShoulders) {
              double first = shoulderAt(a), second = shoulderAt(b);
              if (Math.max(first,second) > 1e-5) bands.add(VariableBuffer.buffer(line,new double[]{first,second}));
            }
          }
        }
      }
    }
    edges = List.copyOf(boundary);
    var band = bands.isEmpty() ? GEOMETRY.createPolygon() : OverlayNGRobust.overlay(outline,
        OverlayNGRobust.union(bands,GEOMETRY),OverlayNG.INTERSECTION);
    var driving = band.isEmpty() ? outline : OverlayNGRobust.overlay(outline,band,OverlayNG.DIFFERENCE);
    shoulders = triangulate(band);
    triangles = triangulate(driving);
    if (exteriorSegments.isEmpty()) outerLeds = List.of();
    else {
      var exterior = OverlayNGRobust.union(exteriorSegments,GEOMETRY);
      var outerBand = OverlayNGRobust.overlay(exterior.buffer(.15,4),exterior.buffer(.065,4),OverlayNG.DIFFERENCE);
      outerLeds = triangulate(OverlayNGRobust.overlay(outline,outerBand,OverlayNG.INTERSECTION));
    }
    innerLeds = band.isEmpty() || driving.isEmpty() ? List.of()
        : triangulate(OverlayNGRobust.overlay(band,driving.getBoundary().buffer(.085,4),OverlayNG.INTERSECTION));
  }

  private List<Triangle> triangulate(Geometry area) {
    if (area.isEmpty()) return List.of();
    var polygons = org.locationtech.jts.geom.util.PolygonExtracter.getPolygons(area);
    if (polygons.isEmpty()) return List.of();
    var tessellation = ConstrainedDelaunayTriangulator.triangulate(GEOMETRY.buildGeometry(polygons));
    var top = new ArrayList<Triangle>();
    for (int i = 0; i < tessellation.getNumGeometries(); i++) {
      var triangle = tessellation.getGeometryN(i).getCoordinates();
      var a = lift(triangle[0]);
      var b = lift(triangle[1]);
      var c = lift(triangle[2]);
      if (MagneticTrack.cross(b.sub(a),c.sub(a)).dot(up) > 0) top.add(new Triangle(a,b,c));
      else top.add(new Triangle(a,c,b));
    }
    return List.copyOf(top);
  }

  private double shoulderAt(Coordinate point) {
    double weighted = 0, total = 0;
    for (var mouth : mouths.values()) {
      double distance = Math.min(point.distance(mouth.left),point.distance(mouth.right));
      double width = mouth.shoulder > 0 ? mouth.shoulder + .33 : 0;
      if (distance < 1e-6) return width;
      double weight = 1 / (distance * distance);
      weighted += weight * width;
      total += weight;
    }
    return weighted / total;
  }

  private static boolean isShell(Geometry ring, Geometry outline) {
    for (int i=0;i<outline.getNumGeometries();i++)
      if (outline.getGeometryN(i) instanceof Polygon polygon && polygon.getExteriorRing().equalsExact(ring))
        return true;
    return false;
  }

  public V3 underside(V3 surface) {
    var local = flat(surface,origin,along,across,up);
    V3 normal = up;
    double closest = Double.POSITIVE_INFINITY;
    for (var mouth : mouths.values()) {
      double distance = new LineSegment(mouth.left,mouth.right).distance(local);
      if (distance < closest) {
        closest = distance;
        normal = mouth.normal;
      }
    }
    double blend = Math.clamp(closest / 1.1,0,1);
    return surface.sub(normal.lerp(up,blend).normalized().mul(MagneticDeckMesh.THICKNESS));
  }

  static MagneticJunctionDeck build(MagneticJunctions.Hub hub) {
    var reference = hub.arms().stream().filter(arm -> arm.atStart() ? arm.track().startMagnetic()
        : arm.track().endMagnetic()).findFirst().orElse(hub.arms().getFirst());
    var center = reference.track().at(reference.station());
    V3 origin = center.position(), along = center.forward(), across = center.right(), up = center.up();
    var mouths = new LinkedHashMap<UUID, Mouth>();
    var strips = new ArrayList<Geometry>();
    var samples = new ArrayList<Sample>();
    var continuation = new ArrayList<Geometry>();

    for (var arm : hub.arms()) {
      var track = arm.track();
      double half = track.widthAt(arm.station()) / 2;
      var first = track.at(arm.station());
      if (first.up().dot(up) < .92 || first.position().distance(origin) > .025) return null;
      // Arms leaving the same way can still occupy the same strip beyond the flat hub.
      // Drape their shared shoulder until the mouths have physically separated.
      V3 outgoing = MagneticJunctions.outward(track,arm.station(),arm.atStart() ? 1 : -1);
      boolean convergingMouths = hub.arms().stream().anyMatch(other -> other != arm
          && outgoing.dot(MagneticJunctions.outward(other.track(),other.station(),other.atStart() ? 1 : -1)) > .65);
      double reach = convergingMouths
          ? Math.min(Math.min(10.5,track.widthAt(arm.station())*2.05),track.length*.48)
          : Math.min(Math.min(5.5,track.widthAt(arm.station())*1.05),track.length*.38);
      double minimumNormal = convergingMouths ? .40 : .82;
      double maximumHeight = convergingMouths ? 6.5 : .65;
      double cut = 0;
      Coordinate left = flat(first.point(-half, 0), origin, along, across, up);
      Coordinate right = flat(first.point(half, 0), origin, along, across, up);
      int count = Math.max(2, (int) Math.ceil(reach / .20));
      for (int i = 1; i <= count; i++) {
        double distance = reach * i / count;
        Frame frame = track.at(arm.away(distance));
        double localHalf = track.widthAt(frame.distance()) / 2;
        var nextLeft = flat(frame.point(-localHalf, 0), origin, along, across, up);
        var nextRight = flat(frame.point(localHalf, 0), origin, along, across, up);
        if (frame.up().dot(up) < minimumNormal
            || Math.max(Math.abs(nextLeft.getZ()), Math.abs(nextRight.getZ())) > maximumHeight)
          break;
        add(strips, samples, left, nextLeft, nextRight);
        add(strips, samples, left, nextRight, right);
        left = nextLeft;
        right = nextRight;
        cut = distance;
      }
      if (cut == 0) return null;
      var mouth = track.at(arm.away(cut));
      mouths.put(track.id, new Mouth(left, right, mouth.distance(),mouth.up(),track.style.shoulder()));
      // The next stretch belongs exclusively to the outgoing arm. Include its true deck
      // stations so the rounded hub cannot intrude into the exposed driving surface.
      double outside = Math.min(reach + 1.25, track.length);
      var stations = new TreeSet<Double>();
      stations.add(outside);
      for (var frame : MagneticDeckOverlap.deckFrames(track,List.of())) {
        double distance = Math.abs(frame.distance() - arm.station());
        if (distance > cut && distance < outside) stations.add(distance);
      }
      for (double distance : stations) {
        var frame = track.at(arm.away(distance));
        double w = track.widthAt(frame.distance()) * .5;
        var a = flat(frame.point(-w,0), origin, along, across, up);
        var b = flat(frame.point(w,0), origin, along, across, up);
        add(continuation, null, left,a,b);
        add(continuation, null, left,b,right);
        left = a;
        right = b;
      }
    }

    try {
      var outline = OverlayNGRobust.union(strips, GEOMETRY);
      if (outline.isEmpty() || outline.getDimension() != 2) return null;
      var rounded = roundInside(outline, mouths.values());
      if (!continuation.isEmpty())
        rounded = OverlayNGRobust.overlay(rounded, OverlayNGRobust.union(continuation,GEOMETRY), OverlayNG.DIFFERENCE);
      if (rounded.isEmpty() || rounded.getDimension() != 2) return null;
      var owner = hub.arms().stream().map(arm -> arm.track().id).min(UUID::compareTo).orElseThrow();
      return new MagneticJunctionDeck(origin, along, across, up, owner, mouths, samples, rounded);
    } catch (TopologyException invalid) {
      return null;
    }
  }

  private static Geometry roundInside(Geometry outline, Collection<Mouth> mouths) {
    double radius = .65;
    Geometry closing = outline.buffer(radius, 12).buffer(-radius, 12);
    Geometry added = OverlayNGRobust.overlay(closing, outline, OverlayNG.DIFFERENCE);
    for (var mouth : mouths) {
      var seam = GEOMETRY.createLineString(new Coordinate[] {mouth.left, mouth.right});
      added = OverlayNGRobust.overlay(added, seam.buffer(.12), OverlayNG.DIFFERENCE);
    }
    return OverlayNGRobust.overlay(outline, added, OverlayNG.UNION);
  }

  public boolean joins(MagneticTrack track) {
    return mouths.containsKey(track.id);
  }

  double textureU(V3 point) { return point.sub(origin).dot(across); }

  double textureV(V3 point) { return point.sub(origin).dot(along); }

  MagneticTrack nearestArm(MagneticTrack track, List<MagneticJunctions.Exit> exits,V3 point) {
    return java.util.stream.Stream.concat(java.util.stream.Stream.of(track),
        exits.stream().map(MagneticJunctions.Exit::track).filter(this::joins))
        .min(Comparator.comparingDouble(arm -> arm.at(cut(arm)).position().distance(point))).orElse(track);
  }

  int edgeTint(MagneticTrack track,List<MagneticJunctions.Exit> exits,V3 point,boolean outer) {
    var arm = nearestArm(track,exits,point);
    var colors = arm.style.colors();
    return MagneticTrack.Colors.tint(outer && arm.style.shoulder() > 0 ? colors.shoulderEdge() : colors.edge(),
        MagneticDeckMesh.CYAN);
  }

  private record DecorPort(V3 position, V3 outward, V3 normal, List<RoadModule> layers) {}

  List<MagneticDecor.Part> decorations(MagneticTrack ownerTrack, List<MagneticJunctions.Exit> exits) {
    var arms = new LinkedHashSet<MagneticTrack>();
    arms.add(ownerTrack);
    for (var exit : exits) if (joins(exit.track())) arms.add(exit.track());
    if (arms.stream().allMatch(arm -> arm.style.decorations().isEmpty())) return List.of();
    var ports = new ArrayList<DecorPort>();
    for (var arm : arms) {
      double cut = cut(arm);
      var section = arm.at(cut);
      for (int side : new int[]{-1,1}) {
        var layers = MagneticDecor.edgeSelection(arm.style.decorations(),cut/arm.length,side).stream()
            .filter(layer -> !layer.type().equals("magnetic_truss")).toList();
        ports.add(new DecorPort(section.point(side * arm.widthAt(cut) * .5,0),
            section.right().mul(side),section.up(),layers));
      }
    }
    var normals = new HashMap<V3,V3>();
    for (var edge : edges) {
      var outward = MagneticTrack.cross(up,edge.b.sub(edge.a)).normalized();
      normals.merge(edge.a,outward,V3::add);
      normals.merge(edge.b,outward,V3::add);
    }
    var pieces = new ArrayList<MagneticDecor.Part>();
    var distanceToFixture = new HashMap<RoadModule,Double>();
    record Cap(Frame frame,RoadModule layer,boolean last) {}
    var endCaps = new HashMap<V3,Cap>();
    V3 last = null;
    for (var edge : edges) {
      double length = edge.a.distance(edge.b);
      if (length < 1e-7) continue;
      if (!edge.a.equals(last)) distanceToFixture.clear();
      last = edge.b;
      var mid = edge.a.lerp(edge.b,.5);
      var nearest = ports.stream().min(Comparator.comparingDouble(port -> port.position.distance(mid))).orElseThrow();
      if (nearest.layers.isEmpty()) continue;
      var a = decorFrame(edge.a,normals.get(edge.a),ports);
      var b = decorFrame(edge.b,normals.get(edge.b),ports);
      for (var layer : nearest.layers) {
        if (layer.type().equals("barrier")) {
          pieces.addAll(MagneticDecor.perimeter(layer,a,b,false));
          for (var cap : List.of(new Cap(a,layer,false),new Cap(b,layer,true))) {
            var position = cap.frame.position();
            if (ports.stream().anyMatch(port -> port.position.distance(position) < 1e-5
                && port.layers.stream().anyMatch(joined -> joined.type().equals("barrier")))) continue;
            if (endCaps.putIfAbsent(position,cap) != null) endCaps.remove(position);
          }
          continue;
        }
        double next = distanceToFixture.getOrDefault(layer,layer.spacing()*.5);
        var start = a;
        for (double at = next; at < length; at += layer.spacing()) {
          var fixture = decorFrame(edge.a.lerp(edge.b,at/length),
              a.right().lerp(b.right(),at/length),ports);
          pieces.addAll(MagneticDecor.perimeter(layer,start,fixture,false));
          pieces.addAll(MagneticDecor.perimeter(layer,fixture,fixture,true));
          start = fixture;
        }
        pieces.addAll(MagneticDecor.perimeter(layer,start,b,false));
        double remaining = next - length;
        if (remaining < 0) remaining = (remaining % layer.spacing() + layer.spacing()) % layer.spacing();
        distanceToFixture.put(layer,remaining);
      }
    }
    for (var cap : endCaps.values())
      pieces.add(MagneticDecor.perimeterBarrierCap(cap.layer,cap.frame,cap.last));
    return pieces;
  }

  private Frame decorFrame(V3 point, V3 outward, List<DecorPort> ports) {
    V3 normal = up;
    for (var port : ports) {
      if (point.distance(port.position) > 1e-5) continue;
      outward = port.outward;
      normal = port.normal;
      break;
    }
    var right = outward.sub(normal.mul(outward.dot(normal))).normalized();
    if (right.length() < .5) right = across;
    return new Frame(point,MagneticTrack.cross(right,normal),right,normal,0);
  }

  public double cut(MagneticTrack track) {
    return mouths.get(track.id).cut;
  }

  public boolean covers(V3 point, V3 normal) {
    if (normal.dot(up) < .88) return false;
    var local = flat(point, origin, along, across, up);
    return footprint.covers(GEOMETRY.createPoint(local)) && Math.abs(local.getZ() - height(local)) < .12;
  }

  private V3 lift(Coordinate p) {
    return origin.add(along.mul(p.x)).add(across.mul(p.y)).add(up.mul(height(p)));
  }

  private double height(Coordinate p) {
    double height = 0;
    int count = 0;
    for (var mouth : mouths.values()) {
      if (!onEdge(p, mouth.left, mouth.right)) continue;
      double length = mouth.left.distance(mouth.right);
      double t = length == 0 ? 0 : Math.clamp(mouth.left.distance(p) / length, 0, 1);
      height += mouth.left.getZ() * (1 - t) + mouth.right.getZ() * t;
      count++;
    }
    if (count > 0) return height / count;
    for (var sample : samples) {
      double value = sample.height(p);
      if (Double.isNaN(value)) continue;
      height += value;
      count++;
    }
    if (count > 0) return height / count;
    double best = Double.POSITIVE_INFINITY;
    for (var sample : samples) {
      for (var edge : List.of(new LineSegment(sample.a, sample.b),
          new LineSegment(sample.b, sample.c), new LineSegment(sample.c, sample.a))) {
        double distance = edge.distance(p);
        if (distance >= best) continue;
        best = distance;
        double t = edge.segmentFraction(p);
        height = edge.p0.getZ() * (1 - t) + edge.p1.getZ() * t;
      }
    }
    return height;
  }

  private static Coordinate flat(V3 point, V3 origin, V3 along, V3 across, V3 up) {
    var delta = point.sub(origin);
    return new Coordinate(delta.dot(along), delta.dot(across), delta.dot(up));
  }

  private static void add(List<Geometry> strips, List<Sample> samples, Coordinate a, Coordinate b, Coordinate c) {
    if (Math.abs(cross(a, b, c)) < 1e-8) return;
    strips.add(GEOMETRY.createPolygon(new Coordinate[] {a, b, c, a}));
    if (samples != null) samples.add(new Sample(a, b, c));
  }

  private static double cross(Coordinate a, Coordinate b, Coordinate c) {
    return (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
  }

  private static boolean onEdge(Coordinate p, Coordinate a, Coordinate b) {
    return Math.abs(cross(a, b, p)) < 1e-6
        && (p.x - a.x) * (p.x - b.x) + (p.y - a.y) * (p.y - b.y) < 1e-7;
  }
}
