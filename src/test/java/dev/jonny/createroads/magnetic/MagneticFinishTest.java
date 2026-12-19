package dev.jonny.createroads.magnetic;

import static dev.jonny.createroads.magnetic.MagneticDeckMesh.Material.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import org.junit.jupiter.api.Test;

class MagneticFinishTest {
  @Test
  void newFlatMagneticLinksHaveOnePairedGuardrailLayerAndColoredMedianWithoutTransitionBands() {
    var id = UUID.randomUUID();
    var style = new MagneticTrack.Style(4,-1,true,null,false).withDefaultRails(id);
    var road = track(id,true,style);
    var mesh = MagneticDeckMesh.build(road,List.of(),List.of());
    assertEquals(1,style.decorations().size());
    assertEquals("guardrail",style.decorations().getFirst().type());
    assertEquals("BOTH",style.decorations().getFirst().side());
    var rails = dev.jonny.createroads.module.MagneticDecor
        .build(road,style.decorations().getFirst(),station -> false);
    assertTrue(rails.stream().anyMatch(part -> part.face().a().x() > 3));
    assertTrue(rails.stream().anyMatch(part -> part.face().a().x() < -3));
    assertEquals(style,MagneticTrack.Style.load(style.save()));
    assertTrue(mesh.stream().noneMatch(f -> f.material() == TRANSITION || f.material() == ASPHALT));
    assertTrue(mesh.stream().anyMatch(f -> f.material() == PAINT && f.rgb() == 0xffcc46));
    assertTrue(mesh.stream().anyMatch(f -> f.material() == PAINT && f.rgb() == 0xe8edf2));
    assertTrue(mesh.stream().anyMatch(f -> f.material() == TRIM && f.a().y() > 8.1
        && road.project(f.a()).frame().distance() < .4));
  }

  @Test
  void customColorsSurviveEditsAndSteelThresholdClearsAllLanePaint() {
    var id = UUID.randomUUID();
    var palette = new MagneticTrack.Colors(DyeColor.LIME.getId(),DyeColor.BLUE.getId(),DyeColor.RED.getId());
    var style = new MagneticTrack.Style(4,-1,true,null,false,4,1,32,List.of(),.5,
        MagneticTrack.Marking.DOUBLE_SOLID,MagneticTrack.Marking.DASHED,true,palette);
    assertEquals(palette,MagneticTrack.Style.load(style.save()).colors());
    assertEquals(palette,style.withPaint(8,false).withShoulder(1).withDefaultRails(id).colors());
    var legacy = style.save();
    legacy.remove("colors");
    assertEquals(DyeColor.WHITE.getId(),MagneticTrack.Style.load(legacy).colors().median());
    var road = track(id,false,style);
    var mesh = MagneticDeckMesh.build(road,List.of(),List.of(),new MagneticApproach(4,0));
    var panel = mesh.stream().filter(f -> station(road,f) > 5.41 && station(road,f) < 5.69).toList();
    assertFalse(panel.isEmpty());
    assertTrue(panel.stream().allMatch(f -> f.material() == THRESHOLD));
    assertTrue(mesh.stream().filter(f -> f.material() == TRANSITION).allMatch(f -> f.rgb() == MagneticDeckMesh.AMBER));
    assertTrue(mesh.stream().anyMatch(f -> f.material() == INLAY && f.rgb() == DyeColor.LIME.getTextureDiffuseColor()));
    assertTrue(mesh.stream().anyMatch(f -> f.material() == PAINT && f.rgb() == DyeColor.BLUE.getTextureDiffuseColor()));
    assertTrue(mesh.stream().anyMatch(f -> f.material() == PAINT && f.rgb() == DyeColor.RED.getTextureDiffuseColor()));
  }

  @Test
  void mixedApproachClosesBarrierGapAndDefersTheLed() {
    var id = UUID.randomUUID();
    var barrier = new dev.jonny.createroads.module.RoadModule(UUID.randomUUID(),"barrier",List.of(id),
        java.util.Map.of("side","LEFT","secondaryColor","2263893"));
    var style = new MagneticTrack.Style(4,-1,true,null,false).withDecorations(List.of(barrier));
    var road = track(id,false,style);
    var approach = new MagneticApproach(4,0,7.5,Double.NaN);
    var visible = MagneticDeckMesh.roadside(road,List.of(),List.of(),approach,false);
    var collision = MagneticDeckMesh.roadside(road,List.of(),List.of(),approach,true);
    assertEquals(visible,collision);
    var parts = visible.stream().map(dev.jonny.createroads.module.MagneticDecor.Part::wall)
        .filter(java.util.Objects::nonNull).toList();
    assertEquals(4,parts.getFirst().a().distance(),1e-7);
    assertTrue(parts.stream().anyMatch(wall -> wall.a().distance() >= 4 && wall.b().distance() < 6));
    assertEquals(.12,parts.getFirst().wa(),1e-7);
    assertEquals(1.1,parts.getFirst().ha(),1e-7);
    assertEquals(.18,parts.getLast().wb(),1e-7);
    assertEquals(.9,parts.getLast().hb(),1e-7);
    assertTrue(visible.stream().filter(part -> part.emissive()).noneMatch(part ->
        road.project(part.face().a()).frame().distance() < 4 - 1e-7));
  }

  @Test
  void bankedDecorLedsShareTheirLongitudinalEdgesWithSteel() {
    var id = UUID.randomUUID();
    var start = new MagneticTrack.Port(new BlockPos(0,8,0),Direction.UP,0,0,0,true);
    var finish = new MagneticTrack.Port(new BlockPos(0,8,28),Direction.UP,0,0,70,true);
    var road = new MagneticTrack(id,id,start,finish,7);
    for (String type : List.of("barrier","guardrail")) {
      var layer = new dev.jonny.createroads.module.RoadModule(id,type,List.of(id),
          java.util.Map.of("side","LEFT","decorStyle","STEEL"));
      var parts = dev.jonny.createroads.module.MagneticDecor.build(road,layer,d -> false);
      var steelEdges = new java.util.HashSet<java.util.Set<V3>>();
      for (var part : parts) {
        if (part.emissive()) continue;
        var q=part.face();
        var v=List.of(q.a(),q.b(),q.c(),q.d());
        for(int i=0;i<4;i++)
          if(!v.get(i).equals(v.get((i+1)%4)))steelEdges.add(java.util.Set.of(v.get(i),v.get((i+1)%4)));
      }
      var led = parts.stream().filter(dev.jonny.createroads.module.MagneticDecor.Part::emissive).toList();
      assertFalse(led.isEmpty());
      for(var part:led){
        var q=part.face();
        int shared = 0;
        var v=List.of(q.a(),q.b(),q.c(),q.d());
        for(int i=0;i<4;i++)
          if(steelEdges.contains(java.util.Set.of(v.get(i),v.get((i+1)%4))))shared++;
        assertTrue(shared>=2,"LED bands and adjacent steel share longitudinal edges");
      }
    }
  }

  private static double station(MagneticTrack road,MagneticDeckMesh.Face f) {
    V3 p = f.a().add(f.b()).add(f.c()).add(f.d()).mul(.25);
    return road.project(p).frame().distance();
  }

  private static MagneticTrack track(UUID id,boolean firstMagnetic,MagneticTrack.Style style) {
    return new MagneticTrack(id,id,new MagneticTrack.Port(new BlockPos(0,8,0),Direction.UP,0,0,0,firstMagnetic),
        new MagneticTrack.Port(new BlockPos(0,8,24),Direction.UP,0,0,0,true),14,style,null,null,0,0,1);
  }
}
