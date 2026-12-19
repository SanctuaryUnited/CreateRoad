package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.road.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaintStabilizationTest {
  @ParameterizedTest
  @CsvSource({
    "2,3,1,RIGHT", "2,3,-1,RIGHT", "3,2,1,RIGHT", "3,2,-1,RIGHT",
    "2,4,1,RIGHT", "4,2,-1,RIGHT", "2,3,1,LEFT", "2,3,-1,LEFT",
    "3,2,1,LEFT", "3,2,-1,LEFT", "2,4,-1,LEFT", "4,2,1,LEFT"
  })
  void newTwoWayTapersPassValidationAndRetainOpposingTravelDirections(
      int a, int b, int side, RoadSettings.TrafficSide traffic) {
    var base = PavementUpdateTest.road(a, b, side);
    int forward =
        a == 3 && b == 2
            ? ((traffic == RoadSettings.TrafficSide.RIGHT) == (side < 0) ? 2 : 1)
            : a / 2;
    var settings =
        base.settings().withProfile(0, b, 64).withTrafficSide(traffic).withForwardLanes(forward);
    assertTrue(settings.valid(), "New two-way profile must be buildable");
    var road =
        new RoadSpline(
            base.id(), base.owner(), base.revision(), base.points(), settings, base.junctions());
    var path = new RoadPath(road);
    assertEquals("", LaneTransitions.problem(road));
    for (double distance : new double[] {0, path.length}) {
      int along = 0, against = 0;
      var sample = path.at(distance);
      for (int lane = 0; lane < settings.maxLanes(); lane++) {
        if (path.laneWidth(lane, sample) < .1) continue;
        if (road.laneDirection(lane) == 1) along++;
        else against++;
      }
      assertTrue(along > 0 && against > 0, "Both directions must remain at each endpoint");
      assertEquals(distance == 0 ? a : b, along + against);
    }
    assertEquals(road, RoadCodec.road(RoadCodec.road(road)));
    assertFalse(settings.withTransitionSide(0).valid(), "Legacy two-way profile gate stays intact");
  }
}
