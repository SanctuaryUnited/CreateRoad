package dev.jonny.createroads.magnetic;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;

public final class MagneticMeshExport {
  private static boolean legacyCork;
  private static boolean referenceOnly;
  private static final UUID OWNER = new UUID(0, 42);
  private static int nextId;
  private static UUID id() {
    return new UUID(0, ++nextId);
  }

  private static MagneticTrack.Port port(int x, int y, int z, Direction mount, V3 tangent,
      int roll, boolean magnetic) {
    MagneticTrack.Port best = null;
    double score = -Double.MAX_VALUE;
    for (int yaw=0;yaw<360;yaw+=15) {
      var port = new MagneticTrack.Port(new BlockPos(x,y,z),mount,yaw,0,roll,magnetic);
      double match = port.heading().dot(tangent.normalized());
      if (match > score) {
        best = port;
        score = match;
      }
    }
    if (score < .98) throw new AssertionError("Unaligned mount " + mount + " / " + tangent);
    return best;
  }

  private static MagneticTrack link(MagneticTrack.Port a, MagneticTrack.Port b, double width,
      MagneticTrack.Style style) {
    return new MagneticTrack(id(), OWNER, a, b, width, style, null, null, 0, 0, 1);
  }


  private static MagneticTrack[] helix(int handed,int grade,MagneticTrack.Style style) {
    var ports = new ArrayList<MagneticTrack.Port>();
    for (int i=0;i<=4;i++) {
      double theta = i*Math.PI/2;
      var tangent = new V3(-Math.sin(theta),grade*.26,handed*Math.cos(theta)).normalized();
      int x=(int)Math.round(18*Math.cos(theta)), z=(int)Math.round(handed*18*Math.sin(theta));
      int y=32+grade*i*7;
      MagneticTrack.Port best=null;
      double score=-1;
      for (int yaw=0;yaw<360;yaw+=15) {
        var candidate = new MagneticTrack.Port(new BlockPos(x,y,z),Direction.UP,yaw,grade*15,i*handed*90,true);
        double match=candidate.heading().dot(tangent);
        if (match>score) {best=candidate;score=match;}
      }
      ports.add(best);
    }
    var spans=new ArrayList<MagneticTrack>();
    var first=ports.getFirst();
    var last=ports.getLast();
    var entry=new MagneticTrack.Port(new BlockPos(18,32-grade*3,-handed*10),Direction.UP,
        first.yaw(),first.pitch(),first.roll(),true);
    var exit=new MagneticTrack.Port(new BlockPos(18,32+grade*31,handed*10),Direction.UP,
        last.yaw(),last.pitch(),last.roll(),true);
    spans.add(link(entry,first,7,style));
    for (int i=1;i<ports.size();i++) spans.add(link(ports.get(i-1),ports.get(i),7,style));
    spans.add(link(last,exit,7,style));
    return spans.toArray(MagneticTrack[]::new);
  }

  private static void magnetic(String key, MagneticTrack... tracks) throws Exception {
    var indexed = new LinkedHashMap<UUID,MagneticTrack>();
    for (var track:tracks) indexed.put(track.id,track);
    var graph=new MagneticJunctions(indexed);
    int total=0;
    double milliseconds=0;
    Files.createDirectories(Path.of("renders"));
    try (var csv=Files.newBufferedWriter(Path.of("renders",key+".csv"));
         var paths=Files.newBufferedWriter(Path.of("renders",key+"-lanes.csv"))) {
      for (var track:tracks) {
        MagneticGeometry.validateSpan(track);
        var exits=graph.from(track);
        var decks=graph.decks(track);
        long startTime=System.nanoTime();
        var faces=MagneticDeckMesh.networkMesh(track,exits,decks,(sign,exit)->graph.turnout(track,sign,exit));
        milliseconds += (System.nanoTime()-startTime)/1e6;
        for (var f:faces) {
          csv.write("Magnetic link " + track.id.getLeastSignificantBits() + ","+f.material()+","+f.rgb());
          for (var v:List.of(f.a(),f.b(),f.c(),f.d())) csv.write(","+v.x()+","+v.y()+","+v.z());
          for (var uv:f.uv()) csv.write(","+uv.u()+","+uv.v());
          csv.newLine();
        }
        for (int lane=0;lane<track.style.maxLanes();lane++) {
          for (var section:MagneticDeckOverlap.deckFrames(track,graph.from(track))) {
            double at=section.distance();
            if (track.laneEdge(lane+1,at)-track.laneEdge(lane,at) < .05) continue;
            var v=track.laneCenter(lane,at).add(section.up().mul(.10));
            paths.write(track.id.getLeastSignificantBits()+":"+lane+","+v.x()+","+v.y()+","+v.z());
            paths.newLine();
          }
        }
        for (var exit:graph.from(track)) {
          if (track.id.compareTo(exit.track().id)>=0) continue;
          int sign=exit.station()==0?-1:1;
          var turnout=graph.turnout(track,sign,exit);
          if (turnout==null) continue;
          for (var frame:turnout.frames()) {
            var v=frame.point(0,.15);
            paths.write("turn-"+track.id.getLeastSignificantBits()+"-"+exit.track().id.getLeastSignificantBits()
                +","+v.x()+","+v.y()+","+v.z());
            paths.newLine();
          }
        }
        total+=faces.size();
      }
    }
    if (key.equals("wall-fork") && graph.decks(tracks[0]).isEmpty()) throw new AssertionError("Missing wall deck");
    System.out.printf(Locale.ROOT,"%s: %d faces, %d sampled frames, %.2f ms mesh generation%n",key,total,
        Arrays.stream(tracks).mapToInt(t->t.frames.size()).sum(),milliseconds);
  }

  public static void main(String[] args) throws Exception {
    referenceOnly=Arrays.asList(args).contains("reference");
    legacyCork=Arrays.asList(args).contains("legacy-cork");
    var S = new V3(0,0,1);
    var N = new V3(0,0,-1);
    var U = new V3(0,1,0);
    var D = new V3(0,-1,0);
    var E = new V3(1,0,0);
    var two = new MagneticTrack.Style(2,-1,true,null,false);
    var single = MagneticTrack.Style.DEFAULT;
    magnetic("reference",link(port(0,0,-13,Direction.UP,S,0,true),
        port(0,0,13,Direction.UP,S,0,true),10.5,new MagneticTrack.Style(3,-1,true,null,false)));
    if (referenceOnly) return;
    magnetic("transition",
        link(port(0,0,-17,Direction.UP,S,0,false),port(0,0,17,Direction.UP,S,0,true),8,two));
    magnetic("boost",
        link(port(0,0,-17,Direction.UP,S,0,true),port(0,0,17,Direction.UP,S,0,true),12,
            new MagneticTrack.Style(3,-1,true,new MagneticTrack.Boost(.30,.67,1),false)));
    var topWall = port(0,22,13,Direction.NORTH,U,0,true);
    var ceiling = port(0,34,1,Direction.DOWN,N,0,true);
    var invertedLights = new RoadModule(id(),"street_light",List.of(OWNER),Map.of(
        "side","LEFT","height","3","spacing","8","secondaryColor","11465471"));
    var reduce = new MagneticTrack.Style(2,-1,true,null,false,1,1,30,List.of(invertedLights));
    magnetic("quarter-pipe",
        link(topWall,ceiling,7,two),
        link(ceiling,port(0,34,-29,Direction.DOWN,N,0,true),7,reduce));
    magnetic("wall-drop",
        link(port(0,28,0,Direction.WEST,D,0,true),port(0,8,0,Direction.WEST,D,0,true),5,single),
        link(port(0,8,0,Direction.WEST,D,0,true),port(-8,0,0,Direction.UP,E.mul(-1),0,true),5,single),
        link(port(-8,0,0,Direction.UP,E.mul(-1),0,true),port(-19,0,0,Direction.UP,E.mul(-1),0,true),5,single));
    var rail = new RoadModule(id(),"guardrail",List.of(OWNER),Map.of("side","BOTH",
        "color","5825429","secondaryColor","5219839","from",".15","to",".92"));
    var lights = new RoadModule(id(),"street_light",List.of(OWNER),Map.of("side","LEFT",
        "height","2.4","spacing","9","secondaryColor","13303295"));
    var growing = new MagneticTrack.Style(2,-1,true,null,false,4,1,31,List.of(rail,lights));
    magnetic("barrel",
        link(port(0,6,-28,Direction.UP,S,0,true),port(0,6,28,Direction.UP,S,360,true),7,growing));
    if (legacyCork) {
      var diagonal = S.add(E);
      magnetic("corkscrew",
          link(port(-17,0,-20,Direction.UP,S,0,true),port(1,7,8,Direction.UP,diagonal,210,true),7,two),
          link(port(1,7,8,Direction.UP,diagonal,210,true),port(27,12,15,Direction.UP,E,360,true),7,two));
    } else {
      magnetic("corkscrew",helix(1,1,two));
      magnetic("descending",helix(-1,-1,two));
    }
    var entry = port(0,0,0,Direction.UP,S,0,true);
    var front = port(2,12,12,Direction.NORTH,U,0,true);
    var top = port(4,24,0,Direction.DOWN,N,0,true);
    var back = port(6,12,-12,Direction.SOUTH,D,0,true);
    var exit = port(8,0,0,Direction.UP,S,0,true);
    magnetic("loop",
        link(port(0,0,-13,Direction.UP,S,0,true),entry,5,single),
        link(entry,front,5,single),link(front,top,5,single),link(top,back,5,single),
        link(back,exit,5,single),link(exit,port(8,0,13,Direction.UP,S,0,true),5,single));
    var a = new MagneticTrack.Port(new BlockPos(23,17,3), Direction.DOWN, 0, 0, 0, true);
    var b = new MagneticTrack.Port(new BlockPos(13,10,14), Direction.EAST, 0, 0, 0, true);
    var c = new MagneticTrack.Port(new BlockPos(23,0,25), Direction.UP, 0, 0, 0, true);
    var d = new MagneticTrack.Port(new BlockPos(25,19,24), Direction.DOWN, 0, 0, 0, true);
    var e = new MagneticTrack.Port(new BlockPos(13,24,14), Direction.EAST, 0, 0, 0, true);
    magnetic("wall-fork",link(a,b,5,single),link(b,c,5,single),link(b,d,5,single),link(b,e,5,single));
  }
}
