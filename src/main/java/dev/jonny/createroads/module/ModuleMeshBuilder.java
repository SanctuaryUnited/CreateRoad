package dev.jonny.createroads.module;

import dev.jonny.createroads.collision.RoadCollisionRaster.Box;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Cached spline shells and structures, with matching conservative collision and open interiors. */
public final class ModuleMeshBuilder {
  public record Mesh(
      List<RoadMeshBuilder.Quad> quads,
      List<Box> collision,
      List<RoadMeshBuilder.Quad> emissive,
      List<RoadLightMeshBuilder.Light> lights) {
    public Mesh(List<RoadMeshBuilder.Quad> quads, List<Box> collision) {
      this(quads, collision, List.of(), List.of());
    }

    public Mesh {
      quads = List.copyOf(quads);
      collision = List.copyOf(collision);
      emissive = List.copyOf(emissive);
      lights = List.copyOf(lights);
    }
  }

  public static Mesh build(RoadModule module, RoadSpline road) {
    if(!module.enabled())return new Mesh(List.of(),List.of());
    if (dev.jonny.createroads.crossing.CrossingData.automatic(module))
      return dev.jonny.createroads.crossing.CrossingMesh.build(
          module, road, List.of(), List.of(module));
    if (module.type().equals("parking"))
      return dev.jonny.createroads.parking.ParkingMesh.build(module, road, List.of());
    if (module.lighting())
      return RoadLightMeshBuilder.build(module, road, List.of(), List.of(module));
    return buildBase(module, road, List.of());
  }

  private static Mesh buildBase(
      RoadModule module, RoadSpline road, List<JunctionMeshBuilder.Patch> patches) {
    return buildBase(module, road, patches, null, List.of(module));
  }

  private static Mesh buildBase(
      RoadModule module,
      RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,
      TunnelJunctionClipper tunnels,
      Collection<RoadModule> modules) {
    return buildBase(module, road, patches, tunnels, modules, Set.of());
  }

  private static Mesh buildBase(
      RoadModule module,
      RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,
      TunnelJunctionClipper tunnels,
      Collection<RoadModule> modules,
      Set<UUID> joined) {
    module.validate();
    if (module.type().equals(MagneticTruss.TYPE)) return new Mesh(List.of(),List.of());
    if (TunnelProfile.gallery(module) || TunnelProfile.retained(module))
      return TunnelProfile.galleryOrWall(module,road,patches,tunnels,modules);
    boolean modern = TunnelProfile.modern(module);
    var flatJunctions=FlatTunnelJunction.find(module,patches,modules);
    var path = new RoadPath(road);
    double from = module.from() * path.length, to = module.to() * path.length;
    List<RoadMeshBuilder.Quad> quads = new ArrayList<>();
    List<Box> boxes = new ArrayList<>();
    int steps = Math.max(1, (int) Math.ceil((to - from) / .65));
    double half = road.settings().width() / 2;
    var inner =
        module.type().equals("tunnel")
            ? profile(module.style(), half + .7, module.height())
            : List.<V3>of();
    var outer =
        module.type().equals("tunnel")
            ? profile(module.style(), half + 1.05, module.height() + .35)
            : List.<V3>of();
    for (int i = 0; i < steps; i++) {
      var a = path.at(from + (to - from) * i / steps);
      var b = path.at(from + (to - from) * (i + 1) / steps);
      var middle = path.at((a.distance() + b.distance()) / 2);
      int first = quads.size();
      double ha = path.half(a), hb = path.half(b);
      double scaleA = (ha + .7) / (half + .7), scaleB = (hb + .7) / (half + .7);
      if (module.type().equals("tunnel")) {
        var ai = modern?TunnelProfile.shell(module,ha,false):inner;
        var bi = modern?TunnelProfile.shell(module,hb,false):inner;
        var ao = modern?TunnelProfile.shell(module,ha,true):outer;
        var bo = modern?TunnelProfile.shell(module,hb,true):outer;
        if(modern)scaleA=scaleB=1;
        int wallColor=modern?0xffeeeeeb:0xffa3a5a4;
        for (int j = 1; j < ai.size(); j++) {
          V3 p = point(a, ai.get(j - 1), scaleA),
              q = point(b, bi.get(j - 1), scaleB),
              r = point(b, bi.get(j), scaleB),
              s = point(a, ai.get(j), scaleA);
          V3 op = point(a, ao.get(j - 1), scaleA),
              oq = point(b, bo.get(j - 1), scaleB),
              or = point(b, bo.get(j), scaleB),
              os = point(a, ao.get(j), scaleA);
          if(j==2&&!flatJunctions.isEmpty()) {
            List<RoadMeshBuilder.Quad> roofs=List.of(new RoadMeshBuilder.Quad(p,s,r,q,wallColor),
                new RoadMeshBuilder.Quad(op,oq,or,os,wallColor));
            for(var join:flatJunctions) roofs=join.trimCeiling(roofs);
            quads.addAll(roofs);
          } else {
            shell(quads, tunnels, middle, p, s, r, q, wallColor, false);
            shell(quads, tunnels, middle, op, oq, or, os, modern?wallColor:0xff858987, true);
          }
          // Each shell strip contributes its own thin bounding shape, leaving the bore empty.
          if (tunnels == null) {
            if (modern) bounds(boxes,List.of(p,q,r,s));
            else bounds(boxes, List.of(p, q, r, s, op, oq, or, os));
          }
          if (i == 0) shell(quads, tunnels, a, p, op, os, s, 0xffb6b7b0, true);
          if (i == steps - 1) shell(quads, tunnels, b, q, r, or, oq, 0xffb6b7b0, true);
        }
        continue; // Tunnel skins are already clipped in 3D; no planar strip copies are needed.
      } else {
        // Deck underside is below the existing road surface; there is no duplicate asphalt.
        if (module.type().equals("overpass")) {
          double extra = module.deckExtra();
          beam(
              quads,
              boxes,
              a,
              b,
              -ha - extra,
              ha + extra,
              -hb - extra,
              hb + extra,
              -module.deckThickness() - .08,
              -.08,
              0xff999b97);
          // Raised wings stop at the asphalt edges: no coplanar duplicate road surface.
          if (extra > 0) {
            beam(quads, boxes, a, b, -ha - extra, -ha, -hb - extra, -hb, -.08, 0, 0xffaaa9a2);
            beam(quads, boxes, a, b, ha, ha + extra, hb, hb + extra, -.08, 0, 0xffaaa9a2);
          }
        }
        if (module.decorative() && !Set.of("roadside", "road_sign").contains(module.type()))
          for (int sign : new int[] {-1, 1}) {
            // Mesh transverse basis is physical left. Side controls use physical sides.
            if (module.side().equals("LEFT") && sign < 0
                || module.side().equals("RIGHT") && sign > 0) continue;
            double edgeA = sign * ((BridgeDeck.railEdge(path, a, modules)+module.edgeOffset())),
                edgeB = sign * ((BridgeDeck.railEdge(path, b, modules)+module.edgeOffset()));
            decorationSpan(module, quads, boxes, a, b, edgeA, edgeB);
          }
      }
      if (module.decorative()
          && (Set.of("roadside", "fence", "road_sign").contains(module.type())
              || module.decorationStyle().equals("STEEL")
              || module.woodenPosts())) {
        double interval =
            module.type().equals("roadside") ? 4 : module.type().equals("road_sign") ? 16 : 2.5;
        double post = from + Math.ceil((a.distance() - from - 1e-7) / interval) * interval;
        if (post >= a.distance() - 1e-7 && post < b.distance() - 1e-7) {
          var pa = path.at(post);
          var pb = path.at(Math.min(to, post + .12));
          for (int sign : new int[] {-1, 1}) {
            if (module.side().equals("LEFT") && sign < 0
                || module.side().equals("RIGHT") && sign > 0) continue;
            double ea = sign * ((BridgeDeck.railEdge(path, pa, modules)+module.edgeOffset())),
                eb = sign * ((BridgeDeck.railEdge(path, pb, modules)+module.edgeOffset()));
            beam(
                quads,
                boxes,
                pa,
                pb,
                ea - .06,
                ea + .06,
                eb - .06,
                eb + .06,
                0,
                module.type().equals("road_sign") ? 2.4 : module.type().equals("fence") ? 1.2 : .92,
                module.woodenPosts() ? 0xff806044 : 0xff000000 | module.decorationColor());
            if (module.type().equals("road_sign"))
              beam(
                  quads,
                  boxes,
                  pa,
                  pb,
                  ea - .55,
                  ea + .55,
                  eb - .55,
                  eb + .55,
                  1.9,
                  2.8,
                  0xff000000 | module.decorationColor());
          }
        }
      }
      // Clip only the parametric arm generating this strip, never a deck stacked above it.
      List<RoadMeshBuilder.Quad> strip = new ArrayList<>(quads.subList(first, quads.size()));
      quads.subList(first, quads.size()).clear();
      for (var patch : patches) {
        if (module.type().equals("tunnel") || !patch.appliesTo(road, middle)) continue;
        if (module.decorative() && joined.contains(patch.id())) {
          var next = new ArrayList<RoadMeshBuilder.Quad>();
          for (var face : strip) next.addAll(patch.decorationOutside(face));
          strip = next;
        } else if (module.decorative()) strip = patch.trimDecoration(road, middle, strip);
        else {
          List<RoadMeshBuilder.Quad> next = new ArrayList<>();
          for (var face : strip) next.addAll(patch.outside(face));
          strip = next;
        }
      }
      quads.addAll(strip);
    }
    if (tunnels != null) quads.addAll(tunnels.portalLips());
    if (module.type().equals("overpass"))
      for (var pier : module.piers()) {
        double h = pier.width() / 2;
        box(
            quads,
            boxes,
            pier.center().x() - h,
            pier.base(),
            pier.center().z() - h,
            pier.center().x() + h,
            pier.top(),
            pier.center().z() + h,
            0xff92958f);
      }
    if (!patches.isEmpty()) {
      boxes.clear();
      for (var q : quads) bounds(boxes, List.of(q.a(), q.b(), q.c(), q.d()));
    }
    flatJunctions.forEach(join->join.addRoof(quads,boxes));
    if(modern)TunnelProfile.roofSupports(module,path,patches,Map.of(),quads,boxes);
    if (module.type().equals("overpass"))
      return RoadLightMeshBuilder.underDeck(module,path,patches,quads,boxes);
    return new Mesh(quads, boxes);
  }

  public static Mesh build(
      RoadModule module,
      RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,
      Collection<RoadModule> modules,
      Map<UUID, RoadSpline> roads) {
    module.validate();
    if(!module.enabled())return new Mesh(List.of(),List.of());
    if (dev.jonny.createroads.crossing.CrossingData.automatic(module))
      return dev.jonny.createroads.crossing.CrossingMesh.build(module, road, patches, modules);
    if (module.type().equals("parking"))
      return dev.jonny.createroads.parking.ParkingMesh.build(module, road, patches);
    if (module.lighting()) return RoadLightMeshBuilder.build(module, road, patches, modules);
    if (module.decorative() || module.type().equals("overpass")) {
      var boundary = BridgeDeck.boundaries(roads, modules, patches);
      return buildResolved(
          module, road, boundary.patches(), modules, boundary.roads(), roads, patches);
    }
    return buildResolved(module, road, patches, modules, roads, roads, patches);
  }

  private static Mesh buildResolved(
      RoadModule module,
      RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,
      Collection<RoadModule> modules,
      Map<UUID, RoadSpline> roads,
      Map<UUID, RoadSpline> originalRoads,
      List<JunctionMeshBuilder.Patch> originalPatches) {
    Map<UUID, RoadPath> paths = new HashMap<>();
    var active = patches.stream().filter(p -> covers(module, road, p, paths)).toList();
    // Only complete compatible, authored decks share a junction underside. An isolated deck
    // keeps its own ribbon and must never grow a slab onto an undecorated/different road.
    if (module.type().equals("overpass"))
      active =
          active.stream()
              .filter(
                  p ->
                      p.roads().stream()
                          .allMatch(
                              id ->
                                  modules.stream()
                                      .anyMatch(
                                          m ->
                                              m.roads().contains(id)
                                                  && module.sameStyle(m)
                                                  && pContains(p, m, roads, paths))))
              .toList();
    if (TunnelProfile.retained(module)) return buildBase(module,road,active);
    if (module.type().equals("tunnel") && active.isEmpty())
      return buildBase(module, road, List.of());
    if (module.type().equals("tunnel"))
      return buildBase(
          module,
          road,
          active,
          new TunnelJunctionClipper(module, road, active, modules, roads),
          modules);
    var joinedPatches = new HashSet<UUID>();
    if (module.decorative())
      for (var p : active)
        if (DecorationJunctionBuilder.replaces(module, road, p, modules, roads))
          joinedPatches.add(p.id());
    var original = buildBase(module, road, active, null, modules, joinedPatches);
    // Guardrails, barriers and bollards are authored sections, never generic junction walls.
    // Retain their posts, style, bank, height and side; buildBase has already opened ramp mouths.
    if (active.isEmpty()) return original;
    if (module.decorative()) {
      var joined = new ArrayList<>(original.quads());
      var collision = new ArrayList<>(original.collision());
      DecorationJunctionBuilder.append(module, road, active, modules, roads, joined, collision);
      return new Mesh(joined, collision);
    }
    List<RoadMeshBuilder.Quad> faces = new ArrayList<>(original.quads());
    for (var patch : active) {
      var eligible = modules.stream().filter(m -> pContains(patch, m, roads, paths)).toList();
      if (module.type().equals("overpass")) {
        boolean owner =
            eligible.stream()
                .filter(module::sameStyle)
                .map(RoadModule::id)
                .min(UUID::compareTo)
                .orElse(module.id())
                .equals(module.id());
        if (owner) {
          var matching = eligible.stream().filter(module::sameStyle).toList();
          double bottom = -module.deckThickness() - .08;
          for (var q : patch.roof(bottom, matching))
            faces.add(new RoadMeshBuilder.Quad(q.d(), q.c(), q.b(), q.a(), q.color()));
          if (module.deckExtra() > 0)
            faces.addAll(patch.bridgeWings(originalRoads, originalPatches, matching));
          for (var run : patch.exteriorRuns())
            for (var edge : run) {
              var up = new V3(0, bottom, 0);
              faces.add(
                  new RoadMeshBuilder.Quad(
                      edge.a(), edge.b(), edge.b().add(up), edge.a().add(up), 0xff999b97));
            }
        }
        continue; // Structural decks never create decorative rails.
      }
    }

    List<Box> collision = new ArrayList<>();
    // Subdivided shell strips and junction tiles bound only their actual faces; no bore-sized box.
    for (var q : faces) bounds(collision, List.of(q.a(), q.b(), q.c(), q.d()));
    return new Mesh(faces, collision, original.emissive(), original.lights());
  }

  private static boolean pContains(
      JunctionMeshBuilder.Patch p,
      RoadModule m,
      Map<UUID, RoadSpline> roads,
      Map<UUID, RoadPath> paths) {
    var r = roads.get(m.roads().getFirst());
    return (m.attachment() && !m.lighting())
        && r != null
        && p.roads().contains(r.id())
        && covers(m, r, p, paths);
  }

  private static boolean covers(
      RoadModule m, RoadSpline r, JunctionMeshBuilder.Patch p, Map<UUID, RoadPath> paths) {
    var path = paths.computeIfAbsent(r.id(), id -> new RoadPath(r));
    for (var sample : path.samples)
      if (sample.distance() >= m.from() * path.length - .5
          && sample.distance() <= m.to() * path.length + .5
          && p.appliesTo(r, sample)) return true;
    return false;
  }

  static void decorationSpan(
      RoadModule m,
      List<RoadMeshBuilder.Quad> faces,
      List<Box> boxes,
      RoadSpline.Sample a,
      RoadSpline.Sample b,
      double ea,
      double eb) {
    int color = 0xff000000 | m.decorationColor();
    if (m.type().equals("curb") && (m.decorationStyle().equals("RACE_CURB") || m.decorationStyle().equals("RACE_PAINT"))) {
      double top=m.decorationStyle().equals("RACE_CURB")?.095:.019;
      double sideA=Math.signum(ea),sideB=Math.signum(eb);
      double xa=ea-sideA*.21, xb=eb-sideB*.21;
      if (((long)Math.floor((a.distance()+b.distance())*.5/m.spacing())&1)==1)
        color=0xff000000 | (int)m.value("secondaryColor",0xf0f0f0);
      if (top<.03) {
        // The painted preset has no collision surfaces.
        faces.add(new RoadMeshBuilder.Quad(RoadMeshBuilder.edge(a,xa-.22,top),
            RoadMeshBuilder.edge(b,xb-.22,top),RoadMeshBuilder.edge(b,xb+.22,top),
            RoadMeshBuilder.edge(a,xa+.22,top),color));
      } else beam(faces,boxes,a,b,xa-.22,xa+.22,xb-.22,xb+.22,0,top,color);
    } else if (m.type().equals("barrier") && m.decorationStyle().equals("TIRES")) {
      for (int layer=0;layer<3;layer++) {
        double floor=layer*.28;
        for(int tread=0;tread<3;tread++){
          double width=tread==1?.38:.29;
          beam(faces,boxes,a,b,ea-width,ea+width,eb-width,eb+width,
              floor+tread*.085,floor+(tread+1)*.085,color);
        }
      }
    } else if (m.type().equals("fence")) {
      for (double h : new double[] {.38, .9})
        beam(faces, boxes, a, b, ea - .08, ea + .08, eb - .08, eb + .08, h, h + .14, color);
    } else {
      boolean steel = m.decorationStyle().equals("STEEL") || m.woodenPosts();
      double width = m.type().equals("sidewalk") ? .8 : m.type().equals("curb") ? .18 : .12;
      double lo = steel ? .7 : m.type().equals("guardrail") ? .18 : 0;
      double hi =
          m.type().equals("sidewalk") ? .15 : m.type().equals("curb") ? .25 : steel ? .92 : 1.1;
      beam(faces, boxes, a, b, ea - width, ea + width, eb - width, eb + width, lo, hi, color);
    }
  }

  private static void shell(
      List<RoadMeshBuilder.Quad> faces,
      TunnelJunctionClipper clipper,
      RoadSpline.Sample sample,
      V3 a,
      V3 b,
      V3 c,
      V3 d,
      int color,
      boolean outer) {
    var face = new RoadMeshBuilder.Quad(a, b, c, d, color);
    faces.addAll(clipper == null ? List.of(face) : clipper.outside(face, sample, outer));
  }

  static List<V3> profile(RoadModule.TunnelStyle style, double half, double height) {
    if (style == RoadModule.TunnelStyle.CONCRETE_BOX)
      return List.of(
          new V3(-half, 0, 0),
          new V3(-half, height, 0),
          new V3(half, height, 0),
          new V3(half, 0, 0));
    List<V3> p = new ArrayList<>();
    double wall = style == RoadModule.TunnelStyle.ARCHED ? height * .5 : height * .12;
    p.add(new V3(-half, 0, 0));
    for (int i = 0; i <= 16; i++) {
      double angle = Math.PI * i / 16;
      p.add(new V3(-half * Math.cos(angle), wall + (height - wall) * Math.sin(angle), 0));
    }
    p.add(new V3(half, 0, 0));
    return p;
  }

  static V3 point(RoadSpline.Sample sample, V3 p, double scale) {
    return RoadMeshBuilder.edge(sample, p.x() * scale, p.y());
  }

  static void beam(
      List<RoadMeshBuilder.Quad> quads,
      List<Box> boxes,
      RoadSpline.Sample a,
      RoadSpline.Sample b,
      double left,
      double right,
      double leftB,
      double rightB,
      double low,
      double high,
      int color) {
    beam(quads,boxes,a,b,left,right,leftB,rightB,low,high,color,true,true);
  }

  static void beam(List<RoadMeshBuilder.Quad> quads,List<Box> boxes,RoadSpline.Sample a,
      RoadSpline.Sample b,double left,double right,double leftB,double rightB,
      double low,double high,int color,boolean start,boolean end) {
    V3 p = RoadMeshBuilder.edge(a, left, low),
        q = RoadMeshBuilder.edge(b, leftB, low),
        r = RoadMeshBuilder.edge(b, rightB, low),
        s = RoadMeshBuilder.edge(a, right, low);
    V3 up = new V3(0, high - low, 0);
    int index=quads.size();
    prism(quads, p, s, r, q, up, color);
    if(!end)quads.remove(index+4);
    if(!start)quads.remove(index+2);
    bounds(boxes, List.of(p, q, r, s, p.add(up), q.add(up), r.add(up), s.add(up)));
  }

  private static void box(
      List<RoadMeshBuilder.Quad> quads,
      List<Box> boxes,
      double x0,
      double y0,
      double z0,
      double x1,
      double y1,
      double z1,
      int color) {
    if (y1 <= y0) return;
    prism(
        quads,
        new V3(x0, y0, z0),
        new V3(x1, y0, z0),
        new V3(x1, y0, z1),
        new V3(x0, y0, z1),
        new V3(0, y1 - y0, 0),
        color);
    boxes.add(new Box(x0, y0, z0, x1, y1, z1));
  }

  private static void prism(
      List<RoadMeshBuilder.Quad> out, V3 a, V3 b, V3 c, V3 d, V3 up, int color) {
    quad(out, a, b, c, d, color);
    quad(out, a.add(up), d.add(up), c.add(up), b.add(up), color);
    for (V3[] edge : new V3[][] {{a, b}, {b, c}, {c, d}, {d, a}})
      quad(out, edge[0], edge[0].add(up), edge[1].add(up), edge[1], color);
  }

  static void bounds(List<Box> boxes, List<V3> p) {
    double x0 = Double.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
    for (V3 v : p) {
      x0 = Math.min(x0, v.x());
      x1 = Math.max(x1, v.x());
      y0 = Math.min(y0, v.y());
      y1 = Math.max(y1, v.y());
      z0 = Math.min(z0, v.z());
      z1 = Math.max(z1, v.z());
    }
    boxes.add(
        new Box(
            x0, y0, z0, Math.max(x0 + .01, x1), Math.max(y0 + .01, y1), Math.max(z0 + .01, z1)));
  }

  private static void quad(List<RoadMeshBuilder.Quad> out, V3 a, V3 b, V3 c, V3 d, int color) {
    out.add(new RoadMeshBuilder.Quad(a, b, c, d, color));
  }
}
