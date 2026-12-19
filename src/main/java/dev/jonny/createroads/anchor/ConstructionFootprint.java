package dev.jonny.createroads.anchor;

import dev.jonny.createroads.magnetic.MagneticTrack;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.module.TunnelProfile;
import dev.jonny.createroads.road.*;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;

/** Voxel selection for the swept road clearance. The surrounding shell remains spline-aligned. */
final class ConstructionFootprint {
  private static final int MAX_CELLS=65536;
  private static final V3 UP=new V3(0,1,0);
  private ConstructionFootprint() {}

  static Set<BlockPos> conventional(RoadSpline road,RoadModule tunnel){
    var path=new RoadPath(road);
    var cells=new LinkedHashSet<BlockPos>();
    var bed=new LinkedHashSet<BlockPos>();
    for(int i=1;i<path.samples.size();i++){
      var a=path.samples.get(i-1); var b=path.samples.get(i);
      double d=(a.distance()+b.distance())*.5;
      var at=path.at(d);
      var forward=new V3(-at.right().z(),0,at.right().x());
      var heightTunnel=tunnel!=null&&d>=tunnel.from()*path.length&&d<=tunnel.to()*path.length?tunnel:null;
      double half=path.half(at), extent=Math.max(.05,(b.distance()-a.distance())*.5);
      int slices=Math.max(1,(int)Math.ceil(half*4));
      for (int j=0;j<slices;j++){
        double x0=-half+2*half*j/slices,x1=-half+2*half*(j+1)/slices;
        double x=(x0+x1)*.5;
        var base=RoadMeshBuilder.edge(at,x,0);
        double height=TunnelProfile.clearance(heightTunnel,half,x);
        double slice=(x1-x0)*.5;
        sweep(cells,base,forward,at.right(),UP,extent,slice,height);
        // A supporting voxel can touch the cut of an adjacent slice on a curve or grade.
        // Reserve it after unioning the whole cut, using this station's actual deck height.
        double bottom=Math.ceil(base.y()-.10)-1;
        sweep(bed,new V3(base.x(),bottom,base.z()),forward,at.right(),UP,extent,slice,1);
      }
      if(TunnelProfile.gallery(heightTunnel)){
        for(int side:new int[]{-1,1})if(TunnelProfile.open(heightTunnel,side))
          sweep(cells,RoadMeshBuilder.edge(at,side*(half+.60),0),forward,at.right(),UP,extent,.60,heightTunnel.height());
      }
    }
    cells.removeAll(bed);
    return cells;
  }

  static Set<BlockPos> magnetic(MagneticTrack track,boolean excavate){
    var cells=new LinkedHashSet<BlockPos>();
    var excluded=new LinkedHashSet<BlockPos>();
    if(track.anchored(true))excluded.add(track.start.anchor());
    if(track.anchored(false))excluded.add(track.end.anchor());
    int count=Math.max(1,(int)Math.ceil(track.length/.48));
    for(int i=0;i<count;i++){
      double at=track.length*(i+.5)/count;
      var frame=track.at(at);
      sweep(cells,frame.position(),frame.forward(),frame.right(),frame.up(),
          track.length/(2*count),track.widthAt(at)*.5,excavate?4.5:1.8);
    }
    cells.removeAll(excluded);
    return cells;
  }

  private static void sweep(Set<BlockPos> cells,V3 base,V3 f,V3 r,V3 u,double length,double half,double height){
    if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
    V3 center=base.add(u.mul(height*.5));
    double rx=extent(f.x(),r.x(),u.x(),length,half,height);
    double ry=extent(f.y(),r.y(),u.y(),length,half,height);
    double rz=extent(f.z(),r.z(),u.z(),length,half,height);
    for(int x=(int)Math.floor(center.x()-rx);x<Math.ceil(center.x()+rx);x++)
      for(int y=(int)Math.floor(center.y()-ry);y<Math.ceil(center.y()+ry);y++)
        for(int z=(int)Math.floor(center.z()-rz);z<Math.ceil(center.z()+rz);z++){
          var delta=new V3(x+.5-center.x(),y+.5-center.y(),z+.5-center.z());
          if (Math.abs(delta.dot(f))>=length+voxel(f) || Math.abs(delta.dot(r))>=half+voxel(r)
              || Math.abs(delta.dot(u))>=height*.5+voxel(u)) continue;
          cells.add(new BlockPos(x,y,z));
          if(cells.size()>MAX_CELLS)
            throw new IllegalArgumentException("The terrain preview exceeds 65,536 cells. Split the build into shorter spans.");
        }
  }

  private static double extent(double f,double r,double u,double length,double half,double height){
    return Math.abs(f)*length+Math.abs(r)*half+Math.abs(u)*height*.5;
  }

  private static double voxel(V3 a){return (Math.abs(a.x())+Math.abs(a.y())+Math.abs(a.z()))*.5-1e-7;}
}
