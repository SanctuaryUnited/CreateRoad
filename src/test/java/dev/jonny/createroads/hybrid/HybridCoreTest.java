package dev.jonny.createroads.hybrid;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import dev.jonny.createroads.voxel.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.item.DyeColor;
import org.junit.jupiter.api.Test;

class HybridCoreTest {
  private RoadSpline road(int flow, double y) {
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(
            new RoadControlPoint(new V3(.5, y, .5), 0),
            new RoadControlPoint(new V3(6.5, y, 32.5), 345)),
        RoadSettings.defaults().withProfile(flow, 2, 32),
        List.of());
  }

  private List<RoadMeshBuilder.Quad> voxel(RoadSpline r) {
    return VoxelMesher.convert(RoadMeshBuilder.surface(r, .5, List.of()), .5).stream()
        .flatMap(s -> s.quads().stream())
        .toList();
  }

  @Test
  void actualCurvedRoadEdgesAreAxisAlignedAndVerticesAreOnTheVoxelGrid() {
    var r = road(1, 64);
    var q = voxel(r);
    assertFalse(q.isEmpty());
    for (var face : q)
      for (var v : List.of(face.a(), face.b(), face.c(), face.d())) {
        assertEquals(Math.rint(v.x() * 2), v.x() * 2, 1e-7);
        assertEquals(Math.rint(v.z() * 2), v.z() * 2, 1e-7);
      }
    assertTrue(q.stream().anyMatch(f -> Math.abs(f.normal().y()) < .1));
    assertTrue(
        q.stream()
            .allMatch(
                f -> {
                  var n = f.normal();
                  return Math.max(Math.abs(n.x()), Math.max(Math.abs(n.y()), Math.abs(n.z())))
                      > .999;
                }));
  }

  @Test
  void largeVoxelWallsMergeFacesWithoutMovingTheirExposedSide() {
    var wall=new RoadMeshBuilder.Quad(new V3(0,0,0),new V3(0,8,0),
        new V3(0,8,8),new V3(0,0,8),0xffaabbcc);
    var faces=VoxelMesher.structures(RoadMeshBuilder.sections(List.of(wall)),.25).stream()
        .flatMap(section->section.quads().stream()).toList();
    assertTrue(faces.size()<24,"Merge coplanar blocks in bounded tiles");
    var outside=faces.stream().filter(q->q.normal().x()>.99).toList();
    assertEquals(4,outside.size());
    assertEquals(64,outside.stream().mapToDouble(q->q.a().distance(q.b())*q.b().distance(q.c())).sum(),1e-7);
    assertTrue(outside.stream().allMatch(q->q.a().x()==0 && q.c().x()==0));
  }

  @Test
  void voxelMeshingDoesNotMoveTheUnderlyingSplineOrChangeCollision() {
    var r = road(1, 64);
    var before = r.samples(.5);
    var boxes = dev.jonny.createroads.collision.RoadCollisionRaster.build(r);
    voxel(r);
    assertEquals(before, r.samples(.5));
    assertEquals(boxes, dev.jonny.createroads.collision.RoadCollisionRaster.build(r));
  }

  @Test
  void matchingRoadTilesDoNotGenerateInteriorVerticalFaces() {
    var q =
        new RoadMeshBuilder.Quad(
            new V3(0, 64, 0), new V3(0, 64, 1), new V3(1, 64, 1), new V3(1, 64, 0), -1, 1, 0);
    var out = VoxelMesher.convert(RoadMeshBuilder.sections(List.of(q)), .5);
    var faces = out.stream().flatMap(s -> s.quads().stream()).toList();
    assertEquals(12, faces.size());
  }

  @Test
  void paintFollowsTheSameSteppedSlopeHeightAsItsParentSurface() {
    var base =
        new RoadMeshBuilder.Quad(
            new V3(0, 64, 0),
            new V3(0, 64.5, 2),
            new V3(2, 64.5, 2),
            new V3(2, 64, 0),
            0xff444444,
            1,
            0);
    var paint =
        new RoadMeshBuilder.Quad(
            base.a().add(0, .018, 0),
            base.b().add(0, .018, 0),
            base.c().add(0, .018, 0),
            base.d().add(0, .018, 0),
            -1,
            0,
            .018);
    var b =
        VoxelMesher.convert(RoadMeshBuilder.sections(List.of(base)), .5).stream()
            .flatMap(s -> s.quads().stream())
            .filter(q -> q.normal().y() > .9)
            .toList();
    var p =
        VoxelMesher.convert(RoadMeshBuilder.sections(List.of(paint)), .5).stream()
            .flatMap(s -> s.quads().stream())
            .toList();
    for (var q : p) {
      double x = (q.a().x() + q.c().x()) / 2, z = (q.a().z() + q.c().z()) / 2;
      var supporting =
          b.stream()
              .filter(v -> x >= v.a().x() && x <= v.c().x() && z >= v.a().z() && z <= v.c().z())
              .findFirst()
              .orElseThrow();
      assertEquals(.018, q.a().y() - supporting.a().y(), 1e-6);
    }
  }

  @Test
  void gradeSeparatedSplinesAreNotConnectedByVisualOverlap() {
    var a = road(1, 64);
    var b = road(1, 72);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            HybridRoutePlanner.route(
                List.of(a, b),
                List.of(),
                List.of(),
                Map.of(),
                a.at(0, 0).add(0, .0625, 0),
                b.at(0, 1).add(0, .0625, 0)));
  }

  @Test
  void oneWaySplineCannotBeRoutedBackwards() {
    var r = road(1, 64);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            HybridRoutePlanner.route(
                List.of(r),
                List.of(),
                List.of(),
                Map.of(),
                r.at(0, 1).add(0, .0625, 0),
                r.at(0, 0).add(0, .0625, 0)));
    assertTrue(
        HybridRoutePlanner.route(
                    List.of(r),
                    List.of(),
                    List.of(),
                    Map.of(),
                    r.at(0, 0).add(0, .0625, 0),
                    r.at(0, 1).add(0, .0625, 0))
                .size()
            > 10);
  }

  @Test
  void staticRoadAndSplineNeedAnExplicitAdapter() {
    var r = road(0, 64);
    var tile = new HybridRoutePlanner.StaticTile(new BlockPos(0, 63, 0), -1);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            HybridRoutePlanner.route(
                List.of(r),
                List.of(),
                List.of(tile),
                Map.of(),
                new V3(.5, 64, .5),
                r.at(0, 1).add(0, .0625, 0)));
  }

  @Test
  void prefabDimensionsAndExplicitDyeChoiceRoundTrip() {
    var s =
        new PrefabPlan.Spec(
            PrefabPlan.Kind.STRAIGHT,
            2,
            1,
            3,
            false,
            false,
            false,
            false,
            false,
            DyeColor.GRAY,
            DyeColor.WHITE,
            true);
    assertEquals(s, PrefabPlan.Spec.load(s.save()));
    assertEquals(9, s.width());
    for (int i = 0; i < 4; i++) {
      var pos = PrefabPlan.position(BlockPos.ZERO, 3, 12, i);
      var spec =
          new PrefabPlan.Spec(
              PrefabPlan.Kind.STRAIGHT,
              2,
              24,
              i,
              false,
              false,
              false,
              false,
              false,
              DyeColor.GRAY,
              DyeColor.WHITE);
      assertTrue(PrefabPlan.contains(BlockPos.ZERO, pos, spec));
      assertFalse(PrefabPlan.contains(BlockPos.ZERO, pos.above(), spec));
    }
  }

  @Test
  void materialDefaultsAreRealVanillaDyeColors() {
    assertEquals(DyeColor.GRAY, HybridBlocks.defaultColor("asphalt"));
    assertEquals(DyeColor.LIGHT_GRAY, HybridBlocks.defaultColor("concrete"));
    assertEquals(
        0xff000000 | DyeColor.GRAY.getTextureDiffuseColor(),
        RoadMeshBuilder.surfaceColor(RoadSettings.Surface.ASPHALT));
  }
}
