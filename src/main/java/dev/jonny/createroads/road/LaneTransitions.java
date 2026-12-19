package dev.jonny.createroads.road;

/** Connection endpoints stay authored; lane slots, not snapped anchors, absorb the taper. */
public final class LaneTransitions {
  private LaneTransitions() {}

  public static double minimumLength(RoadSettings s) {
    return Math.max(6, Math.abs(s.endLanes() - s.lanes()) * s.laneWidth() * 3);
  }

  public static boolean keepsChild(
      RoadSpline before, RoadSpline after, int lane, int segment, double t) {
    try {
      return RoadConnections.lanePoint(before, lane, segment, t)
              .distance(RoadConnections.lanePoint(after, lane, segment, t))
          < .02;
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  public static String problem(RoadSpline road) {
    var s = road.settings();
    if (!s.transitioning() || s.transitionSide() == 0) return "";
    double available = new RoadPath(road).length;
    if (Math.min(available, s.transitionLength()) + 1e-6 < minimumLength(s))
      return "Transition needs at least "
          + Math.round(minimumLength(s) * 10) / 10d
          + " blocks. Increase taper length or move B farther away.";
    return "";
  }
}
