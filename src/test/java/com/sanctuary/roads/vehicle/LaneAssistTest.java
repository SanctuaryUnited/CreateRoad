package com.sanctuary.roads.vehicle;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import com.sanctuary.roads.core.DrivingPhysics;
import dev.jonny.createroads.road.RoadControlPoint;
import dev.jonny.createroads.road.RoadJunction;
import dev.jonny.createroads.road.RoadNetwork;
import dev.jonny.createroads.road.RoadPath;
import dev.jonny.createroads.road.RoadSettings;
import dev.jonny.createroads.road.RoadSpline;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LaneAssistTest {
  @Test
  void oneSteeringPressMovesAcrossALaneWithoutLosingSpeed() {
    var settings = RoadSettings.defaults().withForwardLanes(2);
    var road = road(new V3(0, 0, 0), new V3(0, 0, 64), 0, settings, List.of());
    var network = new RoadNetwork();
    network.put(road);
    var assist = new LaneAssist();
    var path = new RoadPath(road);
    var start = new LaneAssist.Location(path, 1, 1, 10);
    var destination = new LaneAssist.Location(path, 0, 1, 10);
    var position = start.point(10);
    double yaw = 0;
    double speed = .72;
    var lane = assist.locate(network, position, yaw, true);
    assertNotNull(lane);
    assertEquals(1, lane.lane());
    for (int tick = 0; tick < 11; tick++) {
      var guided = assist.guide(network, lane, position,
          new DrivingPhysics.State(0, speed, yaw), tick == 0 ? 1 : 0, false, speed, true);
      assertEquals(speed, Math.hypot(guided.vx(), guided.vz()), 1e-9);
      position = position.add(guided.vx(), 0, guided.vz());
      yaw = guided.yaw();
      lane = assist.locate(network, position, yaw, true);
      assertNotNull(lane);
    }
    assertEquals(0, lane.lane());
    assertEquals(destination.point(10).x(), position.x(), .2);
  }

  @Test
  void queuedTurnMovesThroughTheJunctionAndCommitsToTheExit() {
    var node = UUID.randomUUID();
    var center = new V3(0, 0, 24);
    var settings = RoadSettings.defaults().withForwardLanes(2);
    var before = road(new V3(0, 0, 0), center, 0, settings, List.of(node));
    var after = road(center, new V3(-40, 0, 24), 90, settings, List.of(node));
    var network = new RoadNetwork();
    network.put(before);
    network.put(after);
    network.put(new RoadJunction(node, center, List.of(
        new RoadJunction.Attachment(before.id(), 0, 1), new RoadJunction.Attachment(after.id(), 0, 0)),
        "branch", Set.of(), ""));
    var assist = new LaneAssist();
    var path = new RoadPath(before);
    var position = new LaneAssist.Location(path, 0, 1, 18).point(18);
    double speed = .72;
    double yaw = 0;
    assist.requestTurn(1);
    for (int tick = 0; tick < 28; tick++) {
      var lane = assist.locate(network, position, yaw, true);
      assertNotNull(lane);
      var guided = assist.guide(network, lane, position,
          new DrivingPhysics.State(0, speed, yaw), 0, false, speed, true);
      assertEquals(speed, Math.hypot(guided.vx(), guided.vz()), 1e-9);
      position = position.add(guided.vx(), 0, guided.vz());
      yaw = guided.yaw();
    }
    var exit = assist.locate(network, position, yaw, true);
    assertNotNull(exit);
    assertEquals(after.id(), exit.road().id());
    assertTrue(exit.distance() > 6);
  }

  private static RoadSpline road(V3 start, V3 end, double yaw, RoadSettings settings, List<UUID> junctions) {
    return new RoadSpline(UUID.randomUUID(), UUID.randomUUID(), 1,
        List.of(new RoadControlPoint(start, yaw), new RoadControlPoint(end, yaw)), settings, junctions);
  }
}
