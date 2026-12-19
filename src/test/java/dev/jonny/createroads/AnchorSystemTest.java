package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class AnchorSystemTest {
  RoadControlPoint point(double z, double y) {
    return new RoadControlPoint(new V3(.5, y, z + .5), 0, 0, 0, 1, 12, UUID.randomUUID());
  }

  RoadSpline road(List<RoadControlPoint> points) {
    return new RoadSpline(
        UUID.randomUUID(), UUID.randomUUID(), 1, points, RoadSettings.defaults(), List.of());
  }

  @Test
  void defaultsAndFifteenDegreeSnappingRemainIndependentOfGrid() {
    assertEquals(3.5, RoadSettings.defaults().laneWidth());
    assertEquals(1, RoadSettings.defaults().shoulder());
    assertEquals(9, RoadSettings.defaults().width());
    for (int i = -720; i < 720; i++) {
      double yaw = Snapping.yaw(i, 15);
      assertEquals(0, yaw % 15, 1e-8);
    }
    var p = point(32, 70);
    var source = road(List.of(point(0, 64), p));
    var next = RoadConnections.snapChanges(source, null);
    assertEquals(p.anchor(), next.points().getLast().anchor());
    assertEquals(0, next.points().getLast().grade());
  }

  @Test
  void slopeHasExactLevelEndsNoUndershootAndSteadyMiddle() {
    var r = road(List.of(point(0, 64), point(90, 92)));
    assertEquals(64, r.at(0, 0).y());
    assertEquals(92, r.at(0, 1).y());
    assertEquals(0, r.tangent(0, 0).y(), 1e-9);
    assertEquals(0, r.tangent(0, 1).y(), 1e-9);
    double previous = 64;
    for (int i = 0; i <= 100; i++) {
      double y = r.at(0, i / 100d).y();
      assertTrue(y >= previous - 1e-9 && y <= 92);
      previous = y;
    }
    assertEquals(r.derivative(0, .4).y(), r.derivative(0, .6).y(), 1e-8);
    var flat = road(List.of(point(-30, 64), r.points().getFirst()));
    for (var sample : flat.samples(.2)) assertEquals(64, sample.position().y(), 1e-9);
  }

  @Test
  void tensionAffectsOnlyVerticalShapeAndRoundTrips() {
    var r = road(List.of(point(0, 64), point(90, 92)));
    var a = r.points().getFirst();
    var b = r.points().getLast();
    var changed =
        road(
            List.of(
                new RoadControlPoint(a.position(), a.yaw(), a.bank(), 0, 2, 24, a.anchor()),
                new RoadControlPoint(b.position(), b.yaw(), b.bank(), 0, 2, 24, b.anchor())));
    assertNotEquals(r.at(0, .1).y(), changed.at(0, .1).y());
    for (double t : new double[] {0, .1, .5, .9, 1}) {
      assertEquals(r.at(0, t).x(), changed.at(0, t).x(), 1e-9);
      assertEquals(r.at(0, t).z(), changed.at(0, t).z(), 1e-9);
    }
    assertEquals(changed, RoadCodec.road(RoadCodec.road(changed)));
    assertTrue(
        changed
                .at(0, .17)
                .distance(
                    changed.samples(.1).stream()
                        .min(Comparator.comparingDouble(s -> Math.abs(s.t() - .17)))
                        .orElseThrow()
                        .position())
            < .2);
  }

  @Test
  void laneChildrenAreAutomaticIncludingSingleLane() {
    for (int lanes : new int[] {1, 2, 4, 6, 8}) {
      var r = road(List.of(point(0, 64), point(40, 72)));
      r =
          new RoadSpline(
              r.id(),
              r.owner(),
              1,
              r.points(),
              new RoadSettings(
                  lanes, 3.5, 1, RoadSettings.Surface.ASPHALT, true, true, 1, 15, 1, 0, 50),
              List.of());
      assertEquals(lanes, r.group().children().size());
      var left = r.group().children().getFirst().at(0, .5);
      var right = r.group().children().getLast().at(0, .5);
      assertEquals((lanes - 1) * 3.5, left.distance(right), 1e-7);
    }
  }

  @Test
  void legacyConversionPreservesEveryCubicAndIndependentDecorations() {
    var old =
        road(
            List.of(
                new RoadControlPoint(new V3(.5, 64, .5), 0),
                new RoadControlPoint(new V3(5.5, 70, 28.5), 330),
                new RoadControlPoint(new V3(18.5, 72, 60.5), 0)));
    var rail =
        new RoadModule(
            UUID.randomUUID(),
            "guardrail",
            List.of(old.id()),
            Map.of("side", "LEFT", "from", ".1", "to", ".9"));
    var input = GeometryState.input(List.of(old), List.of(), List.of(rail));
    var converted = AnchorConversion.convert(input, old.id());
    assertEquals(2, converted.roads().size());
    assertEquals(1, converted.junctions().size());
    assertEquals(2, converted.modules().size());
    assertTrue(converted.modules().containsKey(rail.id()));
    for (var r : converted.roads().values()) {
      int segment = r.id().equals(old.id()) ? 0 : 1;
      for (int i = 0; i <= 100; i++)
        assertTrue(old.at(segment, i / 100d).distance(r.at(0, i / 100d)) < 1e-9);
      assertTrue(r.points().stream().allMatch(RoadControlPoint::anchored));
    }
    var net = new RoadNetwork();
    converted.roads().values().forEach(net::put);
    converted.junctions().values().forEach(net::put);
    converted.modules().values().forEach(net::put);
    var loaded = RoadNetwork.load(net.save(new CompoundTag(), null), null);
    assertEquals(new HashSet<>(net.roads()), new HashSet<>(loaded.roads()));
    assertEquals(new HashSet<>(net.modules()), new HashSet<>(loaded.modules()));
  }

  @Test
  void legacyConversionRejectsRampTopologyWithoutChangingInput() {
    var old = road(List.of(point(0, 64), point(32, 64)));
    var child = road(List.of(point(0, 64), point(32, 70)));
    var module = new RoadModule(UUID.randomUUID(), "ramp", List.of(old.id(), child.id()), Map.of());
    var input = GeometryState.input(List.of(old, child), List.of(), List.of(module));
    assertThrows(IllegalArgumentException.class, () -> AnchorConversion.convert(input, old.id()));
    assertEquals(2, input.roads().size());
  }

  @Test
  void manualJunctionOffsetsPersistAndDoNotChangePhysicalBoundary() {
    var a = road(List.of(point(0, 64), point(64, 64)));
    var b =
        road(
            List.of(
                new RoadControlPoint(new V3(-31.5, 64, 32.5), 270),
                new RoadControlPoint(new V3(32.5, 64, 32.5), 270)));
    var j =
        new RoadJunction(
            UUID.randomUUID(),
            a.at(0, .5),
            List.of(
                new RoadJunction.Attachment(a.id(), 0, .5),
                new RoadJunction.Attachment(b.id(), 0, .5)),
            "CROSSING",
            Set.of(),
            "");
    var updated =
        j.withMarkings(
            Map.of(
                JunctionApproachStyle.key(a.id(), 1),
                new JunctionApproachStyle(15, 19, 3, .4, .5, true, true)));
    assertEquals(updated, RoadCodec.junction(RoadCodec.junction(updated)));
    var n = new RoadNetwork();
    n.put(a);
    n.put(b);
    n.put(j);
    var base = n.capture();
    var ready =
        GeometryState.build(base, GeometryState.input(List.of(a, b), List.of(updated), List.of()));
    assertTrue(ready.physicalUnchanged());
    assertTrue(
        base.geometry()
            .patches()
            .getFirst()
            .deck()
            .equals(ready.geometry().patches().getFirst().deck()),
        "Marking edits retain the physical deck");
    assertNotEquals(
        base.geometry().patches().getFirst().quads(),
        ready.geometry().patches().getFirst().quads());
  }

  @Test
  void paintedConnectedRoadAndItsShoulderStillCollide() {
    var a = road(List.of(point(0, 64), point(64, 64)));
    var b =
        road(
            List.of(
                new RoadControlPoint(new V3(-31.5, 64, 32.5), 270),
                new RoadControlPoint(new V3(32.5, 64, 32.5), 270)));
    a = a.withPaint(a.paint().withStyle(3, 4, -1, 1, a.paint().stripe(), true, true));
    var node =
        new RoadJunction(
            UUID.randomUUID(),
            a.at(0, .5),
            List.of(
                new RoadJunction.Attachment(a.id(), 0, .5),
                new RoadJunction.Attachment(b.id(), 0, .5)),
            "CROSSING",
            Set.of(),
            "");
    var patches = JunctionMeshBuilder.build(Map.of(a.id(), a, b.id(), b), List.of(node), List.of());
    var index = new dev.jonny.createroads.collision.RoadCollisionIndex();
    index.put(a, patches);
    var sample = new RoadPath(a).at(4);
    for (double offset : new double[] {0, a.settings().width() / 2 - .2}) {
      var v = RoadMeshBuilder.edge(sample, offset, -.05);
      assertFalse(
          index
              .query(
                  new net.minecraft.world.phys.AABB(
                      v.x() - .05, v.y() - .05, v.z() - .05, v.x() + .05, v.y() + .05, v.z() + .05))
              .isEmpty(),
          "Color must never remove connected deck/shoulder collision");
    }
  }

  @Test
  void childLaneBranchCanJoinAnExistingFoldedCrossing() throws Exception {
    var root =
        net.minecraft.nbt.NbtIo.readCompressed(
            Objects.requireNonNull(
                getClass().getResourceAsStream("/fixtures/folded-anchor-network.nbt")),
            net.minecraft.nbt.NbtAccounter.unlimitedHeap());
    var net = RoadNetwork.load(root.getCompound("data"), null);
    assertEquals(3, net.roads().size());
    var parent =
        net.roads().stream()
            .filter(
                r ->
                    r.points().getFirst().position().z() == .5
                        && r.points().getLast().position().z() == 32.5)
            .findFirst()
            .orElseThrow();
    var hit = parent.nearest(new V3(2.25, -59, 24.5));
    var child =
        new RoadSpline(
            UUID.randomUUID(),
            parent.owner(),
            1,
            List.of(
                new RoadControlPoint(new V3(2.5, -59, 24.5), 180, 0, 0, 1, 12, UUID.randomUUID()),
                new RoadControlPoint(new V3(24.5, -59, -7.5), 270, 0, 0, 1, 12, UUID.randomUUID())),
            RoadSettings.defaults(),
            List.of());
    var base = net.capture();
    var crossings = base.connections().crossings(child, null);
    var plan =
        RoadConnections.plan(
            child,
            null,
            base.input().roads(),
            base.input().junctions().values(),
            List.of(
                new RoadConnections.Request(
                    0, parent.id(), parent.revision(), hit.segment(), hit.t(), 1)),
            crossings);
    var roads = new LinkedHashMap<>(base.input().roads());
    roads.putAll(plan.roads());
    var junctions = new LinkedHashMap<>(base.input().junctions());
    plan.junctions().forEach(j -> junctions.put(j.id(), j));
    var ready =
        GeometryState.build(
            base, new GeometryState.Input(roads, junctions, base.input().modules()));
    assertEquals(4, ready.input().roads().size());
    assertFalse(ready.geometry().patches().isEmpty());
  }

  @Test
  void vegetationFootprintIsElevationAwareAndWhitelistExcludesCrops() {
    var low = road(List.of(point(0, 64), point(20, 64)));
    var high = road(List.of(point(0, 80), point(20, 80)));
    var cells = RoadVegetation.footprint(high);
    assertTrue(cells.stream().allMatch(p -> p.getY() >= 79));
    assertTrue(Collections.disjoint(cells, RoadVegetation.footprint(low)));
    assertTrue(
        RoadVegetation.removable(
            net.minecraft.world.level.block.Blocks.DANDELION.defaultBlockState()));
    assertFalse(
        RoadVegetation.removable(net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState()));
    assertFalse(
        RoadVegetation.removable(
            net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState()));
  }
}
