package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class TrafficPerformanceTest {
  @Test
  void rightHandTrafficIsOnPhysicalRightForEveryCompassHeadingAndLaneCount() {
    for (int yaw : new int[] {0, 45, 90, 135, 180, 225, 270, 315})
      for (int lanes : new int[] {2, 4, 6, 8}) {
        V3 forward = Snapping.direction(yaw), right = new V3(-forward.z(), 0, forward.x());
        var origin = new V3(100.5, 70, 100.5);
        var s =
            new RoadSettings(
                lanes, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50);
        var r =
            new RoadSpline(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                List.of(
                    new RoadControlPoint(origin, yaw),
                    new RoadControlPoint(origin.add(forward.mul(40)), yaw)),
                s,
                List.of());
        for (int lane = 0; lane < lanes; lane++) {
          var points = r.laneCenterline(lane, 1);
          V3 offset = points.getFirst().sub(origin);
          assertTrue(
              offset.dot(right.mul(r.laneDirection(lane))) > 0, "RHT yaw=" + yaw + " lane=" + lane);
          var left =
              new RoadSpline(
                  r.id(),
                  r.owner(),
                  2,
                  r.points(),
                  s.withTrafficSide(RoadSettings.TrafficSide.LEFT),
                  List.of());
          assertTrue(
              offset.dot(right.mul(left.laneDirection(lane))) < 0,
              "LHT must be on the physical left");
        }
      }
  }

  @Test
  void oneWayLaneDoesNotReverseAndInvalidLanesAreRejected() {
    var base = GeometryTest.straight(70);
    var s = new RoadSettings(1, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50);
    for (var side : RoadSettings.TrafficSide.values()) {
      var r =
          new RoadSpline(
              base.id(), base.owner(), 1, base.points(), s.withTrafficSide(side), List.of());
      assertEquals(1, r.laneDirection(0));
      assertThrows(IllegalArgumentException.class, () -> r.laneDirection(1));
    }
  }

  @Test
  void oldSavesRemainLeftHandWhileNewSettingsDefaultRightHand() {
    var s = new RoadSettings(2, 3, .5, RoadSettings.Surface.ASPHALT, true, true, 1, 45, 1, 0, 50);
    assertEquals(RoadSettings.TrafficSide.RIGHT, s.trafficSide());
    var old = RoadCodec.settings(s);
    old.remove("trafficSide");
    assertEquals(RoadSettings.TrafficSide.LEFT, RoadCodec.settings(old).trafficSide());
    for (var side : RoadSettings.TrafficSide.values()) {
      var value =
          s.withTrafficSide(side).withJunctionMarkings(new RoadMarkings(false, true, false));
      assertEquals(value, RoadCodec.settings(RoadCodec.settings(value)));
    }
  }

  @Test
  void convertingTrafficPreservesSplineGeometryAndLaneIds() {
    var r = Update020Test.wide(6);
    var converted =
        new RoadSpline(
            r.id(),
            r.owner(),
            r.revision() + 1,
            r.points(),
            r.settings().withTrafficSide(RoadSettings.TrafficSide.LEFT),
            r.junctions());
    assertEquals(r.points(), converted.points());
    assertEquals(r.samples(.5), converted.samples(.5));
    assertEquals(
        r.group().children().stream().map(RoadSplineGroup.LaneSpline::id).toList(),
        converted.group().children().stream().map(RoadSplineGroup.LaneSpline::id).toList());
    for (int lane = 0; lane < 6; lane++)
      assertEquals(-r.laneDirection(lane), converted.laneDirection(lane));
  }

  @Test
  void intersectionLeftAndRightArePhysicalMinecraftDirections() {
    for (int yaw : new int[] {0, 90, 180, 270}) {
      V3 f = Snapping.direction(yaw), r = new V3(-f.z(), 0, f.x());
      assertEquals(JunctionPaintBuilder.Turn.RIGHT, JunctionPaintBuilder.classifyTurn(f, r));
      assertEquals(JunctionPaintBuilder.Turn.LEFT, JunctionPaintBuilder.classifyTurn(f, r.mul(-1)));
      assertEquals(JunctionPaintBuilder.Turn.STRAIGHT, JunctionPaintBuilder.classifyTurn(f, f));
    }
  }

  @Test
  void preparedConversionRetainsColliderObjectsAndDoesNotMutatePublishedState() throws Exception {
    var n = new RoadNetwork();
    var r = GeometryTest.straight(70);
    n.put(r);
    n.refreshGeometry();
    var base = n.capture();
    V3 p = r.at(0, .5);
    var query = new AABB(p.x() - .1, p.y(), p.z() - .1, p.x() + .1, p.y() + .1, p.z() + .1);
    var before = base.collisions().query(query);
    assertFalse(before.isEmpty());
    var changed =
        new RoadSpline(
            r.id(),
            r.owner(),
            2,
            r.points(),
            r.settings().withTrafficSide(RoadSettings.TrafficSide.LEFT),
            r.junctions());
    var input = new GeometryState.Input(Map.of(changed.id(), changed), Map.of(), Map.of());
    var ready =
        CompletableFuture.supplyAsync(() -> GeometryState.build(base, input))
            .get(10, TimeUnit.SECONDS);
    assertTrue(ready.physicalUnchanged());
    assertSame(before.getFirst(), ready.collisions().query(query).getFirst());
    assertEquals(r, n.road(r.id()), "Preparation must not mutate the live network");
    var removed = GeometryState.build(base, new GeometryState.Input(Map.of(), Map.of(), Map.of()));
    assertTrue(removed.collisions().query(query).isEmpty());
    assertFalse(
        base.collisions().query(query).isEmpty(),
        "Deleting in a worker snapshot must not remove live collision");
    n.install(ready);
    assertEquals(changed, n.road(r.id()));
  }

  @Test
  void largeMeshSectionsAreBoundedWithoutDroppingQuads() {
    var q = RoadMeshBuilder.quads(GeometryTest.straight(70), 1).getFirst();
    var sections = RoadMeshBuilder.sections(Collections.nCopies(5000, q));
    assertEquals(5000, sections.stream().mapToInt(v -> v.quads().size()).sum());
    assertTrue(
        sections.stream().allMatch(v -> v.quads().size() <= RoadMeshBuilder.MAX_SECTION_QUADS));
  }

  private static class ManualExecutor extends AbstractExecutorService {
    final Deque<Runnable> commands = new ArrayDeque<>();

    public void shutdown() {}

    public List<Runnable> shutdownNow() {
      return List.of();
    }

    public boolean isShutdown() {
      return false;
    }

    public boolean isTerminated() {
      return false;
    }

    public boolean awaitTermination(long t, TimeUnit u) {
      return false;
    }

    public void execute(Runnable task) {
      commands.add(task);
    }

    void runNext() {
      commands.removeFirst().run();
    }
  }

  @Test
  void obsoleteGeometryIsCoalescedAndNeverPublished() {
    var executor = new ManualExecutor();
    var work = new LatestGeometry<Integer>(executor);
    work.request(() -> 1);
    for (int i = 2; i <= 100; i++) {
      final int value = i;
      work.request(() -> value);
    }
    assertEquals(1, executor.commands.size());
    assertNull(work.poll());
    executor.runNext();
    assertNull(work.poll(), "Obsolete first result must be discarded");
    assertEquals(1, executor.commands.size());
    executor.runNext();
    assertEquals(100, work.poll());
    work.request(() -> 200);
    work.clear();
    executor.runNext();
    assertNull(work.poll());
  }

  @Test
  void renderPassesShareBothTimeAndQuadBudgets() {
    var b = new GeometryWorkBudget(1024, 2_000_000);
    b.begin(1);
    b.record(512, 1_000_000);
    b.begin(1);
    assertTrue(b.allows(512));
    b.record(512, 1_000_000);
    assertFalse(b.allows(1));
    b.begin(2);
    assertTrue(b.allows(512));
    b.record(1, 2_000_000);
    assertFalse(b.allows(1));
  }
}
