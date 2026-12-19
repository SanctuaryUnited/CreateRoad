package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;

class PhaseOneAnchorTest {
  private static final UUID OWNER = UUID.randomUUID();

  static RoadControlPoint point(double x, double z, UUID anchor, double yaw) {
    return new RoadControlPoint(new V3(x, 64, z), yaw, 0, 0, 1, 12, anchor);
  }

  static RoadSpline road(RoadControlPoint a, RoadControlPoint b) {
    return new RoadSpline(
        UUID.randomUUID(), OWNER, 1, List.of(a, b), RoadSettings.defaults(), List.of());
  }

  @Test
  void multipleRoadsAtOneParentAreOneValidConnectionPoint() {
    var a = point(.5, .5, UUID.randomUUID(), 0);
    var b = point(.5, 40.5, UUID.randomUUID(), 0);
    var c = point(-40.5, .5, UUID.randomUUID(), 90);
    var d = point(40.5, .5, UUID.randomUUID(), 270);
    var ab = road(a, b);
    var ac = road(a, c);
    var ad = road(a, d);
    var existing =
        new RoadJunction(
            UUID.randomUUID(),
            a.position(),
            List.of(
                new RoadJunction.Attachment(ab.id(), 0, 0),
                new RoadJunction.Attachment(ac.id(), 0, 0)),
            "GRID_CONNECTION",
            Set.of(),
            "");
    var plan =
        assertDoesNotThrow(
            () ->
                RoadConnections.plan(
                    ad,
                    null,
                    Map.of(ab.id(), ab, ac.id(), ac),
                    List.of(existing),
                    List.of(
                        new RoadConnections.Request(0, ab.id(), 1, 0, 0),
                        new RoadConnections.Request(0, ac.id(), 1, 0, 0))));
    assertTrue(
        plan.junctions().stream()
            .anyMatch(
                j ->
                    j.attachments().stream()
                        .map(RoadJunction.Attachment::road)
                        .collect(java.util.stream.Collectors.toSet())
                        .containsAll(Set.of(ab.id(), ac.id(), ad.id()))));
    assertEquals(ab.points(), plan.roads().get(ab.id()).points());
    assertEquals(ac.points(), plan.roads().get(ac.id()).points());
  }

  static void install(RoadNetwork n, RoadConnections.Plan plan) {
    plan.removedJunctions().forEach(n::removeJunction);
    plan.roads().values().forEach(n::put);
    plan.junctions().forEach(n::put);
  }

  static void connect(RoadNetwork n, RoadControlPoint a, RoadControlPoint b) {
    var p = AnchorConnections.parent(a);
    var q = AnchorConnections.parent(b);
    assertEquals("", AnchorConnections.invalid(p, q, n.roads()));
    install(
        n,
        RoadConnections.plan(
            road(a, b),
            null,
            n.input().roads(),
            n.junctions(),
            AnchorConnections.requests(p, q, n.roads())));
  }

  @Test
  void parentCanBranchAndContinueRepeatedlyThenReload() {
    var a = point(.5, .5, UUID.randomUUID(), 0);
    var b = point(.5, 40.5, UUID.randomUUID(), 0);
    var c = point(-40.5, .5, UUID.randomUUID(), 90);
    var d = point(40.5, .5, UUID.randomUUID(), 270);
    var e = point(.5, 80.5, UUID.randomUUID(), 0);
    var f = point(40.5, 40.5, UUID.randomUUID(), 270);
    var n = new RoadNetwork();
    connect(n, a, b);
    connect(n, a, c);
    connect(n, a, d);
    connect(n, b, e);
    connect(n, b, f);
    assertEquals(5, n.roads().size());
    assertEquals(2, n.junctions().size());
    assertTrue(n.junctions().stream().allMatch(j -> j.attachments().size() == 3));
    for (var r : n.roads()) for (var id : r.junctions()) assertNotNull(n.junction(id));
    var loaded = RoadNetwork.load(n.save(new CompoundTag(), null), null);
    assertEquals(n.input(), loaded.input());
  }

  @Test
  void oldPairNodesCollapseWithoutDanglingReferencesOrUnrelatedConnections() {
    var a = point(.5, .5, UUID.randomUUID(), 0);
    var ab = road(a, point(.5, 40.5, UUID.randomUUID(), 0));
    var ac = road(a, point(-40.5, .5, UUID.randomUUID(), 90));
    var ad = road(a, point(40.5, .5, UUID.randomUUID(), 270));
    var n = new RoadNetwork();
    var first =
        new RoadJunction(
            UUID.randomUUID(),
            a.position(),
            List.of(
                new RoadJunction.Attachment(ab.id(), 0, 0),
                new RoadJunction.Attachment(ac.id(), 0, 0)),
            "GRID_CONNECTION",
            Set.of(),
            "");
    var second =
        new RoadJunction(
            UUID.randomUUID(),
            a.position(),
            List.of(
                new RoadJunction.Attachment(ac.id(), 0, 0),
                new RoadJunction.Attachment(ad.id(), 0, 0)),
            "GRID_CONNECTION",
            Set.of(),
            "");
    for (var r : List.of(ab, ac, ad))
      n.put(
          new RoadSpline(
              r.id(),
              r.owner(),
              r.revision(),
              r.points(),
              r.settings(),
              List.of(first.id(), second.id())));
    n.put(first);
    n.put(second);
    var ae = road(a, point(-40.5, -40.5, UUID.randomUUID(), 180));
    var p = AnchorConnections.parent(a);
    var q = AnchorConnections.parent(ae.points().getLast());
    var plan =
        RoadConnections.plan(
            ae,
            null,
            n.input().roads(),
            n.junctions(),
            AnchorConnections.requests(p, q, n.roads()));
    install(n, plan);
    assertEquals(1, n.junctions().size());
    assertEquals(1, plan.removedJunctions().size());
    var id = n.junctions().iterator().next().id();
    for (var r : n.roads()) assertEquals(List.of(id), r.junctions());
  }

  @Test
  void unrelatedRoadAtSamePositionIsNotSilentlyConnected() {
    var a = point(.5, .5, UUID.randomUUID(), 0);
    var b = point(.5, 40.5, UUID.randomUUID(), 0);
    var unrelated =
        road(point(.5, .5, UUID.randomUUID(), 90), point(-40.5, .5, UUID.randomUUID(), 90));
    var n = new RoadNetwork();
    n.put(unrelated);
    connect(n, a, b);
    assertTrue(n.junctions().isEmpty());
    assertEquals(unrelated, n.road(unrelated.id()));
  }

  @Test
  void identicalRequestsAreIdempotentButDifferentDestinationsAreRejected() {
    var a = point(.5, .5, UUID.randomUUID(), 0);
    var parent = road(a, point(.5, 40.5, UUID.randomUUID(), 0));
    var child = road(a, point(40.5, .5, UUID.randomUUID(), 270));
    var request = new RoadConnections.Request(0, parent.id(), 1, 0, 0);
    var plan =
        RoadConnections.plan(
            child, null, Map.of(parent.id(), parent), List.of(), List.of(request, request));
    assertEquals(1, plan.junctions().size());
    assertEquals(2, plan.roads().get(parent.id()).revision());
    var conflicting = new RoadConnections.Request(0, parent.id(), 1, 0, .02);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            RoadConnections.plan(
                child,
                null,
                Map.of(parent.id(), parent),
                List.of(),
                List.of(request, conflicting)));
  }

  @Test
  void parentToChildAndChildToParentUseTheCorrectEndpointAndLane() {
    var parent = road(point(.5, .5, UUID.randomUUID(), 0), point(.5, 48.5, UUID.randomUUID(), 0));
    for (boolean childFirst : List.of(true, false)) {
      var child =
          AnchorConnections.child(parent, 0, 0, childFirst ? 0 : 1, RoadSettings.defaults());
      var other =
          AnchorConnections.parent(point(-40.5, childFirst ? -20.5 : 68.5, UUID.randomUUID(), 0));
      var start = childFirst ? child : other;
      var end = childFirst ? other : child;
      var links = AnchorConnections.requests(start, end, List.of(parent));
      assertEquals(1, links.size());
      assertEquals(childFirst ? 0 : 1, links.getFirst().point());
      assertEquals(0, links.getFirst().lane());
      var segment =
          new RoadSpline(
              UUID.randomUUID(),
              OWNER,
              1,
              AnchorConnections.points(start, end),
              RoadSettings.defaults(),
              List.of());
      var plan = RoadConnections.plan(segment, null, Map.of(parent.id(), parent), List.of(), links);
      var j = plan.junctions().getFirst();
      assertTrue(
          j.attachments().stream().anyMatch(at -> at.road().equals(parent.id()) && at.lane() == 0));
      assertEquals(parent.points(), plan.roads().get(parent.id()).points());
    }
  }

  @Test
  void invalidTargetsGiveSpecificFeedbackWithoutConsumingAValidStart() {
    var a = AnchorConnections.parent(point(.5, .5, UUID.randomUUID(), 0));
    var b = AnchorConnections.parent(point(.5, 40.5, UUID.randomUUID(), 0));
    assertTrue(AnchorConnections.invalid(a, a, List.of()).contains("different anchors"));
    assertTrue(AnchorConnections.invalid(a, null, List.of()).contains("Aim"));
    assertEquals("", AnchorConnections.invalid(a, b, List.of()));
    assertTrue(
        AnchorConnections.invalid(a, b, List.of(road(a.point(), b.point())))
            .contains("already have"));
  }

  @Test
  void arrowTransformMatchesMinecraftPlacementInEveryFifteenDegreeStep() {
    for (int yaw = 0; yaw < 360; yaw += 15) {
      double rotation = Math.toRadians(AnchorOrientation.modelRotation(yaw));
      var arrow = new V3(-Math.sin(rotation), 0, -Math.cos(rotation));
      assertTrue(arrow.distance(Snapping.direction(yaw)) < 1e-6, "yaw " + yaw);
    }
    assertEquals(180, AnchorOrientation.modelRotation(0));
    assertEquals(90, AnchorOrientation.modelRotation(90));
    assertEquals(0, AnchorOrientation.modelRotation(180));
    assertEquals(-90, AnchorOrientation.modelRotation(270));
  }

  @Test
  void constructionPresetCopiesValuesWithoutShapeIdentityPaintOrModules() {
    var source = road(point(.5, .5, UUID.randomUUID(), 0), point(.5, 40.5, UUID.randomUUID(), 0));
    var settings = RoadSettings.defaults().withForwardLanes(1);
    source =
        new RoadSpline(
            source.id(),
            source.owner(),
            1,
            source.points(),
            settings,
            List.of(),
            source.paint().withLaneColor(0, 14));
    var preset = RoadConstructionPreset.copy(source);
    var target =
        List.of(point(80.5, 80.5, UUID.randomUUID(), 90), point(40.5, 80.5, UUID.randomUUID(), 90));
    var result = preset.apply(target);
    assertEquals(settings, preset.settings());
    for (int i = 0; i < 2; i++) {
      assertEquals(target.get(i).position(), result.get(i).position());
      assertEquals(target.get(i).anchor(), result.get(i).anchor());
      assertEquals(target.get(i).yaw(), result.get(i).yaw());
    }
    assertEquals(Map.of(0, 14), source.paint().laneColors());
  }

  @Test
  void stickerMigrationPreservesEverythingElseAndRunsOnce() {
    var original = road(point(.5, .5, UUID.randomUUID(), 0), point(.5, 40.5, UUID.randomUUID(), 0));
    original =
        original.withPaint(
            original
                .paint()
                .withLaneColor(0, 11)
                .withShoulder(1, 5)
                .withBoundaries(
                    Map.of(
                        -1,
                        new RoadPaint.Boundary(
                            RoadPaint.Pattern.DOUBLE_DASHED,
                            0xaabbcc,
                            .12,
                            2,
                            4,
                            .3,
                            true,
                            true))));
    var module =
        new RoadModule(
            UUID.randomUUID(),
            "guardrail",
            List.of(original.id()),
            Map.of("side", "LEFT", "from", "0.2", "to", "0.8"));
    var n = new RoadNetwork();
    n.put(original);
    n.put(module);
    var tag = n.save(new CompoundTag(), null);
    tag.putInt("schema", 10);
    tag.remove("laneStickersRetiredV1");
    // Even unsupported/malformed old artwork must not discard its containing road.
    var bad = new CompoundTag();
    bad.putString("kind", "REMOVED_CUSTOM_STICKER");
    bad.putString("text", "old artwork");
    var stickers = new ListTag();
    stickers.add(bad);
    tag.getList("roads", 10).getCompound(0).getCompound("paint").put("stencils", stickers);
    var loaded = RoadNetwork.load(tag, null);
    assertEquals(original, loaded.road(original.id()));
    assertEquals(List.of(module), List.copyOf(loaded.modules()));
    assertTrue(loaded.road(original.id()).paint().stencils().isEmpty());
    assertTrue(loaded.isDirty());
    var saved = loaded.save(new CompoundTag(), null);
    assertEquals(17, saved.getInt("schema"));
    assertTrue(saved.getBoolean("laneStickersRetiredV1"));
    var again = RoadNetwork.load(saved, null);
    assertFalse(again.isDirty());
    assertEquals(loaded.input(), again.input());
    assertTrue(
        saved
            .getList("roads", 10)
            .getCompound(0)
            .getCompound("paint")
            .getList("stencils", 10)
            .isEmpty());
  }

  @Test
  void oldBlueprintPaintCannotReintroduceStickersOrLoseLaneSettings() {
    var paint = RoadPaint.defaults().withLaneColor(0, 14).withShoulder(-1, 4);
    var encoded = RoadCodec.paint(paint);
    var list = new ListTag();
    list.add(new CompoundTag());
    encoded.put("stencils", list);
    assertEquals(paint, RoadCodec.paint(encoded));
    assertNull(getClass().getResource("/assets/create_roads/paint_unicode.bin.gz"));
    assertThrows(
        ClassNotFoundException.class,
        () -> Class.forName("dev.jonny.createroads.road.StencilShapes"));
    assertThrows(
        ClassNotFoundException.class,
        () -> Class.forName("dev.jonny.createroads.client.PaintGalleryScreen"));
  }
}
