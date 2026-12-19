package dev.jonny.createroads.magnetic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class MagneticInversionTest {
  private static final UUID ID = new UUID(0,77);
  private static final MagneticTrack.Style STYLE =
      new MagneticTrack.Style(2,-1,true,null,false).withShoulder(.5).withDefaultRails(ID);

  @Test
  void eachPresetFollowsItsMountAndPersistsItsScaledGeometry() {
    for (var mount : Direction.values()) {
      var start = new MagneticTrack.Port(new BlockPos(2,90,2),mount,15,0,0,true);
      for (var preset : MagneticInversion.Preset.values()) {
        var nominal = preset.defaults();
        var scaled = new MagneticInversion(preset,nominal.length()+8,nominal.height()+6,nominal.sideways()+5,true);
        var track = track(start,nominal,7);
        var enlarged = track(start,scaled,7);
        var exit = preset.invertedExit ? mount.getOpposite() : mount;
        assertEquals(exit,track.end.mount());
        assertTrue(track.frames.getFirst().up().dot(start.up()) > .999);
        assertTrue(track.frames.getFirst().forward().dot(start.heading()) > .999);
        assertTrue(track.frames.getLast().up().dot(track.end.up()) > .999);
        assertTrue(track.frames.getLast().position().distance(track.end.point()) < 1e-8);
        assertTrue(enlarged.length > track.length, preset.label);
        assertEquals(scaled,MagneticTrack.load(enlarged.save()).inversion);
        assertEquals(enlarged.frames,MagneticTrack.load(enlarged.save()).frames);
        assertEquals(scaled,enlarged.update(enlarged.start,enlarged.end,7,STYLE,.1,.9).inversion);
      }
    }
  }

  @Test
  void combinedRouteCarriesRoadAndPaintThroughANormalReversal() {
    var start = new MagneticTrack.Port(new BlockPos(0,70,0),Direction.UP,0,0,0,true);
    var track = track(start,MagneticInversion.Preset.HALF_LOOP_TO_HALF_ROLL.defaults(),7);
    assertTrue(track.frames.stream().anyMatch(frame -> frame.up().y() < -.99));
    assertTrue(track.frames.getLast().up().y() > .99);
    var mesh = MagneticDeckMesh.networkMesh(track,List.of(),List.of(),(sign,exit) -> null);
    assertTrue(mesh.stream().anyMatch(face -> face.material() == MagneticDeckMesh.Material.STEEL));
    assertTrue(mesh.stream().anyMatch(face -> face.material() == MagneticDeckMesh.Material.PAINT));
    assertTrue(mesh.stream().anyMatch(face -> face.material() == MagneticDeckMesh.Material.INLAY));
  }

  @Test
  void fitsNearbyExitAndRejectsDistantOrMismountedAnchor() {
    var a = new MagneticTrack.Port(new BlockPos(0,70,0),Direction.UP,0,0,0,true);
    var spec = MagneticInversion.Preset.HALF_LOOP.defaults();
    var expected = spec.suggestedEnd(a);
    var nearby = new MagneticTrack.Port(expected.anchor().north(2),expected.mount(),expected.yaw(),0,0,true);
    var road = new MagneticTrack(ID,ID,a,nearby,7,STYLE,null,null,0,0,1,spec);
    MagneticGeometry.validateSpan(road);
    assertEquals(nearby.point(),road.frames.getLast().position());
    var far = new MagneticTrack.Port(expected.anchor().east(4),expected.mount(),expected.yaw(),0,0,true);
    var wrongMount = new MagneticTrack.Port(expected.anchor(),Direction.UP,expected.yaw(),0,0,true);
    assertThrows(IllegalArgumentException.class,() -> spec.frames(a,far));
    assertThrows(IllegalArgumentException.class,() -> spec.frames(a,wrongMount));
    var loop = new MagneticInversion(MagneticInversion.Preset.VERTICAL_LOOP,56,28,8,false);
    assertThrows(IllegalArgumentException.class,() -> track(a,loop,7));
  }

  private static MagneticTrack track(MagneticTrack.Port start, MagneticInversion spec, double width) {
    var result = new MagneticTrack(ID,ID,start,spec.suggestedEnd(start),width,STYLE,null,null,0,0,1,spec);
    MagneticGeometry.validateSpan(result);
    return result;
  }
}
