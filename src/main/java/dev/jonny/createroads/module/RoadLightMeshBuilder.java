package dev.jonny.createroads.module;

import dev.jonny.createroads.collision.RoadCollisionRaster.Box;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;

/** Pure, cached fixtures. Coordinates use the same banked transverse basis as the road. */
public final class RoadLightMeshBuilder {
  public static final Set<String> TUNNEL_STYLES = Set.of("WALL_STRIP","BULKHEAD","CEILING_STRIP",
      "CROWN_STRIP","WALL_FIXTURE","RECESSED_STRIP","CEILING_PANEL","PIER_LIGHT");

  public record Light(V3 position, int level) {}

  public static ModuleMeshBuilder.Mesh build(
      RoadModule module,
      RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,
      Collection<RoadModule> modules) {
    module.validate();
    if (!module.enabled()) return new ModuleMeshBuilder.Mesh(List.of(),List.of());
    var path = new RoadPath(road);
    var body = new ArrayList<RoadMeshBuilder.Quad>();
    var glow = new ArrayList<RoadMeshBuilder.Quad>();
    var collision = new ArrayList<Box>();
    var lights = new ArrayList<Light>();
    double start = module.from() * path.length, end = module.to() * path.length;
    boolean tunnel = module.type().equals("tunnel_light");
    var shells =
        modules.stream()
            .filter(m -> m.type().equals("tunnel") && m.roads().contains(road.id()))
            .toList();
    double interval = module.spacing();
    for(var shell:shells) {
      if(TunnelProfile.modern(shell) && !TunnelProfile.retained(shell))
        modernTunnel(module,shell,path,patches,modules,body,glow,lights);
    }
    for (double d = start + Math.min(interval / 2, (end - start) / 2); d < end; d += interval) {
      var s = path.at(d);
      var shell =
          shells.stream()
              .filter(m -> dWithin(s.distance(), m, path.length))
              .findFirst()
              .orElse(null);
      if (tunnel && (shell == null || TunnelProfile.modern(shell))) continue;
      for (int side : new int[] {1, -1}) {
        if (module.side().equals("LEFT") && side < 0 || module.side().equals("RIGHT") && side > 0)
          continue;
        double x, y;
        String style = module.lightStyle();
        if (!tunnel) {
          double extra = BridgeDeck.extra(road.id(), s.distance(), path.length, modules);
          boolean bridge =
              modules.stream()
                  .anyMatch(
                      m ->
                          m.type().equals("overpass")
                              && m.roads().contains(road.id())
                              && dWithin(s.distance(), m, path.length));
          x = side * (path.half(s) + (bridge ? Math.max(-.25, extra - .55) : .35) + module.edgeOffset());
          var pole = RoadMeshBuilder.edge(s, x, 0);
          if (patches.stream().anyMatch(p -> p.blocksDecoration(road, s, pole))) continue;
          street(module, s, x, side, body, collision, glow, lights);
        } else {
          boolean ceiling = style.equals("CEILING_STRIP");
          double half = path.half(s) + .7;
          x = side * (ceiling ? half * .42 : half * .96);
          y = innerHeight(shell, Math.abs(x), half) - (ceiling ? .25 : .3);
          if (!ceiling && shell.style() == RoadModule.TunnelStyle.CONCRETE_BOX)
            y = Math.min(shell.height() - .5, 2.8);
          var fixture = RoadMeshBuilder.edge(s, x, 0);
          if (patches.stream().anyMatch(p -> p.blocksDecoration(road, s, fixture))) continue;
          if (style.equals("BULKHEAD")) {
            localBox(body, collision, s, x, y, 0, .22, .5, .65, 0xff3b4246);
            localBox(glow, null, s, x - side * .14, y + .06, 0, .12, .35, .5, 0xffffedbf);
            lights.add(
                new Light(RoadMeshBuilder.edge(s, x - side * .45, y + .2), module.brightness()));
          } else {
            // Separate short runs keep junction mouths and partial tunnel spans clear.
            double lo = Math.max(start, d - interval * .42), hi = Math.min(end, d + interval * .42);
            for (double at = lo; at < hi; at += .6) {
              var a = path.at(at);
              var b = path.at(Math.min(hi, at + .6));
              if (!dWithin(a.distance(), shell, path.length)
                  || !dWithin(b.distance(), shell, path.length)
                  || patches.stream()
                      .anyMatch(
                          p ->
                              p.blocksDecoration(
                                      road,
                                      a,
                                      RoadMeshBuilder.edge(
                                          a, side * (path.half(a) + .7) * (ceiling ? .42 : .96), 0))
                                  || p.blocksDecoration(
                                      road,
                                      b,
                                      RoadMeshBuilder.edge(
                                          b,
                                          side * (path.half(b) + .7) * (ceiling ? .42 : .96),
                                          0)))) continue;
              double xa = side * (path.half(a) + .7) * (ceiling ? .42 : .96),
                  xb = side * (path.half(b) + .7) * (ceiling ? .42 : .96);
              double ya =
                  innerHeight(shell, Math.abs(xa), path.half(a) + .7) - (ceiling ? .25 : .3);
              double yb =
                  innerHeight(shell, Math.abs(xb), path.half(b) + .7) - (ceiling ? .25 : .3);
              if (!ceiling && shell.style() == RoadModule.TunnelStyle.CONCRETE_BOX)
                ya = yb = Math.min(shell.height() - .5, 2.8);
              strip(body, a, b, xa, xb, ya, yb, .19, 0xff3c4349);
              strip(
                  glow,
                  a,
                  b,
                  xa - side * .035,
                  xb - side * .035,
                  ya + .045,
                  yb + .045,
                  .1,
                  0xffeaf7ff);
            }
            lights.add(
                new Light(RoadMeshBuilder.edge(s, x - side * .35, y - .15), module.brightness()));
          }
        }
      }
    }
    return new ModuleMeshBuilder.Mesh(body, collision, glow, lights);
  }

  private static void modernTunnel(RoadModule lamp,RoadModule shell,RoadPath path,
      List<JunctionMeshBuilder.Patch> patches,Collection<RoadModule> activeShells,List<RoadMeshBuilder.Quad> body,
      List<RoadMeshBuilder.Quad> glow,List<Light> lights) {
    if(!lamp.type().equals("tunnel_light")) return;
    double from=Math.max(lamp.from(),shell.from())*path.length;
    double to=Math.min(lamp.to(),shell.to())*path.length;
    if(to<=from) return;
    var junctions=FlatTunnelJunction.find(shell,patches,List.copyOf(activeShells));
    for(var join:junctions) {
      var local=activeShells.stream().filter(m->m.type().equals("tunnel_light")
          &&join.patch.roads().contains(m.roads().getFirst()))
          .filter(m->join.patch.junctions().stream().flatMap(j->j.attachments().stream())
              .anyMatch(a->a.road().equals(m.roads().getFirst())&&coversAnchor(join.patch,m,a)))
          .toList();
      if(local.stream().map(RoadModule::id).min(UUID::compareTo).filter(lamp.id()::equals).isEmpty())continue;
      for(var node:join.patch.junctions()) {
        var position=node.position();
        if(!join.patch.contains(position.x(),position.z()))continue;
        double y=join.patch.height(position.x(),position.z())+join.height-RoadMeshBuilder.SURFACE_OFFSET;
        var at=new V3(position.x(),y,position.z());
        var sample=new RoadSpline.Sample(at,new V3(1,0,0),0,0,0,0);
        panel(body,glow,sample,0,0,1.15,1.15);
        int level=local.stream().mapToInt(RoadModule::brightness).max().orElse(lamp.brightness());
        lights.add(new Light(at.add(0,-.55,0),level));
      }
    }
    boolean flat=TunnelProfile.flat(shell);
    String style=switch(lamp.lightStyle()) {
      case "CEILING_STRIP","CROWN_STRIP","RECESSED_STRIP" -> flat?"RECESSED_STRIP":"CROWN_STRIP";
      case "WALL_STRIP","BULKHEAD" -> "WALL_FIXTURE";
      default -> lamp.lightStyle();
    };
    for(int side:new int[]{1,-1}) {
      if(side<0&&lamp.side().equals("LEFT") || side>0&&lamp.side().equals("RIGHT")) continue;
      if(style.equals("CROWN_STRIP") && side<0 && lamp.side().equals("BOTH")) continue;
      boolean open=TunnelProfile.gallery(shell)&&TunnelProfile.open(shell,side);
      if(style.equals("PIER_LIGHT")) {
        if(!open) continue;
        double last=Double.NEGATIVE_INFINITY;
        for(double d:TunnelProfile.pierStations(shell,path,patches,side)) {
          if(d<from||d>to||d-last<lamp.spacing()*.65) continue;
          var s=path.at(d);
          double shift=(d<shell.from()*path.length+.32?.16:d>shell.to()*path.length-.32?-.16:0);
          sideFixture(lamp,path,s,side,shell.height()-.48,shift,body,glow,lights);
          last=d;
        }
        continue;
      }
      double spacing=lamp.spacing();
      for(double d=from+Math.min(spacing*.5,(to-from)*.5);d<to;d+=spacing) {
        var s=path.at(d);
        double half=path.half(s);
        if(style.equals("WALL_FIXTURE")&&!open) {
          if(!fixtureBlocked(path,patches,s,side*half))
            sideFixture(lamp,path,s,side,TunnelProfile.clearance(shell,half,half)-.42,0,body,glow,lights);
        } else if(style.equals("CEILING_PANEL")||style.equals("WALL_FIXTURE")) {
          double x=side*half*.36, width=.56;
          if(fixtureBlocked(path,patches,s,x)||inSharedCeiling(junctions,s,x)) continue;
          double y=TunnelProfile.clearance(shell,half,Math.abs(x)+width*.5);
          double length=Math.min(.85,2*Math.min(d-from,to-d));
          panel(body,glow,s,x,y,width,length);
          lights.add(new Light(RoadMeshBuilder.edge(s,x,y-.23),lamp.brightness()));
        } else {
          double lo=Math.max(from,d-spacing*.42),hi=Math.min(to,d+spacing*.42);
          double center=style.equals("CROWN_STRIP")?0:side*.42;
          boolean lit=false;
          for(double at=lo;at<hi;at+=.6) {
            var a=path.at(at); var b=path.at(Math.min(hi,at+.6));
            double xa=path.half(a)*center, xb=path.half(b)*center, width=.18;
            if(fixtureBlocked(path,patches,a,xa)||fixtureBlocked(path,patches,b,xb)
                ||inSharedCeiling(junctions,a,xa)||inSharedCeiling(junctions,b,xb)) continue;
            double ya=TunnelProfile.clearance(shell,path.half(a),Math.abs(xa)+width*.5);
            double yb=TunnelProfile.clearance(shell,path.half(b),Math.abs(xb)+width*.5);
            ceilingFace(body,a,b,xa,xb,ya-.055,yb-.055,width,0xff434b51);
            var bottom=body.getLast();
            var up=new V3(0,.075,0);
            body.add(new RoadMeshBuilder.Quad(bottom.a(),bottom.d(),bottom.d().add(up),
                bottom.a().add(up),0xff434b51));
            body.add(new RoadMeshBuilder.Quad(bottom.b(),bottom.b().add(up),bottom.c().add(up),
                bottom.c(),0xff434b51));
            ceilingFace(glow,a,b,xa,xb,ya-.082,yb-.082,width*.74,0xffeaf7ff);
            lit=true;
          }
          double x=half*center;
          if(lit&&!fixtureBlocked(path,patches,s,x)&&!inSharedCeiling(junctions,s,x))
            lights.add(new Light(RoadMeshBuilder.edge(s,x,TunnelProfile.clearance(shell,half,Math.abs(x))-.19),
                lamp.brightness()));
        }
      }
    }
  }

  /** Recessed panels follow the underside normal and share the existing world-light manager. */
  static ModuleMeshBuilder.Mesh underDeck(RoadModule deck, RoadPath path,
      List<JunctionMeshBuilder.Patch> patches, List<RoadMeshBuilder.Quad> body,
      List<Box> collision) {
    if (!deck.deckLights()) return new ModuleMeshBuilder.Mesh(body,collision);
    var fixtures = new ArrayList<>(body);
    var glow = new ArrayList<RoadMeshBuilder.Quad>();
    var lights = new ArrayList<Light>();
    double from=deck.from()*path.length, to=deck.to()*path.length;
    double spacing=deck.deckLightSpacing(), y=-deck.deckThickness()-.08;
    for (double at=from+Math.min(spacing*.5,(to-from)*.5); at<to; at+=spacing) {
      var sample=path.at(at);
      double length=Math.min(1.45,2*Math.min(at-from,to-at));
      if(length<.3)continue;
      for (int side : new int[]{-1,1}) {
        double x=side*path.half(sample)*.45;
        if(fixtureBlocked(path,patches,sample,x))continue;
        panel(fixtures,glow,sample,x,y,.66,length);
        lights.add(new Light(RoadMeshBuilder.edge(sample,x,y-.63),deck.brightness()));
      }
    }
    return new ModuleMeshBuilder.Mesh(fixtures,collision,glow,lights);
  }

  private static boolean coversAnchor(JunctionMeshBuilder.Patch patch,RoadModule lamp,RoadJunction.Attachment anchor) {
    return patch.roadFraction(anchor)>=lamp.from()&&patch.roadFraction(anchor)<=lamp.to();
  }

  private static void panel(List<RoadMeshBuilder.Quad> body,List<RoadMeshBuilder.Quad> glow,
      RoadSpline.Sample s,double x,double y,double width,double length) {
    localBox(body,null,s,x,y-.11,0,width,.13,length,0xff434b51);
    var along=new V3(-s.right().z(),0,s.right().x()).mul(length*.42);
    var p=RoadMeshBuilder.edge(s,x-width*.41,y-.14);
    var q=RoadMeshBuilder.edge(s,x+width*.41,y-.14);
    glow.add(new RoadMeshBuilder.Quad(p.sub(along),q.sub(along),q.add(along),p.add(along),0xffebf8ff));
  }

  private static boolean inSharedCeiling(List<FlatTunnelJunction> junctions,RoadSpline.Sample sample,double x) {
    var point=RoadMeshBuilder.edge(sample,x,0);
    return junctions.stream().anyMatch(j->j.interior(point));
  }

  private static boolean fixtureBlocked(RoadPath path,List<JunctionMeshBuilder.Patch> patches,
      RoadSpline.Sample sample,double x) {
    var position=RoadMeshBuilder.edge(sample,x,0);
    return patches.stream().anyMatch(p->p.blocksDecoration(path.road,sample,position));
  }

  private static void sideFixture(RoadModule lamp,RoadPath path,RoadSpline.Sample sample,
      int side,double y,double along,List<RoadMeshBuilder.Quad> body,
      List<RoadMeshBuilder.Quad> glow,List<Light> lights) {
    double x=side*(path.half(sample)-.065);
    localBox(body,null,sample,x,y,along,.15,.22,.28,0xff41474d);
    localBox(glow,null,sample,x-side*.09,y+.025,along,.025,.16,.22,0xffffebc5);
    lights.add(new Light(RoadMeshBuilder.edge(sample,x-side*.23,y+.11),lamp.brightness()));
  }

  private static void ceilingFace(List<RoadMeshBuilder.Quad> out,RoadSpline.Sample a,RoadSpline.Sample b,
      double xa,double xb,double ya,double yb,double width,int color) {
    out.add(new RoadMeshBuilder.Quad(RoadMeshBuilder.edge(a,xa-width*.5,ya),
        RoadMeshBuilder.edge(a,xa+width*.5,ya),RoadMeshBuilder.edge(b,xb+width*.5,yb),
        RoadMeshBuilder.edge(b,xb-width*.5,yb),color));
  }

  private static void street(
      RoadModule module,
      RoadSpline.Sample s,
      double x,
      int side,
      List<RoadMeshBuilder.Quad> body,
      List<Box> collision,
      List<RoadMeshBuilder.Quad> glow,
      List<Light> lights) {
    String style = module.lightStyle();
    double y = module.height();
    boolean curved = style.equals("CURVED"), lantern = style.equals("LANTERN");
    double bend = Math.min(.9, y * .45);
    // The pole always has real collision, including one-block and unusually tall fixtures.
    localBox(body, collision, s, x, 0, 0, .22, curved ? y - bend : y, .22, 0xff424951);
    localBox(body, collision, s, x, 0, 0, .4, .12, .4, 0xff555d64);
    if (style.equals("FLOOD") || style.equals("FLOOD_BANK")) {
      int count=style.equals("FLOOD_BANK")?4:1;
      localBox(body,collision,s,x,y-.40,0,.30,.16,.54*count,0xff424951);
      for(int i=0;i<count;i++) {
        double along=(i-(count-1)*.5)*.54;
        double head=x-side*.38;
        localBox(body,collision,s,head,y-.43,along,.48,.32,.44,0xff303841);
        localBox(glow,null,s,head-side*.245,y-.39,along,.026,.23,.34,0xffebf7ff);
        V3 position=RoadMeshBuilder.edge(s,head-side*.79,y-.63);
        lights.add(new Light(position,module.brightness()));
      }
      return;
    }
    for (int direction : style.equals("DOUBLE_ARM") ? new int[] {side, -side} : new int[] {side}) {
      double reach = lantern ? .25 : 1.25;
      if (curved) {
        for (int step = 0; step < 8; step++) {
          double a = step * Math.PI / 16, b = (step + 1) * Math.PI / 16;
          curvedArm(
              body,
              collision,
              s,
              x - direction * reach * (1 - Math.cos(a)),
              y - bend + bend * Math.sin(a),
              x - direction * reach * (1 - Math.cos(b)),
              y - bend + bend * Math.sin(b));
        }
      } else
        localBox(
            body,
            collision,
            s,
            x - direction * reach / 2,
            y - .12,
            0,
            reach + .16,
            .16,
            .16,
            0xff424951);
      double head = x - direction * reach;
      if (lantern) {
        localBox(body, collision, s, head, y - .16, 0, .5, .1, .65, 0xff333b43);
        localBox(body, collision, s, head, y + .4, 0, .5, .12, .65, 0xff333b43);
        for (int sign : new int[] {-1, 1})
          localBox(body, collision, s, head + sign * .21, y - .1, 0, .06, .55, .6, 0xff333b43);
      } else localBox(body, collision, s, head, y - .14, 0, .7, .16, .65, 0xff333b43);
      // Keep the daytime lens inside the illuminated one so the two surfaces never overlap.
      streetLens(body, s, head, y - .157, lantern ? .352 : .572,
          lantern ? .474 : .074, .512, lantern ? 0xff554b3b : 0xff505a62);
      streetLens(glow, s, head, y - .16, lantern ? .36 : .58,
          lantern ? .48 : .08, .52, lantern ? 0xffffdda0 : 0xffe8f5ff);
      lights.add(new Light(RoadMeshBuilder.edge(s, head, y - .35), module.brightness()));
    }
  }

  private static void streetLens(List<RoadMeshBuilder.Quad> out, RoadSpline.Sample sample,
      double x, double y, double width, double height, double length, int color) {
    var faces = new ArrayList<RoadMeshBuilder.Quad>(6);
    localBox(faces, null, sample, x, y, 0, width, height, length, color);
    // The glow pass culls backfaces. Present the outside of the lens to the road below.
    for (var face : faces)
      out.add(new RoadMeshBuilder.Quad(face.d(), face.c(), face.b(), face.a(), face.color()));
  }

  private static boolean dWithin(double d, RoadModule m, double length) {
    return d >= m.from() * length && d <= m.to() * length;
  }

  private static double innerHeight(RoadModule m, double x, double half) {
    if (TunnelProfile.modern(m)) return TunnelProfile.clearance(m,half,x);
    if (m.style() == RoadModule.TunnelStyle.CONCRETE_BOX) return m.height();
    double wall = m.height() * (m.style() == RoadModule.TunnelStyle.ARCHED ? .5 : .12);
    return wall + (m.height() - wall) * Math.sqrt(Math.max(0, 1 - x * x / (half * half)));
  }

  private static void strip(
      List<RoadMeshBuilder.Quad> out,
      RoadSpline.Sample a,
      RoadSpline.Sample b,
      double xa,
      double xb,
      double ya,
      double yb,
      double width,
      int color) {
    out.add(
        new RoadMeshBuilder.Quad(
            RoadMeshBuilder.edge(a, xa - width / 2, ya),
            RoadMeshBuilder.edge(b, xb - width / 2, yb),
            RoadMeshBuilder.edge(b, xb + width / 2, yb + .075),
            RoadMeshBuilder.edge(a, xa + width / 2, ya + .075),
            color));
  }

  private static void curvedArm(
      List<RoadMeshBuilder.Quad> out,
      List<Box> collision,
      RoadSpline.Sample sample,
      double xa,
      double ya,
      double xb,
      double yb) {
    double length = Math.hypot(xb - xa, yb - ya),
        nx = -(yb - ya) / length * .08,
        ny = (xb - xa) / length * .08;
    var along = new V3(-sample.right().z(), 0, sample.right().x());
    var p = new V3[8];
    for (int i = 0; i < 8; i++)
      p[i] =
          RoadMeshBuilder.edge(
                  sample,
                  ((i & 2) == 0 ? xa : xb) + ((i & 1) == 0 ? -nx : nx),
                  ((i & 2) == 0 ? ya : yb) + ((i & 1) == 0 ? -ny : ny))
              .add(along.mul((i & 4) == 0 ? -.08 : .08));
    solid(out, collision, p, 0xff424951);
  }

  private static void localBox(
      List<RoadMeshBuilder.Quad> out,
      List<Box> collision,
      RoadSpline.Sample s,
      double x,
      double y,
      double z,
      double w,
      double h,
      double length,
      int color) {
    V3 along = new V3(-s.right().z(), 0, s.right().x());
    V3[] p = new V3[8];
    for (int i = 0; i < 8; i++)
      p[i] =
          RoadMeshBuilder.edge(s, x + ((i & 1) == 0 ? -w / 2 : w / 2), y + ((i & 2) == 0 ? 0 : h))
              .add(along.mul(z + ((i & 4) == 0 ? -length / 2 : length / 2)));
    solid(out, collision, p, color);
  }

  private static void solid(
      List<RoadMeshBuilder.Quad> out, List<Box> collision, V3[] p, int color) {
    for (int[] f :
        new int[][] {
          {0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}
        }) out.add(new RoadMeshBuilder.Quad(p[f[0]], p[f[1]], p[f[2]], p[f[3]], color));
    if (collision != null) {
      double minX = Arrays.stream(p).mapToDouble(V3::x).min().orElse(0),
          maxX = Arrays.stream(p).mapToDouble(V3::x).max().orElse(0);
      double minY = Arrays.stream(p).mapToDouble(V3::y).min().orElse(0),
          maxY = Arrays.stream(p).mapToDouble(V3::y).max().orElse(0);
      double minZ = Arrays.stream(p).mapToDouble(V3::z).min().orElse(0),
          maxZ = Arrays.stream(p).mapToDouble(V3::z).max().orElse(0);
      collision.add(new Box(minX, minY, minZ, maxX, maxY, maxZ));
    }
  }
}
