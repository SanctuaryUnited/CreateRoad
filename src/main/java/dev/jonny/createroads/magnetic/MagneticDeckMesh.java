package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.MagneticDecor;
import dev.jonny.createroads.module.MagneticTruss;
import dev.jonny.createroads.road.RoadMeshBuilder;
import dev.jonny.createroads.road.RoadSettings;
import java.util.*;
import net.minecraft.world.item.DyeColor;

/** World-independent magnetic deck geometry used by the client, previews, and mesh inspection. */
public final class MagneticDeckMesh {
  public static final double THICKNESS = .42;
  public static final int GRAPHITE = 0x414b55;
  public static final int CYAN = 0x36dce9;
  private static final int MEDIAN_YELLOW = 0xffcc46;
  public static final int AMBER = 0xff983e;
  public static final int GOLD = 0xffcd56;
  private static final int TRIM = 0x687887;
  private static final int WALL = 0x465767;
  private static final int UNDERSIDE = 0x394653;

  public enum Material {
    STEEL, ASPHALT, THRESHOLD, TRIM, PAINT, ROAD_PAINT, INLAY, TRANSITION, BOOST, STREETLIGHT;
    public boolean luminous() { return this == PAINT || this == INLAY || this == TRANSITION || this == BOOST || this == STREETLIGHT; }
    public boolean castsShadow() { return this == STEEL || this == ASPHALT || this == THRESHOLD || this == TRIM || this == INLAY || this == STREETLIGHT; }
    public boolean conventional() { return this == ASPHALT || this == ROAD_PAINT; }
  }

  public record UV(float u, float v) {}
  public record Face(V3 a, V3 b, V3 c, V3 d, V3 normal, int rgb, Material material, List<UV> uv) {}
  public record Section(Frame frame, double halfWidth) {
    public V3 at(double x, double y) { return frame.point(x, y); }
  }
  private record TexturePoint(V3 at, double u, double v) {}

  private static final List<UV> DEFAULT_UV = List.of(
      new UV(0,0), new UV(0,1), new UV(1,1), new UV(1,0));

  private MagneticDeckMesh() {}

  public static Section section(MagneticTrack track, double station) {
    return new Section(track.at(station), track.widthAt(station) * .5);
  }

  public static List<Face> build(MagneticTrack track, List<MagneticJunctions.Exit> exits,
      List<MagneticJunctionDeck> junctions) {
    return build(track,exits,junctions,MagneticApproach.NONE);
  }

  static List<Face> build(MagneticTrack track, List<MagneticJunctions.Exit> exits,
      List<MagneticJunctionDeck> junctions, MagneticApproach approach) {
    var out = new ArrayList<Face>();
    var openings = MagneticDeckOverlap.railOpenings(track,exits);
    var stations = new TreeSet<Double>();
    for (var frame : MagneticDeckOverlap.deckFrames(track, exits, approach)) stations.add(frame.distance());
    var span = span(track,junctions);
    double start = span.start, end = span.end;
    if (end <= start) return List.of();
    stations.add(start);
    stations.add(end);
    if (track.style.grated())
      for (double d = 0; d < track.length; d += .75) {
        if (d > start && d < end) stations.add(d);
        if (d+.11 > start && d+.11 < end) stations.add(d+.11);
      }
    var frames = stations.subSet(start,true,end,true).stream().map(d -> section(track,d)).toList();
    for (int i = 1; i < frames.size(); i++) {
      var a = frames.get(i - 1);
      var b = frames.get(i);
      double mid = (a.frame.distance() + b.frame.distance()) * .5;
      double intoTransition = approach.fromClearance(track,mid);
      boolean ordinary = intoTransition < 2;
      boolean grated = track.style.grated() && !ordinary;
      boolean threshold = intoTransition >= 1.13 && intoTransition < 1.97;
      boolean amber = intoTransition >= 1.13 && intoTransition < 1.4
          || intoTransition >= 1.70 && intoTransition < 1.97;
      // Endpoint hubs already own the trimmed footprint. Only an interior dock cuts the
      // perimeter of an otherwise continuous arm.
      boolean joined = openings.stream().anyMatch(opening ->
          opening.center() > .05 && opening.center() < track.length - .05 && opening.contains(mid));
      int centerTint = ordinary ? RoadMeshBuilder.surfaceColor(RoadSettings.Surface.ASPHALT) & 0xffffff : deckTint(track);
      var material = ordinary ? Material.ASPHALT : Material.STEEL;
      double shoulder = track.style.shoulder();
      double trim = ordinary ? 0 : .33;
      double ia = Math.max(.4, a.halfWidth - trim - shoulder);
      double ib = Math.max(.4, b.halfWidth - trim - shoulder);
      if (threshold)
        top(out,a,b,-a.halfWidth,a.halfWidth,-b.halfWidth,b.halfWidth,0,0x63717b,Material.THRESHOLD);
      else if (grated) grate(out,track,a,b,ia,ib,mid,centerTint);
      else tiledDeck(out,a,b,-ia,ia,-ib,ib,centerTint,material);
      for (int side : new int[] {-1,1}) {
        double xa = side * a.halfWidth, xb = side * b.halfWidth;
        double ya = side * (ia + shoulder), yb = side * (ib + shoulder);
        double pa = xa - side * .15, pb = xb - side * .15;
        double qa = xa - side * .065, qb = xb - side * .065;
        var light = joined ? Material.TRIM : Material.INLAY;
        int laneLed = joined ? TRIM : MagneticTrack.Colors.tint(track.style.colors().edge(),CYAN);
        if (shoulder > 0 && !threshold) {
          double strip = ordinary ? 0 : Math.min(.085,shoulder*.7);
          double innerA = ia + strip, innerB = ib + strip;
          if (strip > 0) top(out,a,b,side*ia,side*innerA,side*ib,side*innerB,0,laneLed,light);
          double leftA = side < 0 ? ya : innerA, rightA = side < 0 ? -innerA : ya;
          double leftB = side < 0 ? yb : innerB, rightB = side < 0 ? -innerB : yb;
          tiledDeck(out,a,b,leftA,rightA,leftB,rightB,ordinary ? 0x55534f : shoulderTint(track),material);
        }
        if (ordinary) continue;
        int rgb = shoulder > 0 && !joined ? MagneticTrack.Colors.tint(track.style.colors().shoulderEdge(),CYAN) : laneLed;
        top(out,a,b,ya,pa,yb,pb,0,TRIM,Material.TRIM);
        top(out,a,b,pa,qa,pb,qb,0,rgb,light);
        top(out,a,b,qa,xa,qb,xb,0,TRIM,Material.TRIM);
        wall(out,a,b,xa,xb,0,-.13,side,WALL,Material.TRIM);
        wall(out,a,b,xa,xb,-.13,-.22,side,rgb,light);
        wall(out,a,b,xa,xb,-.22,-THICKNESS,side,WALL,Material.TRIM);

        double la = xa - side * .31, lb = xb - side * .31;
        bottom(out,a,b,xa,qa,xb,qb,UNDERSIDE,Material.TRIM);
        bottom(out,a,b,qa,pa,qb,pb,rgb,light);
        bottom(out,a,b,pa,la,pb,lb,TRIM,Material.TRIM);
        bottom(out,a,b,la,grated ? side*ia : 0,lb,grated ? side*ib : 0,UNDERSIDE,Material.TRIM);
      }

      if (amber) top(out,a,b,-a.halfWidth,a.halfWidth,-b.halfWidth,b.halfWidth,.006,AMBER,Material.TRANSITION);

      if (!ordinary && track.boostStation(mid)) {
        double phase = mid % 1.5;
        if (phase >= .18 && phase < .49) {
          for (int lane = 0; lane < track.style.maxLanes(); lane++) {
            if (!track.boostLane(lane)) continue;
            laneBand(out,track,a,b,lane,.16,.012,0x96723c,Material.TRIM);
            laneBand(out,track,a,b,lane,.21,.017,GOLD,Material.BOOST);
          }
        }
      }

      if (track.style.dividers() && intoTransition >= 0 && !threshold) {
        double last = Double.NEGATIVE_INFINITY;
        for (int lane = 1; lane < track.style.maxLanes(); lane++) {
          double x1 = track.laneEdge(lane,a.frame.distance());
          double x2 = track.laneEdge(lane,b.frame.distance());
          double m = (x1 + x2) * .5;
          if (m - last < .13 || m <= -(ia + ib) / 2 + .07 || m >= (ia + ib) / 2 - .07) continue;
          boolean median = track.hasMedian(mid) && lane == track.style.medianBoundary();
          var marking = median ? track.style.medianMarking() : track.style.dividerMarking();
          int paint = median ? MagneticTrack.Colors.tint(track.style.colors().median(),MEDIAN_YELLOW)
              : MagneticTrack.Colors.tint(track.style.colors().divider(),0xe8edf2);
          for (int stripe = 0; stripe < marking.strokes; stripe++) {
            if (marking.dashed(stripe) && mid % marking.cycle() >= marking.dash()) continue;
            double shift = marking.strokes == 1 ? 0 : stripe == 0 ? -.15 : .15;
            double l1 = Math.clamp(x1+shift-.061,-ia,ia), r1 = Math.clamp(x1+shift+.061,-ia,ia);
            double l2 = Math.clamp(x2+shift-.061,-ib,ib), r2 = Math.clamp(x2+shift+.061,-ib,ib);
            if (r1-l1 < 1e-7 && r2-l2 < 1e-7) continue;
            top(out,a,b,l1,r1,l2,r2,.023,paint,ordinary ? Material.ROAD_PAINT : Material.PAINT);
          }
          last = m;
        }
      }
    }
    if (start == 0 && track.startMagnetic() && approach.fromClearance(track,0) >= 2 && !hasExit(exits,0))
      cap(out,frames.getFirst(),false);
    if (end == track.length && track.endMagnetic() && approach.fromClearance(track,end) >= 2 && !hasExit(exits,track.length))
      cap(out,frames.getLast(),true);
    if (!track.startMagnetic() && approach.startClearance()+2 < end && approach.startClearance()+2 > start)
      cap(out,section(track,approach.startClearance()+2),false);
    if (!track.endMagnetic() && track.length-approach.endClearance()-2 > start && track.length-approach.endClearance()-2 < end)
      cap(out,section(track,track.length-approach.endClearance()-2),true);
    for (var part : roadside(track,exits,junctions,approach,false)) decorFace(out,part);
    return List.copyOf(out);
  }

  private record Span(double start,double end) {}

  private static Span span(MagneticTrack track,List<MagneticJunctionDeck> junctions) {
    double start = 0, end = track.length;
    for (var deck : junctions) {
      double cut = deck.cut(track);
      if (cut < track.length / 2) start = Math.max(start,cut);
      else end = Math.min(end,cut);
    }
    return new Span(start,end);
  }

  static List<MagneticDecor.Part> roadside(MagneticTrack track,List<MagneticJunctions.Exit> exits,
      List<MagneticJunctionDeck> junctions,MagneticApproach approach,boolean barriersOnly) {
    return roadside(track,exits,junctions,approach,barriersOnly,null);
  }

  public static List<dev.jonny.createroads.module.RoadLightMeshBuilder.Light> streetLights(MagneticTrack track,
      List<MagneticJunctions.Exit> exits,List<MagneticJunctionDeck> junctions,MagneticApproach approach) {
    var lights=new ArrayList<dev.jonny.createroads.module.RoadLightMeshBuilder.Light>();
    roadside(track,exits,junctions,approach,false,lights::add);
    return List.copyOf(lights);
  }

  private static List<MagneticDecor.Part> roadside(MagneticTrack track,List<MagneticJunctions.Exit> exits,
      List<MagneticJunctionDeck> junctions,MagneticApproach approach,boolean barriersOnly,
      java.util.function.Consumer<dev.jonny.createroads.module.RoadLightMeshBuilder.Light> emitter) {
    var out = new ArrayList<MagneticDecor.Part>();
    var span = span(track,junctions);
    double from = span.start, to = span.end;
    if (to <= from) return List.of();
    var openings = MagneticDeckOverlap.railOpenings(track,exits);
    var barriers = track.style.decorations().stream().filter(layer -> layer.type().equals("barrier")).toList();
    var decorationCuts = new ArrayList<Double>(List.of(from, to));
    if (approach.startClearance() > 0) decorationCuts.add(approach.startClearance());
    if (approach.endClearance() > 0) decorationCuts.add(track.length-approach.endClearance());
    if (!track.startMagnetic()) decorationCuts.add(Math.min(to,approach.startClearance()+2));
    if (!track.endMagnetic()) decorationCuts.add(Math.max(from,track.length-approach.endClearance()-2));
    for (var opening : openings) {
      decorationCuts.add(opening.center() - opening.radius());
      decorationCuts.add(opening.center() + opening.radius());
    }
    for (var barrier : barriers) {
      decorationCuts.add(barrier.from()*track.length);
      decorationCuts.add(barrier.to()*track.length);
    }
    java.util.function.DoublePredicate opening = station ->
        station < from || station > to || openings.stream().anyMatch(gap ->
            (gap.center() > 0 || from == 0) && (gap.center() < track.length || to == track.length)
                && gap.contains(station));
    for (var decoration : track.style.decorations()) {
      if (!decoration.enabled() || decoration.type().equals(MagneticTruss.TYPE) || barriersOnly && !decoration.type().equals("barrier")) continue;
      if (emitter!=null&&!decoration.type().equals("street_light")) continue;
      boolean edgeFixture = decoration.type().equals("guardrail") || decoration.type().equals("barrier");
      out.addAll(MagneticDecor.build(track,decoration,decorationCuts,
          (station,side) -> opening.test(station) || approach.fromClearance(track,station) < (edgeFixture ? 0 : 2)
              || decoration.type().equals("guardrail") && barriers.stream().anyMatch(barrier ->
                  MagneticDecor.covers(barrier,station/track.length,side)),
          (station,side) -> connectsRail(track,exits,junctions,station,side,decoration),
          station -> {
            double t = Math.clamp(approach.fromClearance(track,station)/2,0,1);
            return t*t*(3-2*t);
          },(station,side) -> approach.alignedEdge(track,station,side),emitter));
    }
    return List.copyOf(out);
  }

  public static List<Face> networkMesh(MagneticTrack track, List<MagneticJunctions.Exit> exits,
      List<MagneticJunctionDeck> junctions,
      java.util.function.BiFunction<Integer, MagneticJunctions.Exit, MagneticTurnout> turnouts) {
    return networkMesh(track,exits,junctions,turnouts,MagneticApproach.NONE);
  }

  public static List<Face> networkMesh(MagneticTrack track, List<MagneticJunctions.Exit> exits,
      List<MagneticJunctionDeck> junctions,
      java.util.function.BiFunction<Integer, MagneticJunctions.Exit, MagneticTurnout> turnouts,
      MagneticApproach approach) {
    return networkMesh(track,exits,junctions,turnouts,approach,List.of());
  }

  public static List<Face> networkMesh(MagneticTrack track, List<MagneticJunctions.Exit> exits,
      List<MagneticJunctionDeck> junctions,
      java.util.function.BiFunction<Integer, MagneticJunctions.Exit, MagneticTurnout> turnouts,
      MagneticApproach approach,List<MagneticTruss.Mount> mounts) {
    var out = new ArrayList<>(build(track,exits,junctions,approach));
    for (var part : MagneticTruss.build(track,junctions,approach,mounts)) decorFace(out,part);
    for (var deck : junctions) {
      if (!deck.owner.equals(track.id)) continue;
      for (var triangle : deck.triangles) {
        var a = triangle.a();
        var b = triangle.b();
        var c = triangle.c();
        tiledJunction(out, deck, triangle, deckTint(track));
        face(out,deck.underside(a),deck.underside(c),deck.underside(b),deck.underside(b),UNDERSIDE,Material.TRIM);
      }
      for (var edge : deck.edges) {
        var a = edge.a();
        var b = edge.b();
        var aDown = deck.underside(a);
        var bDown = deck.underside(b);
        face(out,a,b,b.lerp(bDown,.13/THICKNESS),a.lerp(aDown,.13/THICKNESS),WALL,Material.TRIM);
        face(out,a.lerp(aDown,.13/THICKNESS),b.lerp(bDown,.13/THICKNESS),
            b.lerp(bDown,.22/THICKNESS),a.lerp(aDown,.22/THICKNESS),
            deck.edgeTint(track,exits,a.lerp(b,.5),true),Material.INLAY);
        face(out,a.lerp(aDown,.22/THICKNESS),b.lerp(bDown,.22/THICKNESS),bDown,aDown,WALL,Material.TRIM);
      }
      for (var triangle : deck.shoulders) {
        tiledJunction(out,deck,triangle,shoulderTint(deck.nearestArm(track,exits,
            triangle.a().add(triangle.b()).add(triangle.c()).mul(1d/3))));
        var a = deck.underside(triangle.a());
        var b = deck.underside(triangle.c());
        var c = deck.underside(triangle.b());
        face(out,a,b,c,c,UNDERSIDE,Material.TRIM);
      }
      for (var triangle : deck.outerLeds) junctionLed(out,deck,triangle,track,exits,true);
      for (var triangle : deck.innerLeds) junctionLed(out,deck,triangle,track,exits,false);
      for (var part : deck.decorations(track,exits)) decorFace(out,part);
    }
    for (var exit : exits) {
      if (track.id.compareTo(exit.track().id) >= 0
          || MagneticJunctions.directContinuation(track, exit, exits)
          || junctions.stream().anyMatch(deck -> deck.joins(exit.track()))) continue;
      for (int direction : new int[] {1,-1}) {
        var turnout = turnouts.apply(direction,exit);
        if (turnout == null) continue;
        var frames = turnout.frames();
        double width = turnout.width();
        for (int i=1;i<frames.size();i++) {
          var a = new Section(frames.get(i-1),width*.5);
          var b = new Section(frames.get(i),width*.5);
          for (int lane=0;lane<4;lane++) {
            double left = (lane*.25-.5)*width, right = left+width*.25;
            double center = (left+right)*.5;
            if (covered(track,b.frame,center) || covered(exit.track(),b.frame,center)
                || junctions.stream().anyMatch(deck -> deck.covers(b.at(center,0),b.frame.up()))) continue;
            top(out,a,b,left,right,left,right,-.025,GRAPHITE,Material.TRIM);
            bottom(out,a,b,left,right,left,right,UNDERSIDE,Material.TRIM);
          }
        }
      }
    }
    return List.copyOf(out);
  }

  private static boolean connectsRail(MagneticTrack track, List<MagneticJunctions.Exit> exits,
      List<MagneticJunctionDeck> junctions, double station, int side, dev.jonny.createroads.module.RoadModule layer) {
    if (junctions.stream().anyMatch(deck -> Math.abs(deck.cut(track)-station) < 1e-7)) return true;
    for (var exit : exits) {
      if (Math.abs(station-exit.station()) > 1e-7 || !MagneticJunctions.directContinuation(track,exit,exits)) continue;
      var next = exit.track();
      int cross = track.at(station).right().dot(next.at(exit.entry()).right()) < 0 ? -side : side;
      double unit = exit.entry()/next.length;
      if (MagneticDecor.edgeSelection(next.style.decorations(),unit,cross).stream()
          .anyMatch(other -> other.type().equals(layer.type()))) return true;
    }
    return false;
  }

  private static void decorFace(List<Face> out, MagneticDecor.Part part) {
    var q = part.face();
    face(out,q.a(),q.b(),q.c(),q.d(),q.color() & 0xffffff,
        part.streetlight() ? Material.STREETLIGHT : part.emissive() ? Material.INLAY : Material.TRIM);
  }

  private static int deckTint(MagneticTrack track) {
    return track.style.color() < 0 ? GRAPHITE : DyeColor.byId(track.style.color()).getTextureDiffuseColor();
  }

  private static int shoulderTint(MagneticTrack track) {
    int color = deckTint(track);
    int fallback = ((color >> 16 & 255) * 7 / 9) << 16
        | ((color >> 8 & 255) * 7 / 9) << 8 | (color & 255) * 7 / 9;
    return MagneticTrack.Colors.tint(track.style.colors().shoulderSteel(),fallback);
  }

  private static void junctionLed(List<Face> out,MagneticJunctionDeck deck,
      MagneticJunctionDeck.Triangle triangle,MagneticTrack track,List<MagneticJunctions.Exit> exits,boolean outer) {
    var a = triangle.a();
    var b = triangle.b();
    var c = triangle.c();
    int color = deck.edgeTint(track,exits,a.add(b).add(c).mul(1d/3),outer);
    V3 lift = deck.up.mul(.004);
    face(out,a.add(lift),b.add(lift),c.add(lift),c.add(lift),color,Material.INLAY);
  }

  private static void tiledJunction(List<Face> out, MagneticJunctionDeck deck,
      MagneticJunctionDeck.Triangle triangle, int rgb) {
    var polygon = List.of(junctionPoint(deck,triangle.a()), junctionPoint(deck,triangle.b()),
        junctionPoint(deck,triangle.c()));
    int startU = (int) Math.floor(Math.min(polygon.get(0).u,Math.min(polygon.get(1).u,polygon.get(2).u)));
    int endU = (int) Math.ceil(Math.max(polygon.get(0).u,Math.max(polygon.get(1).u,polygon.get(2).u)));
    for (int u = startU; u < endU; u++) {
      var column = clip(clip(polygon,u,true,true),u+1,false,true);
      if (column.size() < 3) continue;
      int startV = (int) Math.floor(column.stream().mapToDouble(TexturePoint::v).min().orElseThrow());
      int endV = (int) Math.ceil(column.stream().mapToDouble(TexturePoint::v).max().orElseThrow());
      for (int v = startV; v < endV; v++) {
        var tile = clip(clip(column,v,true,false),v+1,false,false);
        for (int i = 1; i + 1 < tile.size(); i++) {
          var a = tile.getFirst();
          var b = tile.get(i);
          var c = tile.get(i+1);
          add(out,a.at,b.at,c.at,c.at,rgb,Material.STEEL,List.of(uv(a,u,v),uv(b,u,v),uv(c,u,v),uv(c,u,v)));
        }
      }
    }
  }

  private static TexturePoint junctionPoint(MagneticJunctionDeck deck, V3 point) {
    return new TexturePoint(point,deck.textureU(point),deck.textureV(point));
  }

  private static boolean covered(MagneticTrack track, Frame frame, double across) {
    var at = track.project(frame.point(across,0));
    return Math.abs(at.height()) < THICKNESS && Math.abs(at.overhang()) < .15
        && Math.abs(at.lateral()) < track.widthAt(at.frame().distance())*.5
        && at.frame().up().dot(frame.up()) > .88;
  }

  private static boolean hasExit(List<MagneticJunctions.Exit> exits, double at) {
    return exits.stream().anyMatch(exit -> Math.abs(exit.station() - at) < .001);
  }

  private static void laneBand(List<Face> out, MagneticTrack track, Section a, Section b,
      int lane, double border, double lift, int color, Material material) {
    double la = track.laneEdge(lane,a.frame.distance()), ra = track.laneEdge(lane + 1,a.frame.distance());
    double lb = track.laneEdge(lane,b.frame.distance()), rb = track.laneEdge(lane + 1,b.frame.distance());
    top(out,a,b,la + (ra-la)*border,ra - (ra-la)*border,
        lb + (rb-lb)*border,rb - (rb-lb)*border,lift,color,material);
  }

  private static void cap(List<Face> out, Section s, boolean last) {
    double w = s.halfWidth;
    var a = s.at(-w,0);
    var b = s.at(w,0);
    var c = s.at(w,-THICKNESS);
    var d = s.at(-w,-THICKNESS);
    face(out,a,last ? d : b,c,last ? b : d,WALL,Material.TRIM);
  }

  /** Clip each driving surface strip in station/lateral UV space before sampling the block atlas. */
  private static void tiledDeck(List<Face> out, Section a, Section b,
      double la,double ra,double lb,double rb,int rgb,Material material) {
    double v0 = a.frame.distance(), v1 = b.frame.distance();
    int uStart = (int) Math.floor(Math.min(la,lb)), uEnd = (int) Math.ceil(Math.max(ra,rb));
    int v = (int) Math.floor((v0+v1)*.5);
    for (int u = uStart; u < uEnd; u++) {
      // The width is interpolated between common deck stations. A taper may introduce a triangle.
      var outline = List.of(new TexturePoint(a.at(la,0),la,v0), new TexturePoint(b.at(lb,0),lb,v1),
          new TexturePoint(b.at(rb,0),rb,v1),new TexturePoint(a.at(ra,0),ra,v0));
      var poly = clip(clip(outline,u,true,true),u+1,false,true);
      if (poly.size() < 3) continue;
      if (poly.size() == 4) {
        int tile = u;
        add(out,poly.get(0).at,poly.get(1).at,poly.get(2).at,poly.get(3).at,rgb,material,
            poly.stream().map(p -> uv(p,tile,v)).toList());
        continue;
      }
      for (int i = 1; i + 1 < poly.size(); i++) {
        var p = poly.getFirst();
        var q = poly.get(i);
        var r = poly.get(i+1);
        add(out,p.at,q.at,r.at,r.at,rgb,material,List.of(uv(p,u,v),uv(q,u,v),uv(r,u,v),uv(r,u,v)));
      }
    }
  }

  private static UV uv(TexturePoint point, int u, int v) {
    return new UV((float) Math.clamp(point.u-u,0,1),(float) Math.clamp(point.v-v,0,1));
  }

  private static List<TexturePoint> clip(List<TexturePoint> polygon, double edge, boolean above, boolean lateral) {
    if (polygon.isEmpty()) return polygon;
    var clipped = new ArrayList<TexturePoint>(5);
    var previous = polygon.getLast();
    for (var next : polygon) {
      double p = lateral ? previous.u : previous.v;
      double q = lateral ? next.u : next.v;
      boolean inside = above ? q >= edge : q <= edge;
      boolean wasInside = above ? p >= edge : p <= edge;
      if (inside != wasInside) {
        double t = (edge-p)/(q-p);
        clipped.add(new TexturePoint(previous.at.lerp(next.at,t),
            lateral ? edge : previous.u+(next.u-previous.u)*t,
            lateral ? previous.v+(next.v-previous.v)*t : edge));
      }
      if (inside) clipped.add(next);
      previous = next;
    }
    return clipped;
  }

  private static void top(List<Face> out, Section a, Section b, double la,double ra,double lb,double rb,
      double h,int rgb,Material material) {
    if (la > ra || lb > rb) { top(out,a,b,ra,la,rb,lb,h,rgb,material); return; }
    face(out,a.at(la,h),b.at(lb,h),b.at(rb,h),a.at(ra,h),rgb,material);
  }

  private static void grate(List<Face> out,MagneticTrack track,Section a,Section b,
      double halfA,double halfB,double station,int deckTint) {
    int steel = MagneticTrack.Colors.tint(track.style.colors().grating(),deckTint);
    int band = MagneticTrack.Colors.tint(track.style.colors().markingBands(),deckTint);
    boolean crossbar = station % .75 < .11;
    int count = track.style.maxLanes();
    for (int lane = 0; lane < count; lane++) {
      double leftA = lane == 0 ? -halfA : Math.clamp(track.laneEdge(lane,a.frame.distance()),-halfA,halfA);
      double leftB = lane == 0 ? -halfB : Math.clamp(track.laneEdge(lane,b.frame.distance()),-halfB,halfB);
      double rightA = lane == count-1 ? halfA : Math.clamp(track.laneEdge(lane+1,a.frame.distance()),leftA,halfA);
      double rightB = lane == count-1 ? halfB : Math.clamp(track.laneEdge(lane+1,b.frame.distance()),leftB,halfB);
      double widthA = rightA-leftA, widthB = rightB-leftB;
      double marginA = Math.min(.24,widthA*.5), marginB = Math.min(.24,widthB*.5);
      grateBar(out,a,b,leftA,leftA+marginA,leftB,leftB+marginB,band,false);
      grateBar(out,a,b,rightA-marginA,rightA,rightB-marginB,rightB,band,false);
      leftA += marginA;
      leftB += marginB;
      rightA -= marginA;
      rightB -= marginB;
      if (crossbar) {
        grateBar(out,a,b,leftA,rightA,leftB,rightB,steel,false);
        continue;
      }
      int slots = (int)Math.ceil(track.width/track.style.lanes()/.48);
      for (int bar=1;bar<slots;bar++) {
        double u = (double)bar/slots;
        double x = leftA+(rightA-leftA)*u, y = leftB+(rightB-leftB)*u;
        double wA = Math.min(.042,(rightA-leftA)/slots*.25);
        double wB = Math.min(.042,(rightB-leftB)/slots*.25);
        grateBar(out,a,b,x-wA,x+wA,y-wB,y+wB,steel,true);
      }
    }
  }

  private static void grateBar(List<Face> out,Section a,Section b,double lA,double rA,double lB,double rB,
      int color,boolean sides) {
    if (Math.max(rA-lA,rB-lB) < 1e-7) return;
    double base = -.105;
    top(out,a,b,lA,rA,lB,rB,0,color,Material.TRIM);
    face(out,a.at(rA,base),b.at(rB,base),b.at(lB,base),a.at(lA,base),color,Material.TRIM);
    if (sides) {
      wall(out,a,b,lA,lB,0,base,-1,color,Material.TRIM);
      wall(out,a,b,rA,rB,0,base,1,color,Material.TRIM);
    }
  }

  private static void bottom(List<Face> out, Section a, Section b, double la,double ra,double lb,double rb,
      int rgb,Material material) {
    if (la > ra || lb > rb) { bottom(out,a,b,ra,la,rb,lb,rgb,material); return; }
    face(out,a.at(ra,-THICKNESS),b.at(rb,-THICKNESS),b.at(lb,-THICKNESS),a.at(la,-THICKNESS),rgb,material);
  }

  private static void wall(List<Face> out, Section a, Section b, double xa,double xb,
      double high,double low,int side,int rgb,Material material) {
    var p = a.at(xa,high);
    var q = b.at(xb,high);
    var r = b.at(xb,low);
    var s = a.at(xa,low);
    face(out,p,side > 0 ? q : s,r,side > 0 ? s : q,rgb,material);
  }

  public static void face(List<Face> out,V3 a,V3 b,V3 c,V3 d,int rgb,Material material) {
    add(out,a,b,c,d,rgb,material,DEFAULT_UV);
  }

  private static void add(List<Face> out,V3 a,V3 b,V3 c,V3 d,int rgb,Material material,List<UV> uv) {
    var normal = MagneticTrack.cross(b.sub(a),c.sub(a)).add(MagneticTrack.cross(c.sub(a),d.sub(a)));
    if (normal.length() > 1e-9) out.add(new Face(a,b,c,d,normal.normalized(),rgb,material,uv));
  }
}
