package dev.jonny.createroads.module;

import dev.jonny.createroads.magnetic.MagneticApproach;
import dev.jonny.createroads.magnetic.MagneticDeckMesh;
import dev.jonny.createroads.magnetic.MagneticJunctionDeck;
import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadMeshBuilder.Quad;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Underdeck truss and terrain-derived mounts. No block placement or terrain edits. */
public final class MagneticTruss {
  public static final String TYPE = "magnetic_truss";
  public static final int MAX_RANGE = 128;
  public static final int BEAM_COLOR = 0x485564, MOUNT_COLOR = 0x76828b;
  private static final V3 UP = new V3(0,1,0);
  private static final V3 DOWN = UP.mul(-1);

  public enum Mode {
    AUTO("Auto"), PREFER_OVERHEAD("Prefer overhead"), OVERHEAD_ONLY("Overhead only"), NONE("Truss only");
    public final String label;
    Mode(String label) { this.label = label; }
    public Mode next() { return values()[(ordinal()+1)%values().length]; }
  }

  public record Hit(V3 position, V3 normal) {}
  public record Mount(V3 truss, V3 start, Hit face, int color, V3 elbow, V3 forward,
      DynamicSupports.Profile profile, boolean overhead, double station, int side,
      java.util.UUID layer, boolean portal, boolean nextPortal) {
    public Mount(V3 truss,V3 start,Hit face,int color) {
      this(truss,start,face,color,start,UP,null,false,0,0,null,false,false);
    }
  }
  @FunctionalInterface
  public interface Survey {
    Hit find(V3 start, V3 direction, double distance);
    default boolean clear(V3 start, V3 end) { return true; }
  }
  private record Span(double from, double to) {}
  private record Trace(boolean blocked, Hit face) {}

  private MagneticTruss() {}

  public static Mode mode(RoadModule module) {
    return Mode.valueOf(module.parameters().getOrDefault("trussMode","AUTO"));
  }

  public static boolean xBraced(RoadModule module) {
    return module.parameters().getOrDefault("trussBracing","REGULAR").equals("X");
  }

  public static double depth(RoadModule module) { return module.value("trussDepth",.85); }
  public static double range(RoadModule module) { return module.value("trussRange",24); }

  public static void validate(RoadModule module) {
    double depth = depth(module), range = range(module);
    if (!Double.isFinite(depth) || depth < .4 || depth > 3
        || !Double.isFinite(range) || range < 4 || range > MAX_RANGE
        || module.spacing() < 3 || module.spacing() > 32 || !module.piers().isEmpty())
      throw new IllegalArgumentException("Invalid truss depth, spacing or mount range.");
    mode(module);
    if (DynamicSupports.configured(module)) DynamicSupports.validate(module);
    if (!java.util.Set.of("REGULAR","X").contains(module.parameters().getOrDefault("trussBracing","REGULAR")))
      throw new IllegalArgumentException("Invalid truss bracing style.");
  }

  public static Survey terrain(Level level) {
    return new Survey() {
      @Override public Hit find(V3 start,V3 direction,double distance) {
        return trace(level,start,start.add(direction.mul(distance))).face;
      }
      @Override public boolean clear(V3 start,V3 end) { return !trace(level,start,end).blocked; }
    };
  }

  /** Other road decks and their collision bands are obstructions, not terrain attachment points. */
  public static Survey roadTerrain(Level level,java.util.UUID owner) {
    var terrain = terrain(level);
    var tracks = dev.jonny.createroads.magnetic.MagneticNetwork.tracks(level).stream()
        .filter(track -> !track.id.equals(owner)).toList();
    return new Survey() {
      @Override public Hit find(V3 start,V3 direction,double distance) {
        var hit = terrain.find(start,direction,distance);
        return hit == null || crossesRoad(start,hit.position) ? null : hit;
      }

      @Override public boolean clear(V3 start,V3 end) {
        return terrain.clear(start,end) && !crossesRoad(start,end);
      }

      private boolean crossesRoad(V3 from,V3 to) {
        var a = new Vec3(from.x(),from.y(),from.z());
        var b = new Vec3(to.x(),to.y(),to.z());
        if (dev.jonny.createroads.collision.RoadCollisionAccess.crossesOtherRoad(level,owner,a,b)) return true;
        var bounds = new net.minecraft.world.phys.AABB(a,b).inflate(.001);
        for (var track : tracks)
          if (track.bounds.intersects(bounds) && intersectsDeck(track,from,to)) return true;
        return false;
      }
    };
  }

  private static boolean intersectsDeck(MagneticTrack track,V3 from,V3 to) {
    var run = to.sub(from);
    for (int i=1;i<track.frames.size();i++) {
      var a = track.frames.get(i-1);
      var b = track.frames.get(i);
      double width = track.maxWidth()*.5+.45;
      if (a.position().distance(b.position()) + width + .6 < distanceToLine(a.position(),from,run))
        continue;
      double left = track.widthAt(a.distance())*.5;
      double right = track.widthAt(b.distance())*.5;
      for (double y : new double[]{0,-MagneticDeckMesh.THICKNESS}) {
        var p = a.point(-left,y);
        var q = b.point(-right,y);
        var r = b.point(right,y);
        var s = a.point(left,y);
        if (intersectsTriangle(from,run,p,q,r) || intersectsTriangle(from,run,p,r,s)) return true;
      }
      for (int side : new int[]{-1,1}) {
        var p = a.point(side*left,0);
        var q = b.point(side*right,0);
        var r = b.point(side*right,-MagneticDeckMesh.THICKNESS);
        var s = a.point(side*left,-MagneticDeckMesh.THICKNESS);
        if (intersectsTriangle(from,run,p,q,r) || intersectsTriangle(from,run,p,r,s)) return true;
      }
    }
    return false;
  }

  private static double distanceToLine(V3 point,V3 from,V3 run) {
    var relative = point.sub(from);
    double t = Math.clamp(relative.dot(run)/Math.max(1e-9,run.dot(run)),0,1);
    return relative.sub(run.mul(t)).length();
  }

  private static boolean intersectsTriangle(V3 from,V3 run,V3 a,V3 b,V3 c) {
    var ab = b.sub(a);
    var ac = c.sub(a);
    var p = MagneticTrack.cross(run,ac);
    double determinant = ab.dot(p);
    if (Math.abs(determinant) < 1e-9) return false;
    var origin = from.sub(a);
    double u = origin.dot(p)/determinant;
    if (u < -1e-7 || u > 1+1e-7) return false;
    var q = MagneticTrack.cross(origin,ab);
    double v = run.dot(q)/determinant;
    if (v < -1e-7 || u+v > 1+1e-7) return false;
    double t = ac.dot(q)/determinant;
    return t > 1e-7 && t < 1-1e-7;
  }

  private static Trace trace(Level level,V3 start,V3 end) {
    var a = new Vec3(start.x(),start.y(),start.z());
    var b = new Vec3(end.x(),end.y(),end.z());
    return BlockGetter.traverseBlocks(a,b,level,(world,pos) -> {
      if (world.isOutsideBuildHeight(pos) || !world.hasChunkAt(pos)) return new Trace(true,null);
      var state = world.getBlockState(pos);
      var hit = state.getCollisionShape(world,pos).clip(a,b,pos);
      if (hit == null) return null; // Fluid contributes no solid collision shape.
      var point = hit.getLocation();
      var face = hit.getDirection();
      if (hit.isInside() || !state.isFaceSturdy(world,pos,face)) return new Trace(true,null);
      return new Trace(true,new Hit(new V3(point.x,point.y,point.z),
          new V3(face.getStepX(),face.getStepY(),face.getStepZ())));
    },ignored -> new Trace(false,null));
  }

  public static List<Mount> survey(MagneticTrack track, List<MagneticJunctionDeck> decks,
      MagneticApproach approach, Survey terrain) {
    var mounts = new ArrayList<Mount>();
    for (var module : track.style.decorations()) {
      if(!module.enabled())continue;
      if (!module.type().equals(TYPE)) continue;
      var span = span(track,decks,approach,module);
      if (DynamicSupports.configured(module)) {
        mounts.addAll(DynamicSupports.survey(DynamicSupports.magnetic(track),module,span.from,span.to,terrain));
        continue;
      }
      if (mode(module) == Mode.NONE) continue;
      if (span.to-span.from < .08) continue;
      int stations = bays(span,module);
      for (int i=0;i<=stations;i++) {
        var frame = track.at(station(span,i,stations));
        double half = track.widthAt(frame.distance())*.5;
        for (int side : new int[]{-1,1})
          mount(terrain,frame,half,side,depth(module),range(module),mode(module),
              (int)module.value("secondaryColor",MOUNT_COLOR)).ifPresent(mounts::add);
      }
    }
    return List.copyOf(mounts);
  }

  static Optional<Mount> mount(Survey terrain, Frame frame, double half, int side,
      double depth, double range, Mode mode, int color) {
    if (mode == Mode.NONE) return Optional.empty();
    double back = -MagneticDeckMesh.THICKNESS-depth;
    var root = frame.point(side*inset(half),back);
    boolean upright = frame.up().y() > .38;
    boolean inverted = frame.up().y() < -.6;
    Mount overhead = null;
    if (upright) {
      // Leave clearance at guardrail height even when the bank tilts a hanger toward the deck.
      double rise = (.65-back)/frame.up().y();
      double clearance = Math.max(.56,.36 - side*frame.right().y()*rise);
      var exterior = frame.point(side*(half+clearance),back);
      if (terrain.clear(root,exterior)) {
        var face = terrain.find(exterior,UP,range);
        if (face != null && face.normal.y() < -.8 && face.position.y() > frame.position().y()+.65)
          overhead = new Mount(root,exterior,face,color);
      }
    }
    if (!inverted && mode != Mode.AUTO && (overhead != null || mode == Mode.OVERHEAD_ONLY))
      return Optional.ofNullable(overhead);
    if (inverted) return candidate(terrain,root,UP,range,color);
    var down = mode == Mode.OVERHEAD_ONLY || frame.up().y() < -.28 ? Optional.<Mount>empty()
        : candidate(terrain,root,DOWN,range,color);
    var away = frame.up().mul(-1);
    var wall = Math.abs(frame.up().y()) > .87 || mode == Mode.OVERHEAD_ONLY ? Optional.<Mount>empty()
        : candidate(terrain,root,away,range,color);
    if (down.isPresent() && wall.isPresent())
      return root.distance(down.get().face.position) <= root.distance(wall.get().face.position) ? down : wall;
    if (down.isPresent()) return down;
    return wall.isPresent() ? wall : Optional.ofNullable(overhead);
  }

  private static Optional<Mount> candidate(Survey terrain,V3 root,V3 direction,double range,int color) {
    var hit = terrain.find(root,direction,range);
    return hit != null && hit.normal.dot(direction) < -.15 && root.distance(hit.position) >= .22
        ? Optional.of(new Mount(root,root,hit,color)) : Optional.empty();
  }

  public static List<MagneticDecor.Part> build(MagneticTrack track, List<MagneticJunctionDeck> decks,
      MagneticApproach approach, List<Mount> mounts) {
    var out = new ArrayList<MagneticDecor.Part>();
    for (var module : track.style.decorations()) {
      if(!module.enabled())continue;
      if (!module.type().equals(TYPE)) continue;
      var span = span(track,decks,approach,module);
      if (span.to-span.from < .08) continue;
      if (DynamicSupports.configured(module)) {
        dynamic(out, DynamicSupports.magnetic(track), module, span.from, span.to, mounts);
        continue;
      }
      int color = (int)module.value("color",BEAM_COLOR);
      double lower = -MagneticDeckMesh.THICKNESS-depth(module);
      double upper = -MagneticDeckMesh.THICKNESS-.08;
      int count = bays(span,module);
      var cuts = new java.util.TreeSet<Double>();
      for (var f : track.frames) if (f.distance() > span.from && f.distance() < span.to) cuts.add(f.distance());
      for (int i=0;i<=count;i++) cuts.add(station(span,i,count));
      Frame previous = null;
      for (double d : cuts) {
        var frame = track.at(d);
        if (previous != null)
          for (int side : new int[]{-1,1}) {
            chord(out,track,previous,frame,side,upper,color,previous.distance() == span.from,d == span.to);
            chord(out,track,previous,frame,side,lower,color,previous.distance() == span.from,d == span.to);
          }
        previous = frame;
      }
      boolean crossed = xBraced(module);
      for (int i=0;i<=count;i++) {
        double at = station(span,i,count);
        var f = track.at(at);
        double half = inset(track.widthAt(at)*.5);
        prism(out,f.point(-half,lower),f.point(half,lower),f.up(),.14,.14,color);
        prism(out,f.point(-half,upper),f.point(half,upper),f.up(),.12,.12,color);
        for (int side : new int[]{-1,1})
          prism(out,f.point(side*half,lower),f.point(side*half,upper+.06),f.forward(),.10,.13,color);
        if (i == count) continue;
        double next = station(span,i+1,count);
        for (int side : new int[]{-1,1}) {
          brace(out,track,cuts,at,next,side,side,i%2 == 0 ? lower : upper,i%2 == 0 ? upper : lower,color);
          if (crossed) {
            brace(out,track,cuts,at,next,side,side,i%2 == 0 ? upper : lower,i%2 == 0 ? lower : upper,color);
            brace(out,track,cuts,at,next,side,-side,lower-.08,lower-.08,color);
          }
        }
      }
    }
    for (var mount : mounts) {
      if (mount.profile != null) {
        dynamicMount(out,mount);
        continue;
      }
      var face = mount.face;
      prism(out,mount.truss,mount.start,UP,.14,.16,mount.color);
      var basis = Math.abs(face.normal.y()) > .75 ? new V3(0,0,1) : UP;
      prism(out,mount.start,face.position.add(face.normal.mul(.07)),basis,.12,.15,mount.color);
      prism(out,face.position,face.position.add(face.normal.mul(.10)),basis,.28,.31,mount.color);
    }
    return List.copyOf(out);
  }

  static void dynamic(List<MagneticDecor.Part> out, DynamicSupports.Path path, RoadModule module,
      double from, double to, List<Mount> mounts) {
    var placement = DynamicSupports.placement(module);
    for (boolean overhead : new boolean[]{false,true}) {
      if (!placement.includes(overhead)) continue;
      var profile = DynamicSupports.profile(module, overhead);
      var nodes = DynamicSupports.stations(from,to,profile.spacing());
      if (nodes.isEmpty()) continue;
      var cuts = new java.util.TreeSet<Double>(nodes);
      for (double d : path.stations())
        if (d > nodes.getFirst() && d < nodes.getLast()) cuts.add(d);
      var valid = new java.util.HashMap<Double,Integer>();
      if (overhead) {
        // Build overhead frames only where the survey certified enough clearance on both edges.
        for (var mount : mounts)
          if (mount.overhead && mount.layer.equals(module.id()) && mount.portal)
            valid.merge(mount.station,1,Integer::sum);
      }
      double size = profile.thickness()/2;
      double high = overhead ? DynamicSupports.CLEARANCE+DynamicSupports.PORTAL_DEPTH+size : -path.thickness()-.36;
      double low = overhead ? DynamicSupports.CLEARANCE+.10+size : -path.thickness()-MagneticTruss.depth(module);
      int color = profile.primary(), accent = profile.secondary();
      boolean beams = profile.enabled(DynamicSupports.Option.BEAMS);
      for (int i=0;i<nodes.size();i++) {
        double at = nodes.get(i);
        if (path.open().test(at) || overhead && valid.getOrDefault(at,0) != 2) continue;
        var f = path.frame().apply(at);
        double half = frameWidth(path,at,overhead);
        if (beams || profile.enabled(DynamicSupports.Option.CROSS))
          prism(out,f.point(-half,low),f.point(half,low),f.up(),size,size,color);
        if (profile.enabled(DynamicSupports.Option.CROSS))
          prism(out,f.point(-half,high),f.point(half,high),f.up(),size,size,accent);
        if (i+1 == nodes.size()) continue;
        double next = nodes.get(i+1);
        if (overhead && !DynamicSupports.portalSpan(mounts,module.id(),at,next)
            || path.open().test(next)
            || cuts.subSet(at,false,next,false).stream().anyMatch(path.open()::test)) continue;
        double startHeight = i%2 == 0 ? low : high;
        double endHeight = i%2 == 0 ? high : low;
        for (int side : new int[]{-1,1}) {
          if (beams) {
            dynamicBeam(out,path,cuts,at,next,side,side,low,low,overhead,size,color);
            dynamicBeam(out,path,cuts,at,next,side,side,high,high,overhead,size,color);
            if (!profile.enabled(DynamicSupports.Option.SIDE_X))
              dynamicBeam(out,path,cuts,at,next,side,side,startHeight,endHeight,overhead,size*.7,accent);
          }
          if (profile.enabled(DynamicSupports.Option.SIDE_X)) {
            dynamicBeam(out,path,cuts,at,next,side,side,startHeight,endHeight,overhead,size*.7,accent);
            dynamicBeam(out,path,cuts,at,next,side,side,endHeight,startHeight,overhead,size*.7,color);
          }
          if (profile.enabled(DynamicSupports.Option.X)) {
            double braceHeight = overhead ? high+size*1.3 : low-size*1.3;
            // Stagger the crossing members to keep their faces from being coplanar.
            braceHeight += side * size*.35;
            dynamicBeam(out,path,cuts,at,next,side,-side,braceHeight,braceHeight,overhead,size*.7,accent);
          }
        }
      }
    }
  }

  private static double frameWidth(DynamicSupports.Path path,double d,boolean overhead) {
    double half = path.half().applyAsDouble(d);
    return overhead ? half + DynamicSupports.OUTRIGGER : DynamicSupports.inset(half);
  }

  private static void dynamicBeam(List<MagneticDecor.Part> out,DynamicSupports.Path path,
      java.util.NavigableSet<Double> cuts,double from,double to,double sideA,double sideB,
      double heightA,double heightB,boolean overhead,double size,int color) {
    V3[] previous = null;
    for (double d : cuts.subSet(from,true,to,true)) {
      var frame = path.frame().apply(d);
      double t = (d-from)/(to-from), half = frameWidth(path,d,overhead);
      var point = frame.point((sideA+(sideB-sideA)*t)*half,heightA+(heightB-heightA)*t);
      var axis = frame.forward().mul(to-from).add(frame.right().mul((sideB-sideA)*half))
          .add(frame.up().mul(heightB-heightA)).normalized();
      var across = MagneticTrack.cross(frame.up(),axis).normalized();
      var up = MagneticTrack.cross(axis,across);
      var next = corners(point,up.mul(size),across.mul(size));
      if (previous != null) faces(out,previous,next,color, false, false);
      previous = next;
    }
  }

  static void dynamicMount(List<MagneticDecor.Part> out, Mount mount) {
    var profile = mount.profile;
    var face = mount.face;
    double size = profile.thickness()/2;
    if (mount.overhead && !mount.truss.equals(mount.elbow))
      prism(out,mount.truss,mount.elbow,mount.forward,size,size,profile.primary());
    var axis = face.position.sub(mount.start).normalized();
    var right = MagneticTrack.cross(mount.forward,axis).normalized();
    var f = MagneticTrack.cross(axis,right).normalized();
    var origin = mount.overhead ? mount.elbow : mount.truss;
    if (profile.style() == DynamicSupports.Style.TWIN) {
      for (int sign : new int[]{-1,1})
        column(out, origin.add(right.mul(size*.57*sign)), face, axis, f.mul(size),right.mul(size*.39),profile.primary());
    } else {
      var depth = f.mul(profile.style() == DynamicSupports.Style.BOX ? size : size*.7);
      column(out,origin,face,axis,depth,right.mul(size),profile.primary());
    }
    double width = switch (profile.mount()) { case PLATE -> 1.5; case FLANGE -> 1.8; case SOCKET -> 1.22; };
    double depth = switch (profile.mount()) { case PLATE -> .08; case FLANGE -> .13; case SOCKET -> .25; };
    prism(out,face.position,face.position.add(face.normal.mul(depth)),mount.forward,
        size*width,size*width,profile.secondary());
  }

  private static void column(List<MagneticDecor.Part> out,V3 origin,Hit face,V3 axis,V3 up,V3 across,int color) {
    var start = corners(origin,up,across);
    var end = new V3[4];
    for (int i=0;i<4;i++)
      end[i] = start[i].add(axis.mul(face.position.sub(start[i]).dot(face.normal)/axis.dot(face.normal)));
    faces(out,start,end,color,true,true);
  }

  private static Span span(MagneticTrack track,List<MagneticJunctionDeck> decks,MagneticApproach approach,RoadModule module) {
    double from = Math.max(module.from()*track.length,track.startMagnetic() ? 0 : approach.startClearance()+2);
    double to = Math.min(module.to()*track.length,track.endMagnetic() ? track.length : track.length-approach.endClearance()-2);
    for (var deck : decks) {
      double cut = deck.cut(track);
      if (cut < track.length*.5) from = Math.max(from,cut);
      else to = Math.min(to,cut);
    }
    return new Span(from,to);
  }

  private static double inset(double half) { return Math.max(.4,half-.64); }
  private static int bays(Span span,RoadModule module) {
    return Math.max(1,(int)Math.ceil((span.to-span.from)/module.spacing()));
  }
  private static double station(Span s,int i,int n) {
    return i == n ? s.to : s.from+(s.to-s.from)*i/n;
  }

  private static void chord(List<MagneticDecor.Part> out,MagneticTrack track,Frame a,Frame b,
      int side,double depth,int color,boolean first,boolean last) {
    double x0 = side*inset(track.widthAt(a.distance())*.5);
    double x1 = side*inset(track.widthAt(b.distance())*.5);
    var start = corners(a.point(x0,depth),a.up().mul(.11),a.right().mul(.14));
    var end = corners(b.point(x1,depth),b.up().mul(.11),b.right().mul(.14));
    faces(out,start,end,color,first,last);
  }

  /** Interpolate in the road's transported frame so a diagonal cannot shortcut a twist. */
  private static void brace(List<MagneticDecor.Part> out,MagneticTrack track,java.util.NavigableSet<Double> cuts,
      double from,double to,double sideA,double sideB,double heightA,double heightB,int color) {
    V3[] last = null;
    for (double d : cuts.subSet(from,true,to,true)) {
      var frame = track.at(d);
      double t = (d-from)/(to-from);
      var point = frame.point((sideA+(sideB-sideA)*t)*inset(track.widthAt(d)*.5),
          heightA+(heightB-heightA)*t);
      var axis = frame.forward().mul(to-from)
          .add(frame.right().mul((sideB-sideA)*inset(track.widthAt(d)*.5)))
          .add(frame.up().mul(heightB-heightA)).normalized();
      var across = MagneticTrack.cross(frame.up(),axis).normalized();
      var up = MagneticTrack.cross(axis,across);
      var next = corners(point,up.mul(.075),across.mul(.082));
      if (last != null) faces(out,last,next,color,false,false);
      last = next;
    }
  }

  private static void prism(List<MagneticDecor.Part> out,V3 a,V3 b,V3 basis,double u,double v,int color) {
    var run = b.sub(a);
    if (run.length() < .005) return;
    var axis = run.normalized();
    if (Math.abs(axis.dot(basis)) > .98) basis = Math.abs(axis.x()) > .8 ? new V3(0,0,1) : new V3(1,0,0);
    var across = MagneticTrack.cross(basis,axis).normalized();
    var up = MagneticTrack.cross(axis,across);
    faces(out,corners(a,up.mul(u),across.mul(v)),corners(b,up.mul(u),across.mul(v)),color,true,true);
  }

  private static V3[] corners(V3 center,V3 up,V3 across) {
    return new V3[]{center.add(up).add(across),center.add(up).sub(across),
        center.sub(up).sub(across),center.sub(up).add(across)};
  }

  private static void faces(List<MagneticDecor.Part> out,V3[] a,V3[] b,int color,boolean first,boolean last) {
    for (int i=0;i<4;i++) {
      int next = (i+1)%4;
      quad(out,a[i],a[next],b[next],b[i],color);
    }
    if (first) quad(out,a[3],a[2],a[1],a[0],color);
    if (last) quad(out,b[0],b[1],b[2],b[3],color);
  }

  private static void quad(List<MagneticDecor.Part> out,V3 a,V3 b,V3 c,V3 d,int color) {
    out.add(new MagneticDecor.Part(new Quad(a,b,c,d,0xff000000|color),false));
  }
}
