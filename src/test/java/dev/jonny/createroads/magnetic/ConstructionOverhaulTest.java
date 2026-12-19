package dev.jonny.createroads.magnetic;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class ConstructionOverhaulTest {
  @Test
  void allLaneCombinationsHaveContinuousBoundsAndOrderedSlots() {
    for (int a = 1; a <= 16; a++)
      for (int b = 1; b <= 16; b++)
        for (int alignment : new int[] {-2, -1, 1, 2}) {
          int count = Math.max(a, b);
          assertEquals(a, LaneLayout.count(a, b, 0, 170, 160), 1e-9);
          assertEquals(b, LaneLayout.count(a, b, 170, 170, 160), 1e-9);
          for (int station = 0; station <= 170; station += 5) {
            double lanes = LaneLayout.count(a, b, station, 170, 160);
            double previous = LaneLayout.boundary(a, b, 3.5, alignment, 0, lanes);
            assertEquals(-lanes * 1.75, previous, 1e-9);
            for (int slot = 1; slot <= count; slot++) {
              double next = LaneLayout.boundary(a, b, 3.5, alignment, slot, lanes);
              assertTrue(next >= previous - 1e-10);
              assertTrue(next - previous <= 3.5 + 1e-10);
              previous = next;
            }
            assertEquals(lanes * 1.75, previous, 1e-8);
          }
        }
  }

  @Test
  void magneticTapersAndInvertedAttachmentsSurviveNBT() {
    var id = UUID.randomUUID();
    var a = new MagneticTrack.Port(new BlockPos(0, 10, 0), Direction.DOWN, 180, 0, 0, true);
    var b = new MagneticTrack.Port(new BlockPos(0, 10, 64), Direction.DOWN, 180, 0, 360, true);
    var fence = new RoadModule(UUID.randomUUID(), "barrier", List.of(id),
        Map.of("from", ".15", "to", ".80", "side", "LEFT", "secondaryColor", "16776960"));
    var style = new MagneticTrack.Style(4,-1,true,null,false,2,1,56,List.of(fence));
    var track = new MagneticTrack(id, id, a,b,14,style,null,null,0,0,1);
    assertEquals(style, MagneticTrack.Style.load(style.save()));
    assertEquals(14, track.widthAt(0), 1e-8);
    assertEquals(7, track.widthAt(track.length), 1e-8);
    var mesh = MagneticDecor.build(track, fence, ignored -> false);
    assertTrue(mesh.stream().anyMatch(MagneticDecor.Part::emissive));
    for (var part : mesh) {
      var q = part.face();
      for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
        var local = track.project(p);
        assertTrue(p.finite());
        assertTrue(local.height() > -.17 && local.height() < 1.1,
            "Deck brackets may extend down to the sidewall");
        if (part.emissive()) {
          assertTrue(local.height() > .2,
              "Lighting must extend away from the local driving surface");
          assertTrue(Math.abs(local.lateral()) > track.widthAt(local.frame().distance()) / 2 - .35);
        }
      }
    }
    var previous = new CompoundTag();
    previous.putInt("lanes", 3);
    previous.putInt("color", -1);
    assertEquals(3, MagneticTrack.Style.load(previous).endLanes());
  }

  @Test
  void stretchingChangesOnlyTheSelectedInterval() {
    var road = UUID.randomUUID();
    var a = new RoadModule(UUID.randomUUID(), "guardrail", List.of(road), Map.of("side", "RIGHT"));
    var b = new RoadModule(UUID.randomUUID(), "street_light", List.of(road), Map.of("spacing", "12"));
    var result = DecorationEditing.stretch(List.of(a,b), a.id(), .2, .7);
    assertEquals(a.id(), result.getFirst().id());
    assertEquals(.2, result.getFirst().from());
    assertEquals(.7, result.getFirst().to());
    assertEquals("RIGHT", result.getFirst().side());
    assertSame(b, result.getLast());
    assertThrows(IllegalArgumentException.class,
        () -> DecorationEditing.stretch(List.of(a,b), a.id(), .6, .2));
  }

  @Test
  void standardTaperUsesMatchingWidthsForPaintAndRoadEdges() {
    var settings = new RoadSettings(8,3.5,1,RoadSettings.Surface.ASPHALT,
        true,true,1,15,1,0,50).withProfile(0,16,115).withTransitionSide(1);
    var road = new RoadSpline(UUID.randomUUID(), UUID.randomUUID(), 1,
        List.of(new RoadControlPoint(new V3(.5,64,.5),0),
            new RoadControlPoint(new V3(.5,69,124.5),0)), settings, List.of());
    assertTrue(settings.valid());
    var path = new RoadPath(road);
    assertEquals(15, path.half(path.at(0)), 1e-8);
    assertEquals(29, path.half(path.at(path.length)), 1e-8);
    assertFalse(RoadMeshBuilder.paintLayer(road, List.of()).isEmpty());
    assertFalse(RoadMeshBuilder.surface(road, .5, List.of()).isEmpty());
    assertEquals(road, RoadCodec.road(RoadCodec.road(road)));
  }
}
