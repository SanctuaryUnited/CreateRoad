package dev.jonny.createroads.magnetic;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.magnetic.MagneticDeckMesh.Material;
import dev.jonny.createroads.module.RoadModule;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class MagneticDeckMeshTest {
  private static final UUID OWNER = new UUID(0,1);

  @Test
  void magneticDividersShareEdgeEmissionAndAsphaltMarkingsStayLitNormally() {
    var start = new MagneticTrack.Port(new BlockPos(0,0,0),Direction.UP,0,0,0,false);
    var track = new MagneticTrack(new UUID(0,18),OWNER,start,up(0,0,24,0),7,
        new MagneticTrack.Style(2,-1,true,null,false),null,null,0,0,1);
    var faces = MagneticDeckMesh.build(track,List.of(),List.of());
    assertTrue(faces.stream().anyMatch(f -> f.material() == Material.PAINT && f.material().luminous()));
    assertTrue(faces.stream().anyMatch(f -> f.material() == Material.INLAY && f.material().luminous()));
    assertTrue(faces.stream().anyMatch(f -> f.material() == Material.ROAD_PAINT && !f.material().luminous()));
    assertFalse(Material.STEEL.luminous());
  }

  @Test
  void forkPerimeterCarriesAuthoredLayersAndLeavesMouthsOpen() {
    var a = up(0,0,0,0);
    var b = new MagneticTrack.Port(new BlockPos(-15,0,22),Direction.UP,45,0,0,true);
    var c = new MagneticTrack.Port(new BlockPos(15,0,22),Direction.UP,315,0,0,true);
    var layers = new java.util.ArrayList<RoadModule>();
    var presets = List.of("guardrail","barrier","fence","sidewalk","street_light","road_sign","roadside");
    for (int i = 0; i < presets.size(); i++) {
      layers.add(new RoadModule(new UUID(0,40+i),presets.get(i),List.of(OWNER),
          Map.of("spacing","2","secondaryColor",Integer.toString(0x412300+i))));
    }
    var plain = new MagneticTrack.Style(2,-1,true,null,false);
    var left = new MagneticTrack(new UUID(0,2),OWNER,a,b,7,plain,null,null,0,0,1);
    var right = new MagneticTrack(new UUID(0,3),OWNER,a,c,7,plain.withDecorations(layers),null,null,0,0,1);
    var graph = new MagneticJunctions(Map.of(left.id,left,right.id,right));
    var deck = graph.decks(left).getFirst();
    var parts = deck.decorations(left,graph.from(left));
    for (int i = 0; i < presets.size(); i++) {
      int lens = 0x412300+i;
      boolean rendered = parts.stream().anyMatch(part -> part.emissive()
          && (part.face().color() & 0xffffff) == lens);
      if (presets.get(i).equals("guardrail"))
        assertFalse(rendered,"The solid barrier takes over the overlapping guardrail");
      else assertTrue(rendered,presets.get(i));
    }
    for (var arm : List.of(left,right)) {
      var mouth = arm.at(deck.cut(arm)).position();
      assertTrue(parts.stream().noneMatch(part ->
          part.face().a().lerp(part.face().c(),.5).sub(mouth).horizontal() < 1.1));
    }
    var shortLayers = layers.stream().map(layer -> new RoadModule(layer.id(),layer.type(),layer.roads(),
        Map.of("from",".8","to","1"))).toList();
    var shortened = right.update(a,c,7,plain.withDecorations(shortLayers),0,1);
    var shortenedGraph = new MagneticJunctions(Map.of(left.id,left,right.id,shortened));
    assertTrue(shortenedGraph.decks(left).getFirst().decorations(left,shortenedGraph.from(left)).isEmpty());
  }

  @Test
  void forkSteelTilesCoverTheDeckAndUseBlockScaleUvs() {
    var a = up(0,0,0,0);
    var b = new MagneticTrack.Port(new BlockPos(-15,0,22),Direction.UP,45,0,0,true);
    var c = new MagneticTrack.Port(new BlockPos(15,0,22),Direction.UP,315,0,0,true);
    var style = new MagneticTrack.Style(2,11,true,null,false);
    var left = new MagneticTrack(new UUID(0,2),OWNER,a,b,7,style,null,null,0,0,1);
    var right = new MagneticTrack(new UUID(0,3),OWNER,a,c,7,style,null,null,0,0,1);
    var graph = new MagneticJunctions(Map.of(left.id,left,right.id,right));
    var decks = graph.decks(left);
    assertEquals(1,decks.size());
    var exits = graph.from(left);
    var base = MagneticDeckMesh.build(left,exits,decks);
    var mesh = MagneticDeckMesh.networkMesh(left,exits,decks,(direction,exit) -> null);
    var tiles = mesh.subList(base.size(),mesh.size()).stream()
        .filter(face -> face.material() == Material.STEEL).toList();
    assertFalse(tiles.isEmpty());
    var deck = decks.getFirst();
    double expectedArea = deck.triangles.stream().mapToDouble(t ->
        MagneticTrack.cross(t.b().sub(t.a()),t.c().sub(t.a())).length() * .5).sum();
    double actualArea = tiles.stream().mapToDouble(f ->
        MagneticTrack.cross(f.b().sub(f.a()),f.c().sub(f.a())).length() * .5).sum();
    assertEquals(expectedArea,actualArea,1e-6);
    for (var f : tiles) {
      assertEquals(net.minecraft.world.item.DyeColor.byId(11).getTextureDiffuseColor(), f.rgb());
      var points = List.of(f.a(),f.b(),f.c());
      for (int i = 0; i < points.size(); i++) {
        var uv = f.uv().get(i);
        assertTrue(uv.u() >= 0 && uv.u() <= 1 && uv.v() >= 0 && uv.v() <= 1);
        assertEquals(deck.textureU(points.get(i)) - deck.textureU(f.a()),
            uv.u() - f.uv().getFirst().u(),1e-6);
        assertEquals(deck.textureV(points.get(i)) - deck.textureV(f.a()),
            uv.v() - f.uv().getFirst().v(),1e-6);
      }
    }
  }

  @Test
  void referenceDeckHasClosedThicknessAndAtlasUVsAtBlockScale() {
    var track = span(3,3,0,0);
    var faces = MagneticDeckMesh.build(track,List.of(),List.of());
    double top=track.at(0).position().y(), bottom=top-MagneticDeckMesh.THICKNESS;
    assertTrue(faces.stream().anyMatch(f -> f.normal().y() < -.999 && Math.abs(f.a().y()-bottom)<1e-7));
    assertTrue(faces.stream().anyMatch(f -> f.normal().x() > .999 && f.material()==Material.INLAY));
    assertTrue(faces.stream().anyMatch(f -> f.normal().x() < -.999 && f.material()==Material.INLAY));
    assertEquals(2,faces.stream().filter(f -> Math.abs(f.normal().z()) > .999).count());
    for (var f:faces.stream().filter(f -> f.material()==Material.STEEL).toList()) {
      assertTrue(f.normal().y() > .999);
      for (int i=1;i<4;i++) {
        var v=List.of(f.a(),f.b(),f.c(),f.d()).get(i);
        assertEquals(v.x()-f.a().x(), f.uv().get(i).u()-f.uv().getFirst().u(),1e-6);
        assertEquals(v.z()-f.a().z(), f.uv().get(i).v()-f.uv().getFirst().v(),1e-6);
      }
    }
  }

  @Test
  void rollsCoverOneTwoFourSixLanesAndBothTaperDirections() {
    for (int[] pair : new int[][] {{1,1},{2,2},{4,4},{6,6},{2,4},{4,2}}) {
      var track=span(pair[0],pair[1],360,0);
      MagneticGeometry.validateSpan(track);
      assertEquals(pair[0]*3.5,track.widthAt(0),1e-8);
      assertEquals(pair[1]*3.5,track.widthAt(track.length),1e-8);
      assertTrue(track.at(track.length*.5).up().y() < -.999);
      assertTrue(track.at(track.length).up().y() > .999);
      for (int i=1;i<track.frames.size();i++) {
        var a=track.frames.get(i-1);
        var b=track.frames.get(i);
        assertTrue(a.up().dot(b.up()) > .9989);
        assertEquals(1,b.right().length(),1e-7);
        assertEquals(0,b.right().dot(b.forward()),1e-7);
      }
      var faces=MagneticDeckMesh.build(track,List.of(),List.of());
      assertTrue(faces.stream().allMatch(f->f.normal().finite() && f.normal().length()>.999));
      for (var f:faces.stream().filter(f->f.material()==Material.INLAY).toList()) {
        for (var p:List.of(f.a(),f.b(),f.c(),f.d())) {
          var at=track.project(p);
          double half=track.widthAt(at.frame().distance())*.5;
          assertTrue(Math.abs(at.lateral())<=half+.016);
          assertTrue(at.height()<=.016 && at.height()>=-MagneticDeckMesh.THICKNESS-.016);
        }
      }
    }
  }

  @Test
  void selectedBoostLanesKeepTheirPhysicsAndRoundTrip() {
    var track=span(3,3,0,0b101);
    assertTrue(track.crossesBoost(track.length*.4,-3.5,track.length*.6,-3.5));
    assertFalse(track.crossesBoost(track.length*.4,0,track.length*.6,0));
    assertTrue(track.crossesBoost(track.length*.4,3.5,track.length*.6,3.5));
    assertEquals(track.style,MagneticTrack.Style.load(track.style.save()));
    assertTrue(MagneticDeckMesh.build(track,List.of(),List.of()).stream()
        .filter(f -> f.material()==Material.BOOST)
        .noneMatch(f -> Math.abs(f.a().x()-.5)<1.75));
  }

  @Test
  void newSpanInfersBothAlignedNeighborProfilesAndRejectsFold() {
    var a=up(0,0,0,0);
    var b=up(0,0,30,0);
    var before=new MagneticTrack(new UUID(0,2),OWNER,up(0,0,-16,0),a,7,
        new MagneticTrack.Style(2,-1,true,null,false),null,null,0,0,1);
    var after=new MagneticTrack(new UUID(0,3),OWNER,b,up(0,0,55,0),14,
        new MagneticTrack.Style(4,-1,true,null,false),null,null,0,0,1);
    assertEquals(new MagneticGeometry.Profile(2,4,3.5),
        MagneticGeometry.continuation(a,b,List.of(before,after),2,2,3.5));
    var fold=new MagneticTrack(new UUID(0,4),OWNER,a,
        new MagneticTrack.Port(new BlockPos(4,0,4),Direction.UP,270,0,0,true),24);
    assertThrows(IllegalArgumentException.class,()->MagneticGeometry.validateSpan(fold));
  }

  @Test
  void matchingWallToFloorLinksKeepBothRailsAndDoNotAddATurnoutDeck() {
    var shared = aimed(new BlockPos(0,8,0), Direction.WEST, new V3(0,-1,0));
    var top = aimed(new BlockPos(0,23,0), Direction.WEST, new V3(0,-1,0));
    var floor = aimed(new BlockPos(-16,3,0), Direction.UP, new V3(-1,0,0));
    int lens = 0x47fdb1;
    var rail = new RoadModule(new UUID(0,50), "guardrail", List.of(OWNER),
        Map.of("side", "BOTH", "secondaryColor", Integer.toString(lens)));
    var style = new MagneticTrack.Style(2,-1,true,null,false).withDecorations(List.of(rail));
    var approach = new MagneticTrack(new UUID(0,10),OWNER,top,shared,7,style,null,null,0,0,1);
    var ramp = new MagneticTrack(new UUID(0,11),OWNER,shared,floor,7,style,null,null,0,0,1);
    var graph = new MagneticJunctions(Map.of(approach.id,approach,ramp.id,ramp));
    assertNotNull(graph.turnout(approach,1,graph.from(approach).getFirst()),
        "The routing curve can still be evaluated independently of the rendered deck.");
    var crossSection = ramp.at(0);
    for (var track : List.of(approach,ramp)) {
      var mesh = MagneticDeckMesh.networkMesh(track,graph.from(track),graph.decks(track),
          (direction,exit) -> graph.turnout(track,direction,exit));
      assertEquals(MagneticDeckMesh.build(track,graph.from(track),List.of()).size(),mesh.size(),
          "A shared cross section needs no additional turnout surface.");
      for (int side : new int[] {-1,1}) {
        var end = crossSection.point(side * (track.width * .5 - .15) + .12, .18 + (1.1-.18)*.78);
        assertTrue(mesh.stream().filter(face -> face.rgb() == lens).anyMatch(face ->
            List.of(face.a(),face.b(),face.c(),face.d()).stream().anyMatch(p -> p.distance(end) < 1e-7)),
            "Both illuminated guardrails must reach the exact shared section.");
      }
    }
  }

  private static MagneticTrack span(int first,int last,int roll,int mask) {
    var boost=mask==0?null:new MagneticTrack.Boost(.25,.75,-1,mask);
    return new MagneticTrack(new UUID(0,11),OWNER,up(0,0,0,0),up(0,0,52,roll),
        first*3.5,new MagneticTrack.Style(first,-1,true,boost,false,last,1,42,List.of()),null,null,0,0,1);
  }

  private static MagneticTrack.Port up(int x,int y,int z,int roll) {
    return new MagneticTrack.Port(new BlockPos(x,y,z),Direction.UP,0,0,roll,true);
  }

  private static MagneticTrack.Port aimed(BlockPos position, Direction mount, V3 tangent) {
    for (int yaw = 0; yaw < 360; yaw += 90) {
      var port = new MagneticTrack.Port(position,mount,yaw,0,0,true);
      if (port.heading().dot(tangent) > .999) return port;
    }
    throw new AssertionError("No anchor heading matches the fixture");
  }
}
