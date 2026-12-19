package dev.jonny.createroads.magnetic;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.RoadModule;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import org.junit.jupiter.api.Test;

class MagneticShoulderTest {
  private static final MagneticTrack.Colors COLORS = new MagneticTrack.Colors(DyeColor.CYAN.getId(),
      -1,-1,DyeColor.LIME.getId(),DyeColor.BLUE.getId());
  private static final int STEEL = 0x3c5239, LIGHT = 0xddef77;

  @Test
  void laneStripDoesNotMoveWhenShoulderWidensAndZeroWidthHasOneStrip() {
    for (int roll : new int[]{0,45,180}) {
      double reference = ledCenters(track(.5,roll),COLORS.edge()).getFirst();
      assertEquals(reference,ledCenters(track(2,roll),COLORS.edge()).getFirst(),1e-6);
      assertEquals(1.5,ledCenters(track(2,roll),COLORS.shoulderEdge()).getFirst()
          - ledCenters(track(.5,roll),COLORS.shoulderEdge()).getFirst(),1e-6);
      assertEquals(1,ledCenters(track(0,roll),COLORS.edge()).size());
      assertTrue(ledCenters(track(0,roll),COLORS.shoulderEdge()).isEmpty());
    }
  }

  @Test
  void tintedBarrierIsFullHeightAndReplacesOnlyCoveredGuardrail() {
    var track = track(1,45);
    var wall = new RoadModule(UUID.randomUUID(),"barrier",List.of(track.id),
        Map.of("side","LEFT","from",".25","to",".75","color",Integer.toString(STEEL),
            "secondaryColor",Integer.toString(LIGHT)));
    var layers = new java.util.ArrayList<>(track.style.withDefaultRails(track.id).decorations());
    layers.add(wall);
    track = track.update(track.start,track.end,track.width,track.style.withDecorations(layers),0,1);
    var pieces = MagneticDeckMesh.roadside(track,List.of(),List.of(),MagneticApproach.NONE,false);
    var walls = pieces.stream().filter(piece -> piece.wall() != null).toList();
    assertFalse(walls.isEmpty());
    for (var piece : walls) {
      var span = piece.wall();
      assertTrue(span.xa() > 0);
      assertTrue(span.a().distance() >= track.length*.25-1e-7);
      assertTrue(span.b().distance() <= track.length*.75+1e-7);
      assertEquals(.9,span.vertices().get(0).distance(span.vertices().get(3)),1e-6);
    }
    assertTrue(pieces.stream().anyMatch(p -> p.emissive() && (p.face().color()&0xffffff) == LIGHT));
    var finalTrack = track;
    assertFalse(pieces.stream().filter(p -> p.emissive() && (p.face().color()&0xffffff) != LIGHT)
        .anyMatch(p -> {
          var point = finalTrack.project(p.face().a().lerp(p.face().c(),.5));
          return point.lateral() > 0 && point.frame().distance() > finalTrack.length*.27
              && point.frame().distance() < finalTrack.length*.73;
        }));
    assertEquals(COLORS,MagneticTrack.Style.load(track.style.save()).colors());
  }

  private static List<Double> ledCenters(MagneticTrack track,int color) {
    return MagneticDeckMesh.build(track,List.of(),List.of()).stream().filter(face ->
        face.material() == MagneticDeckMesh.Material.INLAY
            && face.rgb() == DyeColor.byId(color).getTextureDiffuseColor())
        .map(face -> track.project(face.a().add(face.b()).add(face.c()).add(face.d()).mul(.25)))
        .filter(p -> p.lateral() > 0 && Math.abs(p.height()) < .002)
        .map(p -> Math.rint(p.lateral()*10000)/10000d).distinct().sorted().toList();
  }

  private static MagneticTrack track(double shoulder,int roll) {
    var id = UUID.randomUUID();
    var a = new MagneticTrack.Port(new BlockPos(0,8,0),Direction.UP,0,0,roll,true);
    var b = new MagneticTrack.Port(new BlockPos(0,8,24),Direction.UP,0,0,roll,true);
    var style = new MagneticTrack.Style(2,-1,true,null,false,2,1,32,List.of(),shoulder,
        MagneticTrack.Marking.DOUBLE_SOLID,MagneticTrack.Marking.DASHED,true,COLORS);
    return new MagneticTrack(id,id,a,b,7,style,null,null,0,0,1);
  }
}
