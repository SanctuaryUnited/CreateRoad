package dev.jonny.createroads.parking;

import dev.jonny.createroads.collision.RoadCollisionRaster;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Two paved parking rows abut the aisle exactly; no coplanar duplicate asphalt. */
public final class ParkingMesh {
  private ParkingMesh() {}

  public static ModuleMeshBuilder.Mesh build(
      RoadModule module, RoadSpline aisle, List<JunctionMeshBuilder.Patch> patches) {
    module.validate();
    if (ParkingPlan.modern(module)) return cell(module, aisle, patches);
    var spec = ParkingLot.spec(module);
    var path = new RoadPath(aisle);
    List<RoadMeshBuilder.Quad> deck = new ArrayList<>(), paint = new ArrayList<>();
    double outer = spec.depth() / 2, inner = aisle.settings().width() / 2;
    for (double at = 0; at < path.length; at += 1)
      for (int side : new int[] {-1, 1})
        strip(
            deck,
            path,
            at,
            Math.min(path.length, at + 1),
            side * inner,
            side * outer,
            0,
            RoadMeshBuilder.surfaceColor(aisle.settings().surface()));
    int spaces = (int) Math.floor(path.length / spec.spaceWidth());
    double margin = (path.length - spaces * spec.spaceWidth()) / 2;
    for (int i = 0; i <= spaces; i++)
      for (int side : new int[] {-1, 1}) {
        double at = margin + i * spec.spaceWidth();
        strip(
            paint,
            path,
            Math.max(0, at - .055),
            Math.min(path.length, at + .055),
            side * (inner + .15),
            side * (outer - .25),
            .027,
            0xffeeeeea);
      }
    for (int side : new int[] {-1, 1})
      for (double at = margin; at < path.length - margin; at += 1)
        strip(
            paint,
            path,
            at,
            Math.min(path.length - margin, at + 1),
            side * (outer - .3),
            side * (outer - .2),
            .027,
            0xffeeeeea);
    // New entrance junctions trim both pavement and parking stripes rather than covering the drive.
    deck = trim(deck, patches);
    paint = trim(paint, patches);
    var faces = new ArrayList<>(deck);
    faces.addAll(paint);
    return new ModuleMeshBuilder.Mesh(faces, RoadCollisionRaster.buildDeckQuads(deck));
  }

  private static ModuleMeshBuilder.Mesh cell(
      RoadModule m, RoadSpline aisle, List<JunctionMeshBuilder.Patch> patches) {
    if (m.parameters().get("kind").equals("root"))
      return new ModuleMeshBuilder.Mesh(List.of(), List.of());
    var path = new RoadPath(aisle);
    double from = m.value("from", 0), to = Math.min(path.length, m.value("to", 0));
    double lo = Math.min(m.value("low", 0), m.value("high", 0)),
        hi = Math.max(m.value("low", 0), m.value("high", 0));
    double inner = aisle.settings().width() / 2,
        depth = m.value("spaceDepth", 5.5),
        step = m.value("spaceWidth", 2.5);
    var deck = new ArrayList<RoadMeshBuilder.Quad>();
    var paint = new ArrayList<RoadMeshBuilder.Quad>();
    for (int side : new int[] {-1, 1}) {
      double l = side < 0 ? lo : Math.max(lo, inner), h = side < 0 ? Math.min(hi, -inner) : hi;
      if (h <= l + 1e-8) continue;
      strip(
          deck, path, from, to, l, h, 0, RoadMeshBuilder.surfaceColor(aisle.settings().surface()));
      double markLo = Math.max(l, side < 0 ? -inner - depth : inner + .15),
          markHi = Math.min(h, side < 0 ? -inner - .15 : inner + depth);
      if (markHi - markLo < .5) continue;
      var plan = ParkingPlan.read(m, aisle.owner());
      double global = m.value("column", 0) * ParkingPlan.ROAD_LENGTH;
      long spaces = (long) Math.floor(plan.length() / step);
      double margin = (plan.length() - spaces * step) / 2;
      long first = Math.max(0, (long) Math.ceil((global + from - margin - .055) / step)),
          last = Math.min(spaces, (long) Math.floor((global + to - margin + .055) / step));
      for (long i = first; i <= last; i++) {
        double at = margin + i * step - global;
        strip(
            paint,
            path,
            Math.max(from, at - .055),
            Math.min(to, at + .055),
            markLo,
            markHi,
            .027,
            0xffeeeeea);
      }
      double end = side * (inner + depth);
      if (end >= l && end <= h)
        strip(
            paint,
            path,
            from,
            to,
            Math.max(l, end - .055),
            Math.min(h, end + .055),
            .027,
            0xffeeeeea);
    }
    var clipped = trim(deck, patches);
    var faces = new ArrayList<>(clipped);
    faces.addAll(trim(paint, patches));
    return new ModuleMeshBuilder.Mesh(faces, RoadCollisionRaster.buildDeckQuads(clipped));
  }

  private static List<RoadMeshBuilder.Quad> trim(
      List<RoadMeshBuilder.Quad> faces, List<JunctionMeshBuilder.Patch> patches) {
    for (var patch : patches) {
      var next = new ArrayList<RoadMeshBuilder.Quad>();
      for (var q : faces) next.addAll(patch.outside(q));
      faces = next;
    }
    return faces;
  }

  private static void strip(
      List<RoadMeshBuilder.Quad> out,
      RoadPath path,
      double from,
      double to,
      double lo,
      double hi,
      double lift,
      int color) {
    if (to - from < 1e-8) return;
    var a = path.at(from);
    var b = path.at(to);
    var q =
        new RoadMeshBuilder.Quad(
            RoadMeshBuilder.edge(a, lo, lift),
            RoadMeshBuilder.edge(b, lo, lift),
            RoadMeshBuilder.edge(b, hi, lift),
            RoadMeshBuilder.edge(a, hi, lift),
            color);
    if (q.normal().y() < 0) q = new RoadMeshBuilder.Quad(q.d(), q.c(), q.b(), q.a(), color);
    out.add(
        q.textured(lift == 0 ? RoadMeshBuilder.materialTexture(path.road.settings().surface()) : 0)
            .raised(lift));
  }
}
