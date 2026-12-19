package dev.jonny.createroads.module;

import dev.jonny.createroads.collision.RoadCollisionRaster.Box;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public final class TunnelProfile {
  public static final String DEFAULT_TEXTURE = "minecraft:white_concrete";
  public static final int OPEN = Integer.MIN_VALUE;
  // One block's maximum horizontal grid overhang plus height allowance at an inclined portal.
  static final double BACKING = 1.50;
  private static final int CONCRETE = 0xffeeeeeb;

  private TunnelProfile() {}

  public record WallSpan(double from, double to, int left, int right) {
    public WallSpan {
      if (!Double.isFinite(from) || !Double.isFinite(to) || from < 0 || to > 1 || to <= from
          || left != OPEN && Math.abs((long)left)>4096 || right != OPEN && Math.abs((long)right)>4096)
        throw new IllegalArgumentException("Invalid retaining wall station.");
    }
  }

  public static boolean modern(RoadModule module) {
    return module != null && module.type().equals("tunnel") && switch (module.style()) {
      case STANDARD_TUNNEL, CUBED_TUNNEL, WALL_CUT, WALL_RETAINED -> true;
      default -> false;
    };
  }

  public static boolean retained(RoadModule module) {
    return modern(module) && module.style() == RoadModule.TunnelStyle.WALL_RETAINED;
  }

  public static boolean gallery(RoadModule module) {
    return modern(module) && module.style() == RoadModule.TunnelStyle.WALL_CUT;
  }

  public static void validate(RoadModule module) {
    if (!Set.of("true","false").contains(module.parameters().getOrDefault("roofSupports","false"))
        || !Double.isFinite(module.value("roofSpacing",8)) || module.value("roofSpacing",8)<2
        || module.value("roofSpacing",8)>64 || !Double.isFinite(module.value("roofColor",0xaeb2b8))
        || module.value("roofColor",0xaeb2b8)<0 || module.value("roofColor",0xaeb2b8)>0xffffff)
      throw new IllegalArgumentException("Invalid roof support settings.");
    if (!Set.of("LEFT","RIGHT","BOTH").contains(module.parameters().getOrDefault("cutSides","RIGHT")))
      throw new IllegalArgumentException("Invalid tunnel openings.");
    if (!module.piers().isEmpty()) throw new IllegalArgumentException("Tunnel cannot store pier foundations.");
    if (!retained(module) && module.height() != Math.rint(module.height()))
      throw new IllegalArgumentException("Choose a whole-block wall height.");
    double end = module.from();
    for (var span : module.cutWall()) {
      if (span.from()<end-1e-7 || span.to()>module.to()+1e-7)
        throw new IllegalArgumentException("Retaining wall stations overlap or exceed coverage.");
      end=span.to();
    }
  }

  public static boolean open(RoadModule module,int side) {
    String sides = module.parameters().getOrDefault("cutSides","RIGHT");
    return sides.equals("BOTH") || sides.equals(side>0?"LEFT":"RIGHT");
  }

  public static String texture(RoadModule module) {
    return module.parameters().getOrDefault("wallTexture",DEFAULT_TEXTURE);
  }

  public static boolean flat(RoadModule module) {
    return gallery(module) || module.style() == RoadModule.TunnelStyle.CUBED_TUNNEL;
  }

  private static double archRise(double half,double height) {
    return Math.min(height * .24, Math.max(.65,half*.48));
  }

  static List<V3> shell(RoadModule module,double half,boolean outside) {
    if (!flat(module)) return arch(half,module.height(),outside);
    double width=half+(outside?BACKING:0);
    double roof=module.height()+(outside?BACKING:0);
    return List.of(new V3(-width,-.04,0),new V3(-width,roof,0),
        new V3(width,roof,0),new V3(width,-.04,0));
  }

  private static List<V3> arch(double half,double height,boolean outside) {
    double width=half+(outside?BACKING:0), rise=archRise(half,height);
    double wall=height-rise;
    var result=new ArrayList<V3>();
    result.add(new V3(-width,-(outside?.5:.04),0));
    for(int i=0;i<=32;i++) {
      double angle=Math.PI*i/32;
      result.add(new V3(-width*Math.cos(angle),wall+(outside?BACKING:0)+rise*Math.sin(angle),0));
    }
    result.add(new V3(width,-(outside?.5:.04),0));
    return result;
  }

  public static double clearance(RoadModule module,double half,double lateral) {
    if (retained(module) || module==null) return 4.5;
    if (!modern(module)) return module.height();
    if (flat(module)) return module.height();
    double ratio=Math.clamp(lateral/Math.max(.01,half),-1,1);
    return module.height()-archRise(half,module.height())*(1-Math.sqrt(1-ratio*ratio));
  }

  static ModuleMeshBuilder.Mesh galleryOrWall(RoadModule module,RoadSpline road,
      List<JunctionMeshBuilder.Patch> patches,TunnelJunctionClipper clipper,Collection<RoadModule> modules) {
    var path=new RoadPath(road);
    var faces=new ArrayList<RoadMeshBuilder.Quad>();
    var collision=new ArrayList<Box>();
    double from=module.from()*path.length, to=module.to()*path.length;
    int steps=Math.max(1,(int)Math.ceil((to-from)/.65));
    if (retained(module)) {
      for (var span : module.cutWall()) {
        double lo=span.from*path.length, hi=span.to*path.length;
        int count=Math.max(1,(int)Math.ceil((hi-lo)/.65));
        for(int i=0;i<count;i++){
          var a=path.at(lo+(hi-lo)*i/count);
          var b=path.at(lo+(hi-lo)*(i+1)/count);
          if (!blocksShoulder(path,patches,a,b,1,0,.18))
            retainingPanel(faces,collision,path,a,b,1,span.left);
          if (!blocksShoulder(path,patches,a,b,-1,0,.18))
            retainingPanel(faces,collision,path,a,b,-1,span.right);
        }
      }
    } else {
      var junctions=FlatTunnelJunction.find(module,patches,modules);
      var piers = new HashMap<Integer,List<Double>>();
      for (int side : new int[]{-1,1})
        if (open(module,side)) piers.put(side,pierStations(module,path,patches,side));
      for(int i=0;i<steps;i++){
        var a=path.at(from+(to-from)*i/steps);
        var b=path.at(from+(to-from)*(i+1)/steps);
        var mid=path.at((a.distance()+b.distance())*.5);
        boolean mouth=patches.stream().anyMatch(p->p.appliesTo(road,mid));
        double halfA=path.half(a), halfB=path.half(b);
        double roof=module.height();
        if(junctions.isEmpty())
          galleryBeam(faces,collision,clipper,mid,mouth,a,b,-halfA-.34,halfA+.34,-halfB-.34,halfB+.34,
              roof,roof+BACKING,i==0,i==steps-1);
        else {
          var section=new ArrayList<RoadMeshBuilder.Quad>();
          ModuleMeshBuilder.beam(section,new ArrayList<>(),a,b,-halfA-.34,halfA+.34,-halfB-.34,halfB+.34,
              roof,roof+BACKING,CONCRETE,i==0,i==steps-1);
          List<RoadMeshBuilder.Quad> remaining=section;
          for(var join:junctions) remaining=join.trimCeiling(remaining);
          for(var face:remaining) {
            faces.add(face);
            ModuleMeshBuilder.bounds(collision,List.of(face.a(),face.b(),face.c(),face.d()));
          }
        }
        for(int side : new int[]{-1,1}){
          if (!open(module,side)) {
            galleryBeam(faces,collision,clipper,mid,mouth,a,b,side*halfA,side*(halfA+BACKING),side*halfB,side*(halfB+BACKING),
                -.22,roof+BACKING,i==0,i==steps-1);
          } else if (!blocksShoulder(path,patches,a,b,side,.03,.25)
              && !islandClearance(path,patches,mid,side,.14)) {
            // Low safety wall occupies the structural shoulder boundary.
            var stations=piers.get(side);
            double inset=Math.min(.02,(b.distance()-a.distance())*.25);
            var start=i==0&&!stations.isEmpty()&&Math.abs(stations.getFirst()-from)<1e-7?path.at(from+inset):a;
            var end=i==steps-1&&!stations.isEmpty()&&Math.abs(stations.getLast()-to)<1e-7?path.at(to-inset):b;
            double wa=path.half(start),wb=path.half(end);
            beam(faces,collision,start,end,side*(wa+.03),side*(wa+.25),side*(wb+.03),side*(wb+.25),-.10,.69);
          }
        }
      }
      junctions.forEach(join->join.addRoof(faces,collision));
      for(var join:junctions) if(join.owner && open(module,1)&&open(module,-1)
          && modules.stream().filter(m->m.type().equals("tunnel")&&join.patch.roads().contains(m.roads().getFirst()))
              .allMatch(m->gallery(m)&&open(m,1)&&open(m,-1)))
        for(var run:join.patch.exteriorRuns()) for(var edge:run) {
          var p=edge.a(); var q=edge.b();
          if (!join.patch.roundedDecorationEdge(p.lerp(q,.5))
              || join.patch.crosswalkLanding(p.lerp(q,.5)))continue;
          var lateral=new V3(q.z()-p.z(),0,p.x()-q.x()).normalized();
          if(join.patch.contains(p.lerp(q,.5).x()+lateral.x()*.1,
              p.lerp(q,.5).z()+lateral.z()*.1))lateral=lateral.mul(-1);
          var start=new RoadSpline.Sample(p.add(0,-RoadMeshBuilder.SURFACE_OFFSET,0),lateral,0,0,0,0);
          var end=new RoadSpline.Sample(q.add(0,-RoadMeshBuilder.SURFACE_OFFSET,0),lateral,0,0,0,0);
          beam(faces,collision,start,end,0,.20,0,.20,-.10,.69);
        }
      for(int side : new int[]{-1,1}) if(open(module,side))
        for(double d : piers.get(side)) {
          var a=path.at(Math.max(from,d-.32)); var b=path.at(Math.min(to,d+.32));
          beam(faces,collision,a,b,side*path.half(a),side*(path.half(a)+.62),
              side*path.half(b),side*(path.half(b)+.62),-.22,module.height()+.16);
        }
      roofSupports(module,path,patches,piers,faces,collision);
    }
    return new ModuleMeshBuilder.Mesh(faces,collision);
  }

  static List<Double> pierStations(RoadModule module,RoadPath path,
      List<JunctionMeshBuilder.Patch> patches,int side) {
    double from=module.from()*path.length,to=module.to()*path.length;
    int bays=Math.max(1,(int)Math.ceil((to-from)/7.5));
    double spacing=(to-from)/bays;
    var stations=new ArrayList<Double>();
    for(int i=0;i<=bays;i++) {
      double nominal=from+i*spacing;
      double low=Math.max(from,nominal-spacing*.5), high=Math.min(to,nominal+spacing*.5);
      for(int step=0;step<=Math.ceil(spacing/.25);step++) {
        double d=nominal+((step+1)/2)*.25*(step%2==0?-1:1);
        if(d<low-1e-7 || d>high+1e-7
            || !stations.isEmpty() && d-stations.getLast()<.64) continue;
        var a=path.at(Math.max(from,d-.32)); var b=path.at(Math.min(to,d+.32));
        if(!blocksShoulder(path,patches,a,b,side,0,.62)
            && !islandClearance(path,patches,path.at(d),side,.31)
            && !islandClearance(path,patches,a,side,.31)
            && !islandClearance(path,patches,b,side,.31)) {
          stations.add(d);
          break;
        }
      }
    }
    return stations;
  }

  private static boolean islandClearance(RoadPath path,List<JunctionMeshBuilder.Patch> patches,
      RoadSpline.Sample sample,int side,double width) {
    var point=RoadMeshBuilder.edge(sample,side*(path.half(sample)+width),0);
    return patches.stream().anyMatch(p->p.isIntersection()&&p.appliesTo(path.road,sample)
        &&(p.roundedDecorationEdge(point)||p.crosswalkLanding(point)
            || p.contains(point.x(),point.z())));
  }

  private static boolean blocksShoulder(RoadPath path,List<JunctionMeshBuilder.Patch> patches,
      RoadSpline.Sample a,RoadSpline.Sample b,int side,double inner,double outer) {
    if(patches.isEmpty()) return false;
    var mid=path.at((a.distance()+b.distance())*.5);
    double wa=path.half(a),wb=path.half(b);
    return patches.stream().anyMatch(p->p.blocksStructure(path.road,mid,
        RoadMeshBuilder.edge(a,side*(wa+inner),0),RoadMeshBuilder.edge(b,side*(wb+inner),0),
        RoadMeshBuilder.edge(b,side*(wb+outer),0),RoadMeshBuilder.edge(a,side*(wa+outer),0)));
  }

  private static void galleryBeam(List<RoadMeshBuilder.Quad> faces,List<Box> boxes,
      TunnelJunctionClipper clipper,RoadSpline.Sample sample,boolean mouth,RoadSpline.Sample a,RoadSpline.Sample b,
      double ax,double ay,double bx,double by,double low,double high,boolean start,boolean end){
    if(!mouth||clipper==null){
      ModuleMeshBuilder.beam(faces,boxes,a,b,Math.min(ax,ay),Math.max(ax,ay),Math.min(bx,by),Math.max(bx,by),
          low,high,CONCRETE,start,end);
      return;
    }
    var original=new ArrayList<RoadMeshBuilder.Quad>();
    ModuleMeshBuilder.beam(original,new ArrayList<>(),a,b,Math.min(ax,ay),Math.max(ax,ay),Math.min(bx,by),Math.max(bx,by),
        low,high,CONCRETE,start,end);
    for(var face:original) for(var piece:clipper.outside(face,sample,false)){
      faces.add(piece);
      ModuleMeshBuilder.bounds(boxes,List.of(piece.a(),piece.b(),piece.c(),piece.d()));
    }
  }

  private static void beam(List<RoadMeshBuilder.Quad> faces,List<Box> collision,RoadSpline.Sample a,RoadSpline.Sample b,
      double ax,double ay,double bx,double by,double low,double high){
    ModuleMeshBuilder.beam(faces,collision,a,b,Math.min(ax,ay),Math.max(ax,ay),Math.min(bx,by),Math.max(bx,by),low,high,CONCRETE);
  }

  static void roofSupports(RoadModule shell,RoadPath path,List<JunctionMeshBuilder.Patch> patches,
      Map<Integer,List<Double>> piers,List<RoadMeshBuilder.Quad> faces,List<Box> collision) {
    if(!modern(shell)||retained(shell)||!shell.enclosed()
        ||!Boolean.parseBoolean(shell.parameters().getOrDefault("roofSupports","false")))return;
    double from=shell.from()*path.length,to=shell.to()*path.length, spacing=shell.value("roofSpacing",8);
    List<Double> stations=new ArrayList<>();
    if(gallery(shell)&&!piers.isEmpty()) {
      stations.addAll(piers.getOrDefault(-1,piers.getOrDefault(1,List.of())));
    } else {
      for(double d=from+Math.min(spacing*.5,(to-from)*.5);d<to;d+=spacing)stations.add(d);
    }
    double last=Double.NEGATIVE_INFINITY;
    int color=0xff000000|(int)shell.value("roofColor",0xaeb2b8);
    for(double left:stations) {
      if(left-last<spacing*.75)continue;
      double right=left;
      if(piers.size()==2) {
        right=piers.get(1).stream().min(Comparator.comparingDouble(d->Math.abs(d-left))).orElse(Double.NaN);
        if(!Double.isFinite(right)||Math.abs(right-left)>2)continue;
      }
      var middle=path.at((left+right)*.5);
      if(patches.stream().anyMatch(p->p.isIntersection()&&p.contains(middle.position().x(),middle.position().z())))
        continue;
      int slices=flat(shell)?1:32;
      double drop=shell.height()<=3?.006:.18;
      for(int i=0;i<slices;i++) {
        double f0=(double)i/slices,f1=(double)(i+1)/slices;
        var a=roofPoint(shell,path,from,to,left,right,f0,-.14,drop);
        var b=roofPoint(shell,path,from,to,left,right,f1,-.14,drop);
        var c=roofPoint(shell,path,from,to,left,right,f1,.14,drop);
        var d=roofPoint(shell,path,from,to,left,right,f0,.14,drop);
        faces.add(new RoadMeshBuilder.Quad(a,b,c,d,color));
        var up=new V3(0,.24,0);
        faces.add(new RoadMeshBuilder.Quad(b,a,a.add(up),b.add(up),color));
        faces.add(new RoadMeshBuilder.Quad(d,c,c.add(up),d.add(up),color));
        if(shell.height()>3)ModuleMeshBuilder.bounds(collision,List.of(a,b,c,d,a.add(up),b.add(up),c.add(up),d.add(up)));
      }
      last=left;
    }
  }

  private static V3 roofPoint(RoadModule shell,RoadPath path,double from,double to,double left,double right,
      double f,double along,double drop) {
    var at=path.at(Math.clamp(left+(right-left)*f+along,from,to));
    double half=path.half(at),x=flat(shell)?half*(2*f-1):-half*Math.cos(Math.PI*f);
    return RoadMeshBuilder.edge(at,x,clearance(shell,half,x)-drop);
  }

  private static void retainingPanel(List<RoadMeshBuilder.Quad> faces,List<Box> collision,RoadPath path,
      RoadSpline.Sample a,RoadSpline.Sample b,int side,int top){
    if(top==OPEN)return;
    var p=RoadMeshBuilder.edge(a,side*path.half(a),0);
    var q=RoadMeshBuilder.edge(b,side*path.half(b),0);
    double cap=top-.016;
    if(cap<=Math.min(p.y(),q.y())+.014)return;
    if(p.y()>=cap-.014 || q.y()>=cap-.014) {
      double t=(cap-.014-p.y())/(q.y()-p.y());
      var edge=path.at(a.distance()+(b.distance()-a.distance())*t);
      if(p.y()>q.y()) a=edge;
      else b=edge;
      p=RoadMeshBuilder.edge(a,side*path.half(a),0);
      q=RoadMeshBuilder.edge(b,side*path.half(b),0);
    }
    var upperP=new V3(p.x(),top-.016,p.z()); var upperQ=new V3(q.x(),top-.016,q.z());
    var r=RoadMeshBuilder.edge(b,side*(path.half(b)+BACKING),0);
    var s=RoadMeshBuilder.edge(a,side*(path.half(a)+BACKING),0);
    faces.add(side>0?new RoadMeshBuilder.Quad(p,q,upperQ,upperP,CONCRETE):
        new RoadMeshBuilder.Quad(q,p,upperP,upperQ,CONCRETE));
    var backR=new V3(r.x(),top-.09,r.z()); var backS=new V3(s.x(),top-.09,s.z());
    faces.add(side>0?new RoadMeshBuilder.Quad(upperP,upperQ,backR,backS,CONCRETE):
        new RoadMeshBuilder.Quad(upperQ,upperP,backS,backR,CONCRETE));
    ModuleMeshBuilder.bounds(collision,List.of(p,q,upperP,upperQ));
  }

  public static List<WallSpan> survey(Level level,RoadSpline road,double from,double to,Set<BlockPos> removed) {
    var path=new RoadPath(road);
    double length=(to-from)*path.length;
    int count=Math.max(1,(int)Math.ceil(length));
    if(count>2048)throw new IllegalArgumentException("Split long retaining walls into spans of up to 2048 blocks.");
    var result=new ArrayList<WallSpan>();
    for(int i=0;i<count;i++){
      double a=from+(to-from)*i/count, b=from+(to-from)*(i+1)/count;
      var sample=path.at((a+b)*.5*path.length);
      int left=top(level,path,sample,1,removed), right=top(level,path,sample,-1,removed);
      // Check around column steps and the actual portals before leaving a cell unlined.
      for(double at:new double[]{i==0?a:a+(b-a)*.16,i==count-1?b:b-(b-a)*.16}) {
        if(left!=OPEN&&right!=OPEN)break;
        var neighbor=path.at(at*path.length);
        if(left==OPEN)left=top(level,path,neighbor,1,removed);
        if(right==OPEN)right=top(level,path,neighbor,-1,removed);
      }
      if(left==OPEN&&right==OPEN) continue;
      if(!result.isEmpty()){
        var previous=result.getLast();
        if(previous.to==a&&previous.left==left&&previous.right==right) {
          result.set(result.size()-1,new WallSpan(previous.from,b,left,right));
          continue;
        }
      }
      result.add(new WallSpan(a,b,left,right));
    }
    return List.copyOf(result);
  }

  private static int top(Level level,RoadPath path,RoadSpline.Sample station,int side,Set<BlockPos> removed){
    double half=path.half(station);
    var edge=RoadMeshBuilder.edge(station,half*side,0);
    int start=(int)Math.floor(edge.y()+.01);
    var tested=new HashSet<BlockPos>();
    for(double offset=.10;offset<=2.25;offset+=.20) {
      var p=RoadMeshBuilder.edge(station,(half+offset)*side,0);
      int x=(int)Math.floor(p.x()),z=(int)Math.floor(p.z()),y=start;
      if(!tested.add(new BlockPos(x,start,z)))continue;
      for (;y<level.getMaxBuildHeight();y++){
        var pos=new BlockPos(x,y,z);
        if(!level.hasChunkAt(pos)||removed.contains(pos))break;
        BlockState state=level.getBlockState(pos);
        if(!state.isCollisionShapeFullBlock(level,pos)||state.hasBlockEntity())break;
      }
      if(y>edge.y()+.04)return y;
    }
    return OPEN;
  }
}
