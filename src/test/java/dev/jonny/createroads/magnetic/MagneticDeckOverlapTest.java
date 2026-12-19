package dev.jonny.createroads.magnetic;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadMeshBuilder;
import dev.jonny.createroads.road.RoadMeshBuilder.Quad;
import dev.jonny.createroads.voxel.VoxelMesher;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class MagneticDeckOverlapTest {
  private static final double Y = 4.0625;

  @Test
  void clipsAsphaltAndPaintAtAnAngledTransitionWithoutMovingTheRoad() {
    var track = track(new BlockPos(0, 4, 0), new BlockPos(8, 4, 8), 315);
    var overlap = new MagneticDeckOverlap(List.of(track), ignored -> List.of());
    var face = rectangle(-6, -6, 15, 15, Y, 1, 0);
    var marking = rectangle(-6, -6, 15, 15, Y + .027, 0, .027);
    double expected = 21 * 21 - track.width * track.length;
    var asphalt = clip(overlap, face);
    var paint = clip(overlap, marking);
    assertEquals(expected, area(asphalt), 1e-5);
    assertEquals(expected, area(paint), 1e-5);
    assertTrue(asphalt.stream().allMatch(q -> q.texture() == 1 && q.offset() == 0
        && Math.abs(q.a().y() - Y) < 1e-8));
    assertTrue(paint.stream().allMatch(q -> q.texture() == 0 && q.offset() == .027
        && Math.abs(q.a().y() - Y - .027) < 1e-8));
  }

  @Test
  void retainsGradeSeparatedAndInvertedDecksAtFarWorldCoordinates() {
    int x = 29_000_000, z = -29_000_000;
    var track = track(new BlockPos(x, 4, z), new BlockPos(x, 4, z + 12), 0);
    var overlap = new MagneticDeckOverlap(List.of(track), ignored -> List.of());
    var above = rectangle(x - 6, z + 2, x + 7, z + 6, Y + 1, 1, 0);
    var below = rectangle(x - 6, z + 2, x + 7, z + 6, Y - 1, 1, 0);
    assertEquals(List.of(above), clip(overlap, above));
    assertEquals(List.of(below), clip(overlap, below));
    var flush = rectangle(x - 6, z + 2, x + 7, z + 6, Y, 1, 0);
    assertEquals(13 * 4 - 4 * track.width, area(clip(overlap, flush)), 1e-6);

    var a = new MagneticTrack.Port(new BlockPos(x, 4, z), Direction.DOWN, 0, 0, 0, true);
    var b = new MagneticTrack.Port(new BlockPos(x, 4, z + 12), Direction.DOWN, 0, 0, 0, true);
    var inverted = new MagneticTrack(UUID.randomUUID(), UUID.randomUUID(), a, b, 4);
    var invertedOverlap = new MagneticDeckOverlap(List.of(inverted), ignored -> List.of());
    var sameLevel = rectangle(x - 6, z + 2, x + 7, z + 6, inverted.at(0).position().y(), 1, 0);
    assertEquals(List.of(sameLevel), clip(invertedOverlap, sameLevel));
  }

  @Test
  void leavesTheLowerRoadIntactOnceTheRampGainsClearance() {
    var a = new MagneticTrack.Port(new BlockPos(0, 4, 0), Direction.UP, 0, 0, 0, false);
    var b = new MagneticTrack.Port(new BlockPos(0, 7, 12), Direction.UP, 0, 0, 0, true);
    var ramp = new MagneticTrack(UUID.randomUUID(), UUID.randomUUID(), a, b, 4);
    var overlap = new MagneticDeckOverlap(List.of(ramp), ignored -> List.of());
    var approach = rectangle(-1, .6, 1, .9, Y, 1, 0);
    var underRamp = rectangle(-1, 6, 1, 7, Y, 1, 0);
    assertTrue(clip(overlap, approach).isEmpty());
    assertEquals(List.of(underRamp), clip(overlap, underRamp));
  }

  @Test
  void leavesAsphaltBelowANearbyMagneticDeckWhole() {
    var track = track(new BlockPos(0,4,0),new BlockPos(0,4,12),0);
    var overlap = new MagneticDeckOverlap(List.of(track),ignored -> List.of());
    var underneath = rectangle(-4,2,5,7,Y-.16,1,0);
    assertEquals(List.of(underneath),clip(overlap,underneath));
  }

  @Test
  void clipsAfterVoxelConversionSoNoSquareEdgesCoverTheMagneticDeck() {
    var track = track(new BlockPos(0, 4, 0), new BlockPos(0, 4, 12), 0);
    var overlap = new MagneticDeckOverlap(List.of(track), ignored -> List.of());
    var road = rectangle(-3, 3, 4, 5, Y, 1, 0);
    var voxel = VoxelMesher.convert(RoadMeshBuilder.sections(List.of(road)), .5);
    var output = overlap.clipSections(voxel).stream().flatMap(s -> s.quads().stream()).toList();
    var top = output.stream().filter(q -> q.normal().y() > .95).toList();
    assertEquals((7 - track.width) * 2, area(top), 1e-7);
  }

  private static MagneticTrack track(BlockPos a, BlockPos b, double yaw) {
    var first = new MagneticTrack.Port(a, Direction.UP, yaw, 0, 0, false);
    var last = new MagneticTrack.Port(b, Direction.UP, yaw, 0, 0, true);
    return new MagneticTrack(UUID.randomUUID(), UUID.randomUUID(), first, last, 4);
  }

  private static List<Quad> clip(MagneticDeckOverlap overlap, Quad face) {
    return overlap.clipSections(RoadMeshBuilder.sections(List.of(face))).stream()
        .flatMap(section -> section.quads().stream()).toList();
  }

  private static Quad rectangle(double minX, double minZ, double maxX, double maxZ,
      double y, int texture, double lift) {
    return new Quad(new V3(minX, y, minZ), new V3(minX, y, maxZ),
        new V3(maxX, y, maxZ), new V3(maxX, y, minZ), 0xff334455, texture, lift);
  }

  private static double area(List<Quad> faces) {
    double area = 0;
    for (var q : faces) {
      var across = q.c().sub(q.a());
      area += (MagneticTrack.cross(q.b().sub(q.a()), across).length()
          + MagneticTrack.cross(across, q.d().sub(q.a())).length()) / 2;
    }
    return area;
  }
}
