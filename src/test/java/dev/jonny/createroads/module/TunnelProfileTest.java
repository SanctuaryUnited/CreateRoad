package dev.jonny.createroads.module;

import static org.junit.jupiter.api.Assertions.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class TunnelProfileTest {
  private static final UUID ID=UUID.randomUUID();
  private static final RoadSpline ROAD=new RoadSpline(ID,ID,0,List.of(
      new RoadControlPoint(new V3(0,40,0),0,0),new RoadControlPoint(new V3(0,40,42),0,0)),
      new RoadSettings(2,3.5,.5,RoadSettings.Surface.ASPHALT,true,true,1,15,1,0,50),List.of());

  @Test void standardArchMeetsShoulderAndKeepsHeightRange(){
    var module=profile("STANDARD_TUNNEL",16,"RIGHT");
    module.validate();
    assertThrows(IllegalArgumentException.class,()->profile("STANDARD_TUNNEL",17,"RIGHT").validate());
    assertThrows(IllegalArgumentException.class,()->profile("WALL_CUT",2,"LEFT").validate());
    assertEquals(16,TunnelProfile.clearance(module,4,0),1e-6);
    var mesh=ModuleMeshBuilder.build(module,ROAD);
    double floor=40+RoadMeshBuilder.SURFACE_OFFSET;
    assertTrue(mesh.quads().stream().anyMatch(q->Math.abs(q.a().x())<1e-6
        && Math.abs(q.a().y()-(floor+16))<1e-6));
    assertTrue(mesh.quads().stream().anyMatch(q->Math.abs(q.a().x())>=5.49));
    assertEquals("minecraft:white_concrete",TunnelProfile.texture(module));
  }

  @Test void bothOpeningsLeaveMidBayClearAndKeepTheRoof(){
    var module=profile("WALL_CUT",6,"BOTH");
    var mesh=ModuleMeshBuilder.build(module,ROAD);
    assertTrue(midBaySide(mesh,-1).isEmpty());
    assertTrue(midBaySide(mesh,1).isEmpty());
    assertFalse(midBaySide(ModuleMeshBuilder.build(profile("WALL_CUT",6,"LEFT"),ROAD),-1).isEmpty());
    assertFalse(midBaySide(ModuleMeshBuilder.build(profile("WALL_CUT",6,"RIGHT"),ROAD),1).isEmpty());
    assertTrue(mesh.collision().stream().anyMatch(box->box.x0()<0&&box.x1()>0&&box.y0()>45));
  }

  @Test void optionalRoofSupportsFollowAllThreeProfiles() {
    for(var style:List.of("STANDARD_TUNNEL","WALL_CUT","CUBED_TUNNEL")) {
      var shell=profile(style,3,"BOTH");
      var parameters=new HashMap<>(shell.parameters());
      parameters.putAll(Map.of("roofSupports","true","roofColor","65280","roofSpacing","6"));
      var decorated=new RoadModule(shell.id(),shell.type(),shell.roads(),parameters);
      var base=ModuleMeshBuilder.build(shell,ROAD);
      var mesh=ModuleMeshBuilder.build(decorated,ROAD);
      var ribs=mesh.quads().stream().filter(q->q.color()==0xff00ff00).toList();
      assertFalse(ribs.isEmpty(),style);
      assertEquals(base.collision(),mesh.collision(),style+" minimum clearance");
      assertTrue(ribs.stream().anyMatch(q->q.a().x()<=-3.99));
      assertTrue(ribs.stream().anyMatch(q->q.b().x()>=3.99));
    }
  }

  @Test void wallCutHasPortalCapsWithoutInternalRoofCapFaces() {
    var mesh=ModuleMeshBuilder.build(profile("WALL_CUT",6,"BOTH"),ROAD);
    double floor=40+RoadMeshBuilder.SURFACE_OFFSET;
    var caps=mesh.quads().stream().filter(q->{
      var v=List.of(q.a(),q.b(),q.c(),q.d());
      return v.stream().allMatch(p->p.y()>=floor+6-1e-6&&Math.abs(p.z()-q.a().z())<1e-7)
          &&v.stream().anyMatch(p->Math.abs(p.x())>4.1);
    }).toList();
    assertEquals(2,caps.size());
    assertTrue(caps.stream().allMatch(q->Math.abs(q.a().z())<1e-7||Math.abs(q.a().z()-42)<1e-7));
  }

  @Test void surveyedWallsPreserveAbsoluteHeightAndSide() {
    var wall=profile("WALL_RETAINED",3,"BOTH").withCutWall(List.of(
        new TunnelProfile.WallSpan(.1,.5,62,TunnelProfile.OPEN),
        new TunnelProfile.WallSpan(.5,.9,54,TunnelProfile.OPEN)));
    wall.validate();
    assertEquals(wall,RoadCodec.module(RoadCodec.module(wall)));
    var mesh=ModuleMeshBuilder.build(wall,ROAD);
    assertTrue(mesh.quads().stream().allMatch(q->q.a().x()>=4-1e-6));
    assertTrue(mesh.quads().stream().anyMatch(q->Math.abs(q.a().y()-(62-.016))<1e-6));
    assertTrue(mesh.quads().stream().flatMap(q->List.of(q.a(),q.b(),q.c(),q.d()).stream())
        .noneMatch(p->p.y()==62 || p.y()==54));
  }

  @Test void curvedStraightCurvedChainRetainsPiersAndWallsAtBothJoins(){
    var first=road(-13,-24,320,0,0,0);
    var middle=road(0,0,0,0,18,0);
    var last=road(0,18,0,-13,42,40);
    var roads=Map.of(first.id(),first,middle.id(),middle,last.id(),last);
    var nodes=List.of(join(first,middle),join(middle,last));
    var patches=JunctionMeshBuilder.build(roads,nodes,List.of());
    assertFalse(patches.isEmpty());
    var gallery=on(middle,"WALL_CUT",3);
    var path=new RoadPath(middle);
    for(int side:new int[]{1,-1}){
      var piers=TunnelProfile.pierStations(gallery,path,patches,side);
      assertTrue(piers.getFirst()<1,"Pier near first connected end");
      assertTrue(piers.getLast()>path.length-1,"Pier near second connected end");
    }
    var wall=on(middle,"WALL_RETAINED",3).withCutWall(List.of(new TunnelProfile.WallSpan(0,1,45,47)));
    var mesh=ModuleMeshBuilder.build(wall,middle,patches,List.of(wall),roads);
    for(int side:new int[]{1,-1}){
      var points=mesh.quads().stream().flatMap(q->List.of(q.a(),q.b(),q.c(),q.d()).stream())
          .filter(p->p.x()*side>3.8).toList();
      assertTrue(points.stream().anyMatch(p->Math.abs(p.z())<1e-6));
      assertTrue(points.stream().anyMatch(p->Math.abs(p.z()-18)<1e-6));
    }
  }

  @Test void branchMovesObstructingPiersAndKeepsOppositeShoulder(){
    var branch=road(0,14,270,22,14,270);
    var node=new RoadJunction(UUID.randomUUID(),new V3(0,40,14),List.of(
        new RoadJunction.Attachment(ROAD.id(),0,1.0/3),new RoadJunction.Attachment(branch.id(),0,0)),
        "ANCHOR",Set.of(),"");
    var patches=JunctionMeshBuilder.build(Map.of(ROAD.id(),ROAD,branch.id(),branch),List.of(node),List.of());
    var path=new RoadPath(ROAD);
    var gallery=on(ROAD,"WALL_CUT",3);
    assertFalse(patches.isEmpty());
    assertTrue(TunnelProfile.pierStations(gallery,path,patches,-1).contains(14.0));
    assertFalse(TunnelProfile.pierStations(gallery,path,patches,1).contains(14.0));
  }

  @Test void minimumCrownCubedAndMountedLightsFit(){
    var arch=on(ROAD,"STANDARD_TUNNEL",3);
    var cube=on(ROAD,"CUBED_TUNNEL",3);
    var gallery=on(ROAD,"WALL_CUT",3);
    assertEquals(3,TunnelProfile.clearance(arch,4,0),1e-6);
    assertEquals(3,TunnelProfile.clearance(cube,4,4),1e-6);
    assertFalse(midBaySide(ModuleMeshBuilder.build(cube,ROAD),-1).isEmpty());
    assertFalse(midBaySide(ModuleMeshBuilder.build(cube,ROAD),1).isEmpty());
    for(var shell:List.of(arch,cube,gallery)){
      var variants=shell==arch?List.of("CROWN_STRIP","WALL_FIXTURE")
          :shell==cube?List.of("RECESSED_STRIP","CEILING_PANEL")
          :List.of("RECESSED_STRIP","CEILING_PANEL","PIER_LIGHT");
      for(var variant:variants){
        var lamp=new RoadModule(UUID.randomUUID(),"tunnel_light",List.of(ID),
            Map.of("lightStyle",variant,"spacing","6"));
        var mesh=RoadLightMeshBuilder.build(lamp,ROAD,List.of(),List.of(shell,lamp));
        assertFalse(mesh.emissive().isEmpty(),variant);
        assertFalse(mesh.lights().isEmpty(),variant);
        assertTrue(mesh.collision().isEmpty(),variant);
        assertTrue(mesh.emissive().stream().allMatch(q->q.a().y()<40+RoadMeshBuilder.SURFACE_OFFSET+3));
      }
    }
  }

  @Test void coveredJunctionOwnsOneCeilingAndOneJunctionLight(){
    var branch=road(0,14,270,22,14,270);
    var node=new RoadJunction(UUID.randomUUID(),new V3(0,40,14),List.of(
        new RoadJunction.Attachment(ROAD.id(),0,1.0/3),new RoadJunction.Attachment(branch.id(),0,0)),
        "ANCHOR",Set.of(),"");
    var roads=Map.of(ROAD.id(),ROAD,branch.id(),branch);
    var patches=JunctionMeshBuilder.build(roads,List.of(node),List.of());
    var a=on(ROAD,"WALL_CUT",6);
    var b=on(branch,"WALL_CUT",6);
    var shells=List.of(a,b);
    assertEquals(1,shells.stream().flatMap(shell->FlatTunnelJunction.find(shell,patches,shells).stream())
        .filter(join->join.owner).count());
    var first=ModuleMeshBuilder.build(a,ROAD,patches,shells,roads);
    var next=ModuleMeshBuilder.build(b,branch,patches,shells,roads);
    assertFalse(first.quads().isEmpty());
    assertFalse(next.quads().isEmpty());
    var lampA=new RoadModule(UUID.randomUUID(),"tunnel_light",List.of(ROAD.id()),Map.of("lightStyle","RECESSED_STRIP"));
    var lampB=new RoadModule(UUID.randomUUID(),"tunnel_light",List.of(branch.id()),Map.of("lightStyle","RECESSED_STRIP"));
    var modules=List.of(a,b,lampA,lampB);
    var lights=java.util.stream.Stream.concat(
        RoadLightMeshBuilder.build(lampA,ROAD,patches,modules).lights().stream(),
        RoadLightMeshBuilder.build(lampB,branch,patches,modules).lights().stream());
    assertEquals(1,lights.filter(l->Math.abs(l.position().x())<1e-6&&Math.abs(l.position().z()-14)<1e-6).count());
  }

  private static RoadSpline road(double ax,double az,double yawA,double bx,double bz,double yawB){
    return new RoadSpline(UUID.randomUUID(),ID,0,List.of(
        new RoadControlPoint(new V3(ax,40,az),yawA),new RoadControlPoint(new V3(bx,40,bz),yawB)),
        ROAD.settings(),List.of());
  }

  private static RoadJunction join(RoadSpline a,RoadSpline b){
    return new RoadJunction(UUID.randomUUID(),b.points().getFirst().position(),List.of(
        new RoadJunction.Attachment(a.id(),0,1),new RoadJunction.Attachment(b.id(),0,0)),
        "ANCHOR",Set.of(),"");
  }

  private static RoadModule on(RoadSpline road,String style,int height){
    return new RoadModule(UUID.randomUUID(),"tunnel",List.of(road.id()),
        Map.of("style",style,"height",Integer.toString(height),"cutSides","BOTH"));
  }

  private static List<?> midBaySide(ModuleMeshBuilder.Mesh mesh,int side){
    return mesh.collision().stream().filter(b->(b.x0()+b.x1())*.5*side>3.6&&b.z0()<3.5&&b.z1()>3.5
        &&b.y0()<43&&b.y1()>43).toList();
  }

  private static RoadModule profile(String style,int height,String sides){
    return new RoadModule(UUID.randomUUID(),"tunnel",List.of(ID),
        Map.of("style",style,"height",Integer.toString(height),"cutSides",sides));
  }
}
