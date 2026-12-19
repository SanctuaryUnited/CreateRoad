package dev.jonny.createroads.module;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.magnetic.MagneticApproach;
import dev.jonny.createroads.magnetic.MagneticDeckMesh;
import dev.jonny.createroads.magnetic.MagneticTrack;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import org.junit.jupiter.api.Test;

class GratedMagneticDeckTest {
  @Test
  void gratingHasVisibleHolesAndTwoPaintableSteelChannels() {
    var track = track(false,true);
    var mesh = MagneticDeckMesh.build(track,List.of(),List.of());
    assertEquals(track.style,MagneticTrack.Style.load(track.style.save()));
    assertTrue(track.style.withPaint(2,false).withShoulder(2).grated());
    assertTrue(mesh.stream().anyMatch(f -> f.rgb() == DyeColor.RED.getTextureDiffuseColor()));
    assertTrue(mesh.stream().anyMatch(f -> f.rgb() == DyeColor.BLUE.getTextureDiffuseColor()));
    for (double height : new double[]{0,-MagneticDeckMesh.THICKNESS}) {
      var sample = track.at(.35).point(.80,height);
      assertFalse(mesh.stream().anyMatch(f ->
          List.of(f.a(),f.b(),f.c(),f.d()).stream().mapToDouble(v -> v.x()).min().orElseThrow() < sample.x()
          && List.of(f.a(),f.b(),f.c(),f.d()).stream().mapToDouble(v -> v.x()).max().orElseThrow() > sample.x()
          && f.a().y() == sample.y() && f.b().y() == sample.y()
          && Math.min(f.a().z(),f.b().z()) < sample.z() && Math.max(f.a().z(),f.b().z()) > sample.z()),
          "No opaque surface closes the gap between grating bars");
    }
  }

  @Test
  void crossedVariantAddsSideAndUndersideGeometryToTheRegularCrossbeams() {
    var basic = track(false,false);
    var crossed = track(true,false);
    var regularMesh = MagneticTruss.build(basic,List.of(),MagneticApproach.NONE,List.of());
    var crossedMesh = MagneticTruss.build(crossed,List.of(),MagneticApproach.NONE,List.of());
    assertTrue(crossedMesh.size() > regularMesh.size());
    assertEquals(crossed.style,MagneticTrack.Style.load(crossed.style.save()));
    assertFalse(MagneticTruss.xBraced(basic.style.decorations().getFirst()));
    assertTrue(MagneticTruss.xBraced(crossed.style.decorations().getFirst()));
    assertTrue(regularMesh.stream().anyMatch(f -> {
      var corners = List.of(f.face().a(),f.face().b(),f.face().c(),f.face().d());
      return corners.stream().anyMatch(v -> v.x() < -2) && corners.stream().anyMatch(v -> v.x() > 3);
    }));
    assertTrue(crossedMesh.stream().anyMatch(f ->
        Math.abs(f.face().a().x()-.5) < .3 && f.face().a().y() < crossed.at(0).position().y()-1.2));
  }

  private static MagneticTrack track(boolean crossed,boolean grated) {
    var id = UUID.randomUUID();
    var layer = new RoadModule(UUID.randomUUID(),MagneticTruss.TYPE,List.of(id),
        Map.of("trussBracing",crossed ? "X" : "REGULAR","trussMode","NONE"));
    var a = new MagneticTrack.Port(new BlockPos(0,8,0),Direction.UP,0,0,0,true);
    var b = new MagneticTrack.Port(new BlockPos(0,8,20),Direction.UP,0,0,0,true);
    var palette = new MagneticTrack.Colors(-1,-1,-1,-1,-1,DyeColor.RED.getId(),DyeColor.BLUE.getId());
    var style = new MagneticTrack.Style(2,-1,true,null,false,2,1,32,List.of(layer),.5,
        MagneticTrack.Marking.DOUBLE_SOLID,MagneticTrack.Marking.DASHED,true,palette,grated);
    return new MagneticTrack(id,id,a,b,7,style,null,null,0,0,1);
  }
}
