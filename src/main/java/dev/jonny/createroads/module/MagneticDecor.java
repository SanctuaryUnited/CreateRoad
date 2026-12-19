package dev.jonny.createroads.module;

import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadMeshBuilder.Quad;
import java.util.*;
import java.util.function.DoublePredicate;

/** Edge attachments in the magnetic road's transported frame. */
public final class MagneticDecor {
  private MagneticDecor() {}

  public static final double BARRIER_HEIGHT = .9;
  private static final double BARRIER_WIDTH = .18;
  private static final double BARRIER_OFFSET = .145;

  public record Part(Quad face, boolean emissive, Wall wall, boolean streetlight) {
    public Part(Quad face, boolean emissive, Wall wall) { this(face, emissive, wall, false); }
    public Part(Quad face, boolean emissive) { this(face, emissive, null); }
  }

  public record Wall(Frame a,Frame b,double xa,double xb,double wa,double wb,double ha,double hb) {
    public Wall(Frame a,Frame b,double xa,double xb) {
      this(a,b,xa,xb,BARRIER_WIDTH,BARRIER_WIDTH,BARRIER_HEIGHT,BARRIER_HEIGHT);
    }

    public List<V3> vertices() {
      return List.of(a.point(xa-wa,0),a.point(xa+wa,0),a.point(xa+wa,ha),a.point(xa-wa,ha),
          b.point(xb-wb,0),b.point(xb+wb,0),b.point(xb+wb,hb),b.point(xb-wb,hb));
    }
  }

  public static boolean covers(RoadModule layer,double unit,int side) {
    return !layer.side().equals(side < 0 ? "LEFT" : "RIGHT")
        && unit >= layer.from() && unit <= layer.to();
  }

  public static List<RoadModule> edgeSelection(List<RoadModule> layers,double unit,int side) {
    var covered = layers.stream().filter(layer -> covers(layer,unit,side)).toList();
    if (covered.stream().noneMatch(layer -> layer.type().equals("barrier"))) return covered;
    return covered.stream().filter(layer -> !layer.type().equals("guardrail")).toList();
  }

  public static List<Part> build(MagneticTrack track, RoadModule module, DoublePredicate open) {
    return build(track, module, List.of(), open);
  }

  public static List<Part> build(MagneticTrack track, RoadModule module, List<Double> cuts,
      DoublePredicate open) {
    return build(track,module,cuts,open,(station,side) -> false,false);
  }

  public static List<Part> build(MagneticTrack track, RoadModule module, List<Double> cuts,
      DoublePredicate open, java.util.function.BiPredicate<Double,Integer> continues, boolean conventional) {
    return build(track,module,cuts,(station,side) -> open.test(station),continues,conventional);
  }

  public static List<Part> build(MagneticTrack track,RoadModule module,List<Double> cuts,
      java.util.function.BiPredicate<Double,Integer> open,java.util.function.BiPredicate<Double,Integer> continues,
      boolean conventional) {
    return build(track,module,cuts,open,continues,
        station -> conventional ? 0 : 1,(d,side) -> alignedEdge(track,track.at(d),side));
  }

  public static List<Part> build(MagneticTrack track,RoadModule module,List<Double> cuts,
      java.util.function.BiPredicate<Double,Integer> open,java.util.function.BiPredicate<Double,Integer> continues,
      java.util.function.DoubleUnaryOperator magneticBlend,
      java.util.function.ToDoubleBiFunction<Double,Integer> edgePosition) {
    return build(track,module,cuts,open,continues,magneticBlend,edgePosition,null);
  }

  public static List<Part> build(MagneticTrack track,RoadModule module,List<Double> cuts,
      java.util.function.BiPredicate<Double,Integer> open,java.util.function.BiPredicate<Double,Integer> continues,
      java.util.function.DoubleUnaryOperator magneticBlend,
      java.util.function.ToDoubleBiFunction<Double,Integer> edgePosition,
      java.util.function.Consumer<RoadLightMeshBuilder.Light> emitter) {
    if(!module.enabled())return List.of();
    var originalEdge=edgePosition;
    edgePosition=(at,side)->originalEdge.applyAsDouble(at,side)+side*module.edgeOffset();
    var faces = new ArrayList<Part>();
    double from = track.length * module.from(), to = track.length * module.to();
    int base = (int) module.value("color", 0x617588);
    int lens = (int) module.value("secondaryColor", 0x46e7f3);
    double height = height(module);
    for (int side : new int[] {-1, 1}) {
      if (module.side().equals(side < 0 ? "LEFT" : "RIGHT")) continue;
      if (continuous(module)) {
        // Include authored ends and the render-frame stations so no span shortcuts a twist.
        var stations = new TreeSet<Double>(List.of(from, to));
        for (var frame : track.frames)
          if (frame.distance() > from && frame.distance() < to) stations.add(frame.distance());
        for (double cut : cuts)
          if (cut > from && cut < to) stations.add(cut);
        var decks = stations.stream().map(track::at).toList();
        boolean guardrail = module.type().equals("guardrail");
        boolean barrier = module.type().equals("barrier");
        boolean previous = false;
        for (int i = 1; i <= decks.size(); i++) {
          Frame a = decks.get(i - 1);
          Frame b = i < decks.size() ? decks.get(i) : a;
          boolean visible = i < decks.size() && !open.test((a.distance() + b.distance()) * .5,side);
          double blendA = magneticBlend.applyAsDouble(a.distance());
          double blendB = magneticBlend.applyAsDouble(b.distance());
          boolean connects = continues.test(a.distance(),side);
          if (guardrail && visible != previous && !connects)
            terminal(faces,track,a,side,module,base,visible,edgePosition);
          if (barrier && visible != previous && !connects)
            end(faces,a,edgePosition.applyAsDouble(a.distance(),side),mix(.12,BARRIER_WIDTH,blendA),0,
                mix(1.1,BARRIER_HEIGHT,blendA),base,false,!visible);
          if (visible && barrier)
            barrier(faces,a,b,edgePosition.applyAsDouble(a.distance(),side),edgePosition.applyAsDouble(b.distance(),side),base,lens,blendA,blendB);
          else if (visible && guardrail)
            guardrail(faces,a,b,edgePosition.applyAsDouble(a.distance(),side),edgePosition.applyAsDouble(b.distance(),side),module,base,lens,
                blendA,blendB);
          else if (visible) rail(faces,a,b,edge(track,a,side),edge(track,b,side),height,base,lens);
          previous = visible;
        }
        if (!barrier && !module.type().equals("sidewalk")) {
          double spacing = module.spacing();
          int count = Math.max(1,(int)Math.ceil((to-from)/spacing));
          for (int i=0;i<=count;i++) {
            double at = from + (to-from)*i/count;
            if (open.test(at,side) || guardrail && (i == 0 || i == count)) continue;
            var a = track.at(Math.max(from,at-.105));
            var b = track.at(Math.min(to,at+.105));
            double xa = guardrail ? edgePosition.applyAsDouble(a.distance(),side) : edge(track,a,side)-side*.10;
            double xb = guardrail ? edgePosition.applyAsDouble(b.distance(),side) : edge(track,b,side)-side*.10;
            double post = guardrail ? railBottom(module)+.04 : height*.60;
            double width = guardrail ? .076 : .125;
            beam(faces,a,b,xa,xb,width,-.14,post,base,false);
            end(faces,a,xa,width,-.14,post,base,false,false);
            end(faces,b,xb,width,-.14,post,base,false,true);
          }
        }
        continue;
      }
      double start=module.type().equals("street_light")?from+Math.min(module.spacing()*.5,(to-from)*.5):from;
      for (double at = start; at <= to + 1e-6; at += module.spacing()) {
        if (open.test(at,side)) continue;
        Frame frame = track.at(at);
        double x = edge(track, frame, side);
        if(emitter==null)fixture(faces,module,frame,x,side,base,lens);
        else if(module.type().equals("street_light"))
          emitter.accept(new RoadLightMeshBuilder.Light(frame.point(x-side*.98,module.height()-.50),module.brightness()));
      }
    }
    return List.copyOf(faces);
  }

  private static double alignedEdge(MagneticTrack track,Frame frame,int side) {
    return side * (track.widthAt(frame.distance())*.5 - .15);
  }

  private static boolean steel(RoadModule module) {
    return module.decorationStyle().equals("STEEL") || module.woodenPosts();
  }

  private static double railBottom(RoadModule module) { return steel(module) ? .7 : .18; }
  private static double railTop(RoadModule module) { return steel(module) ? .92 : 1.1; }

  private static void guardrail(List<Part> out,Frame a,Frame b,double x,double y,RoadModule module,
      int base,int lens,double blendA,double blendB) {
    double lo = railBottom(module), hi = railTop(module);
    double low = lo+(hi-lo)*.32;
    panel(out,a,b,x,y,.12,.12,base,lens,
        new double[]{lo,low,low+(hi-lo)*.46*blendA,hi},
        new double[]{lo,low,low+(hi-lo)*.46*blendB,hi});
  }

  private static void terminal(List<Part> faces, MagneticTrack track, Frame end, int side,
      RoadModule module, int color, boolean first, java.util.function.ToDoubleBiFunction<Double,Integer> edgePosition) {
    double x = edgePosition.applyAsDouble(end.distance(),side);
    var post = track.at(end.distance()+(first ? .12 : -.12));
    double px = edgePosition.applyAsDouble(post.distance(),side);
    box(faces,post,px,.105,.10,-.14,railBottom(module)+.04,color,false);
    end(faces,end,x,.12,railBottom(module),railTop(module),color,false,!first);
  }

  private static double mix(double from,double to,double blend) { return from+(to-from)*blend; }

  /** Places the same authored décor on the open perimeter of a shared deck. */
  public static List<Part> perimeter(RoadModule module, Frame a, Frame b, boolean fixtureHere) {
    var faces = new ArrayList<Part>();
    int base = (int) module.value("color", 0x617588);
    int lens = (int) module.value("secondaryColor", 0x46e7f3);
    if (module.type().equals("barrier")) {
      if (!a.position().equals(b.position())) {
        int winding = a.position().sub(b.position()).dot(a.forward()) <= 0 ? 1 : -1;
        if (winding < 0) { var reverse = a; a = b; b = reverse; }
        barrier(faces,a,b,BARRIER_OFFSET,BARRIER_OFFSET,base,lens);
      }
    } else if (module.type().equals("guardrail") && continuous(module)) {
      if (!a.position().equals(b.position())) guardrail(faces,a,b,-.15,-.15,module,base,lens,1,1);
      if (fixtureHere) box(faces,a,-.15,.076,.105,-.14,railBottom(module)+.04,base,false);
    } else if (continuous(module)) {
      double height = height(module);
      if (!a.position().equals(b.position())) rail(faces,a,b,.19,.19,height,base,lens);
      if (fixtureHere && !module.type().equals("sidewalk"))
        box(faces,a,.09,.125,.105,-.14,height*.42,base,false);
    } else if (fixtureHere) {
      fixture(faces,module,a,.19,1,base,lens);
    }
    return faces;
  }

  public static Part perimeterBarrierCap(RoadModule module,Frame frame,boolean last) {
    var out = new ArrayList<Part>(1);
    barrierCap(out,frame,BARRIER_OFFSET,(int)module.value("color",0x617588),last);
    return out.getFirst();
  }

  private static void barrierCap(List<Part> out,Frame frame,double x,int color,boolean last) {
    end(out,frame,x,BARRIER_WIDTH,0,BARRIER_HEIGHT,color,false,last);
  }

  private static void barrier(List<Part> out,Frame a,Frame b,double xa,double xb,int color,int led) {
    barrier(out,a,b,xa,xb,color,led,1,1);
  }

  private static void barrier(List<Part> out,Frame a,Frame b,double xa,double xb,int color,int led,
      double blendA,double blendB) {
    double wa = mix(.12,BARRIER_WIDTH,blendA), wb = mix(.12,BARRIER_WIDTH,blendB);
    double ha = mix(1.1,BARRIER_HEIGHT,blendA), hb = mix(1.1,BARRIER_HEIGHT,blendB);
    int first = out.size();
    panel(out,a,b,xa,xb,wa,wb,color,led,
        new double[]{0,.25,.25+.06*blendA,ha-.22,ha-.22+.075*blendA,ha},
        new double[]{0,.25,.25+.06*blendB,hb-.22,hb-.22+.075*blendB,hb});
    out.set(first,new Part(out.get(first).face(),false,new Wall(a,b,xa,xb,wa,wb,ha,hb)));
  }

  /** Emit one steel or luminous face per band. Each band shares its edges with its neighbors. */
  private static void panel(List<Part> out,Frame a,Frame b,double xa,double xb,double wa,double wb,
      int steel,int light,double[] heightsA,double[] heightsB) {
    int end = heightsA.length-1;
    quad(out,a.point(xa-wa,heightsA[end]),b.point(xb-wb,heightsB[end]),
        b.point(xb+wb,heightsB[end]),a.point(xa+wa,heightsA[end]),steel,false);
    quad(out,a.point(xa+wa,heightsA[0]),b.point(xb+wb,heightsB[0]),
        b.point(xb-wb,heightsB[0]),a.point(xa-wa,heightsA[0]),steel,false);
    for (int side : new int[]{-1,1}) {
      double x = xa+side*wa, y = xb+side*wb;
      for (int i=1;i<=end;i++) {
        if (heightsA[i]==heightsA[i-1] && heightsB[i]==heightsB[i-1]) continue;
        boolean lit = i%2==0;
        var p=a.point(x,heightsA[i]);
        var q=b.point(y,heightsB[i]);
        var r=b.point(y,heightsB[i-1]);
        var t=a.point(x,heightsA[i-1]);
        quad(out,p,side>0?q:t,r,side>0?t:q,lit?light:steel,lit);
      }
    }
  }

  private static boolean continuous(RoadModule module) {
    return switch (module.type()) {
      case "guardrail" -> !module.decorationStyle().equals("BOLLARD");
      case "barrier", "fence", "sidewalk" -> true;
      default -> false;
    };
  }

  private static double height(RoadModule module) {
    return switch (module.type()) {
      case "barrier" -> BARRIER_HEIGHT;
      case "fence" -> 1.2;
      case "sidewalk" -> .1;
      default -> .57;
    };
  }

  private static void rail(List<Part> faces, Frame a, Frame b, double xa, double xb,
      double height, int base, int lens) {
    beam(faces,a,b,xa,xb,.14,height*.4,height,base,false);
    beam(faces,a,b,xa,xb,.154,height*.68,height*.81,lens,true);
  }

  private static void fixture(List<Part> faces, RoadModule module, Frame frame, double x,
      int side, int base, int lens) {
    switch (module.type()) {
      case "street_light" -> {
        double h = module.height();
        box(faces, frame, x - side * .12, .27, .24, -.10, .15, base, false);
        box(faces, frame, x, .105, .13, .15, h, base, false);
        box(faces, frame, x - side * .52, .63, .19, h - .13, h + .10, base, false);
        var lensFaces = new ArrayList<Part>(6);
        box(lensFaces, frame, x - side * .98, .16, .145, h - .145, h - .129, lens, true);
        for (var part : lensFaces) faces.add(new Part(part.face(), true, null, true));
      }
      case "road_sign" -> {
        box(faces, frame, x, .11, .13, 0, .95, base, false);
        box(faces, frame, x, .23, .49, .84, 1.43, base, false);
        box(faces, frame, x - side * .245, .018, .40, 1.01, 1.28, lens, true);
      }
      default -> {
        box(faces, frame, x, .20, .21, -.38, .44, base, false);
        box(faces, frame, x, .21, .22, .29, .39, lens, true);
      }
    }
  }

  static double edge(MagneticTrack track, Frame frame, int side) {
    return side * (track.widthAt(frame.distance()) * .5 + .19);
  }

  private static void box(List<Part> faces, Frame f, double x, double width, double depth,
      double low, double high, int color, boolean emit) {
    V3 axis = f.forward().mul(depth);
    var a = new Frame(f.position().sub(axis), f.forward(), f.right(), f.up(), f.distance());
    var b = new Frame(f.position().add(axis), f.forward(), f.right(), f.up(), f.distance());
    beam(faces, a, b, x, x, width, low, high, color, emit);
    end(faces, a, x, width, low, high, color, emit, false);
    end(faces, b, x, width, low, high, color, emit, true);
  }

  private static void end(List<Part> faces, Frame f, double x, double width,
      double low, double high, int color, boolean emit, boolean last) {
    var a = f.point(x-width,low);
    var b = f.point(x+width,low);
    var c = f.point(x+width,high);
    var d = f.point(x-width,high);
    quad(faces,a,last ? b : d,c,last ? d : b,color,emit);
  }

  private static void beam(List<Part> faces, Frame a, Frame b, double xa, double xb,
      double width, double low, double high, int color, boolean emit) {
    beam(faces,a,b,xa,xb,width,width,low,low,high,high,color,emit);
  }

  private static void beam(List<Part> faces,Frame a,Frame b,double xa,double xb,double wa,double wb,
      double lowA,double lowB,double highA,double highB,int color,boolean emit) {
    quad(faces,a.point(xa-wa,highA),b.point(xb-wb,highB),
        b.point(xb+wb,highB),a.point(xa+wa,highA),color,emit);
    quad(faces,a.point(xa+wa,lowA),b.point(xb+wb,lowB),
        b.point(xb-wb,lowB),a.point(xa-wa,lowA),color,emit);
    for (int side : new int[] {-1,1}) {
      double l = xa + side*wa, r = xb + side*wb;
      var p = a.point(l,highA);
      var q = b.point(r,highB);
      var t = b.point(r,lowB);
      var s = a.point(l,lowA);
      quad(faces,p,side>0 ? q : s,t,side>0 ? s : q,color,emit);
    }
  }

  private static void quad(List<Part> faces, V3 a, V3 b, V3 c, V3 d, int color, boolean emit) {
    faces.add(new Part(new Quad(a,b,c,d,0xff000000 | color), emit));
  }
}
