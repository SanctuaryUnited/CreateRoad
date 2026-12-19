package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.paint.*;
import dev.jonny.createroads.parking.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class ParkingAndPlacementTest {
  static final UUID ID = new UUID(4, 5), OWNER = new UUID(2, 3);

  static RoadControlPoint anchor(double x, double y, double z) {
    return new RoadControlPoint(new V3(x, y, z), 0, 0, 0, 1, 12, UUID.randomUUID());
  }

  static ParkingLot.Draft lot(boolean flip) {
    return ParkingLot.create(
        ID, OWNER, anchor(.5, 64, .5), anchor(.5, 64, 40.5), new ParkingLot.Spec(18, 2.5, flip));
  }

  static RoadArtwork.Decal decal(boolean vertical, boolean clip, String text) {
    return new RoadArtwork.Decal(
        UUID.randomUUID(),
        RoadArtwork.Symbol.NUMBER,
        0,
        .5,
        1,
        0,
        0,
        0,
        .2,
        false,
        text,
        vertical,
        clip);
  }

  @Test
  void frontageDeterminesWidthAndBack() {
    var lot = lot(false);
    var r = lot.aisle();
    assertEquals(-8.5, r.points().getFirst().position().x(), 1e-6);
    assertEquals(40, new RoadPath(r).length, 1e-6);
    assertEquals(9.5, lot(true).aisle().points().getFirst().position().x(), 1e-6);
    assertEquals(32, ParkingLot.spaces(r, lot.module()));
  }

  @Test
  void automaticAislePortsStableAndSpaced() {
    var a = lot(false);
    var b = lot(false);
    assertEquals(a.aisle().points(), b.aisle().points());
    assertEquals(3, a.aisle().points().size());
    assertTrue(a.aisle().points().stream().allMatch(RoadControlPoint::anchored));
  }

  @Test
  void rejectInvalidParkingDimensions() {
    assertThrows(IllegalArgumentException.class, () -> new ParkingLot.Spec(Double.NaN, 2.5, false));
    assertThrows(IllegalArgumentException.class, () -> new ParkingLot.Spec(.5, 2.5, false));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            ParkingLot.create(
                ID,
                OWNER,
                anchor(0, 64, 0),
                anchor(20, 65, 0),
                new ParkingLot.Spec(18, 2.5, false)));
  }

  @Test
  void parkingHasNoDuplicateAsphaltAndHasPhysicalSurface() {
    var lot = lot(false);
    var mesh = ParkingMesh.build(lot.module(), lot.aisle(), List.of());
    assertFalse(mesh.collision().isEmpty());
    var path = new RoadPath(lot.aisle());
    for (var q : mesh.quads())
      if (q.color() == RoadMeshBuilder.surfaceColor(RoadSettings.Surface.ASPHALT)) {
        double x =
            q.a()
                .add(q.b())
                .add(q.c())
                .add(q.d())
                .mul(.25)
                .sub(path.at(0).position())
                .dot(path.at(0).right());
        assertTrue(Math.abs(x) >= 3.5 - 1e-5);
        assertTrue(q.normal().y() > 0);
      }
    assertTrue(
        mesh.collision().stream()
            .anyMatch(b -> b.x0() <= -15 && b.x1() >= -15 && b.z0() <= 20 && b.z1() >= 20));
  }

  @Test
  void paintLayoutAndClippingRoundTrip() {
    var a = new RoadArtwork(List.of(), List.of(decal(true, false, "2026")), List.of());
    assertEquals(a, ArtworkCodec.read(ArtworkCodec.write(a)));
  }

  @Test
  void oldPaintDefaultsHorizontalAndClipped() {
    var tag =
        ArtworkCodec.write(
            new RoadArtwork(List.of(), List.of(decal(false, true, "25")), List.of()));
    var d = tag.getList("decals", 10).getCompound(0);
    d.remove("vertical");
    d.remove("allowClipping");
    var decoded = ArtworkCodec.read(tag).decals().getFirst();
    assertFalse(decoded.vertical());
    assertTrue(decoded.allowClipping());
  }

  @Test
  void verticalNumbersKeepIndividualGlyphCells() {
    var horizontal = PavementAtlas.shape(RoadArtwork.Symbol.NUMBER, "2026", .2, false);
    var vertical = PavementAtlas.shape(RoadArtwork.Symbol.NUMBER, "2026", .2, true);
    assertFalse(vertical.isEmpty());
    assertNotEquals(horizontal, vertical);
    for (int i = 0; i < 4; i++) {
      final int cell = i;
      assertTrue(vertical.stream().anyMatch(r -> r.y() >= cell * .25 && r.y() < (cell + 1) * .25));
    }
  }

  @Test
  void japaneseVerticalSupportsGlyphs() {
    assertTrue(PavementAtlas.supports("止まれ"));
    assertFalse(PavementAtlas.shape(RoadArtwork.Symbol.TEXT, "止まれ", .2, true).isEmpty());
  }

  @Test
  void verticalNumberFootprintAndClipping() {
    var road = lot(false).aisle();
    assertTrue(
        DecalPlacement.length(road, decal(true, false, "2026"))
            > DecalPlacement.length(road, decal(false, false, "2026")));
    assertEquals("", DecalPlacement.invalid(road, decal(true, false, "2026")));
    assertFalse(DecalPlacement.invalid(road, decal(true, false, "2026202620262026")).isBlank());
    assertFalse(DecalPlacement.outline(road, decal(true, false, "2026"), -1).isEmpty());
  }

  @Test
  void arcDistanceSnapModes() {
    assertEquals(10.5, DecalPlacement.snap(10.33, 40, .5));
    assertEquals(10, DecalPlacement.snap(10.33, 40, 1));
    assertEquals(10.33, DecalPlacement.snap(10.33, 40, 0));
    assertEquals(40, DecalPlacement.snap(41, 40, .5));
  }

  @Test
  void parkingSurvivesCodecAndNetworkSave() {
    var lot = lot(false);
    assertEquals(lot.module(), RoadCodec.module(RoadCodec.module(lot.module())));
    var net = new RoadNetwork();
    net.put(lot.aisle());
    net.put(lot.module());
    var restored = RoadNetwork.load(net.save(new net.minecraft.nbt.CompoundTag(), null), null);
    assertEquals(1, restored.modules().size());
    assertEquals(lot.aisle(), restored.road(ID));
  }

  @Test
  void intermediateParkingParentHasConnectionRequest() {
    var lot = lot(false);
    var r = lot.aisle();
    var start = dev.jonny.createroads.anchor.AnchorConnections.parent(r.points().get(1));
    var end = dev.jonny.createroads.anchor.AnchorConnections.parent(anchor(-35, 64, 20.5));
    var links = dev.jonny.createroads.anchor.AnchorConnections.requests(start, end, List.of(r));
    assertEquals(1, links.size());
    assertEquals(1, links.getFirst().segment());
    assertEquals(0, links.getFirst().t());
  }

  @Test
  void pickingVerticalTextUsesItsWholeFootprint() {
    var r = lot(false).aisle();
    var p = new RoadPath(r);
    var d = decal(true, false, "2026");
    assertTrue(
        DecalPlacement.contains(p, d, p.length * .5 + 4, p.laneOffset(0, p.at(p.length * .5 + 4))));
    assertFalse(
        DecalPlacement.contains(p, d, p.length * .5 + 4, p.laneOffset(1, p.at(p.length * .5 + 4))));
  }

  @Test
  void rotatedOversizeAndEndpointPlacementsAreRejected() {
    var r = lot(false).aisle();
    var d =
        new RoadArtwork.Decal(
            UUID.randomUUID(),
            RoadArtwork.Symbol.STRAIGHT,
            0,
            .5,
            2,
            0,
            45,
            0,
            .2,
            false,
            "",
            false,
            false);
    assertFalse(DecalPlacement.invalid(r, d).isBlank());
    var atEnd = decal(true, false, "2026").at(UUID.randomUUID(), 0, .99);
    assertFalse(DecalPlacement.invalid(r, atEnd).isBlank());
  }
}
