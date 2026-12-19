package dev.jonny.createroads.module;

import dev.jonny.createroads.collision.RoadCollisionRaster.Box;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;

/** One shared ceiling along the matching, fully covered flats of a paved intersection. */
final class FlatTunnelJunction {
  private static final int LINING=0xffeeeeeb;
  final JunctionMeshBuilder.Patch patch;
  final boolean owner;
  final double height;

  private FlatTunnelJunction(JunctionMeshBuilder.Patch patch,boolean owner,double height) {
    this.patch=patch;
    this.owner=owner;
    this.height=height;
  }

  static List<FlatTunnelJunction> find(RoadModule shell,List<JunctionMeshBuilder.Patch> patches,
      Collection<RoadModule> modules) {
    if(!TunnelProfile.modern(shell)||!TunnelProfile.flat(shell)||!shell.enclosed()||!full(shell))return List.of();
    var result=new ArrayList<FlatTunnelJunction>();
    for(var patch:patches) {
      if(!patch.isIntersection())continue;
      var covered=modules.stream().filter(m->m.type().equals("tunnel")&&m.enclosed()&&full(m)
          &&patch.roads().contains(m.roads().getFirst())&&shell.sameStyle(m)
          &&TunnelProfile.texture(shell).equals(TunnelProfile.texture(m))).toList();
      if(patch.roads().stream().anyMatch(id->covered.stream().noneMatch(m->m.roads().contains(id))))continue;
      var owner=covered.stream().map(RoadModule::id).min(UUID::compareTo).orElseThrow();
      result.add(new FlatTunnelJunction(patch,owner.equals(shell.id()),shell.height()));
    }
    return result;
  }

  private static boolean full(RoadModule shell) { return shell.from()==0&&shell.to()==1; }

  List<RoadMeshBuilder.Quad> trimCeiling(List<RoadMeshBuilder.Quad> faces) {
    var remaining=new ArrayList<RoadMeshBuilder.Quad>();
    for(var face:faces)remaining.addAll(patch.tunnelRoofOutside(face));
    return remaining;
  }

  void addRoof(List<RoadMeshBuilder.Quad> faces,List<Box> collision) {
    if(!owner)return;
    for(var q:patch.roof(height)) {
      var ceiling=down(q,LINING);
      faces.add(ceiling);
      ModuleMeshBuilder.bounds(collision,List.of(ceiling.a(),ceiling.b(),ceiling.c(),ceiling.d()));
    }
    for(var q:patch.roof(height+TunnelProfile.BACKING))
      faces.add(q.normal().y()<0?down(q,LINING):new RoadMeshBuilder.Quad(q.a(),q.b(),q.c(),q.d(),LINING));
  }

  private static RoadMeshBuilder.Quad down(RoadMeshBuilder.Quad q,int color) {
    return q.normal().y()>0?new RoadMeshBuilder.Quad(q.d(),q.c(),q.b(),q.a(),color)
        :new RoadMeshBuilder.Quad(q.a(),q.b(),q.c(),q.d(),color);
  }

  boolean interior(V3 point) {
    return patch.contains(point.x(),point.z())&&Math.abs(point.y()-patch.height(point.x(),point.z()))<1.2;
  }
}
