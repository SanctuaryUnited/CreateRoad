package dev.jonny.createroads.road;

/**
 * Distances run outward from the junction along each attached road. -1 retains automatic layout.
 */
public record JunctionApproachStyle(
    double crosswalk,
    double stop,
    double depth,
    double stripe,
    double gap,
    boolean crosswalkVisible,
    boolean stopVisible,
    double arrow) {
  public JunctionApproachStyle(double crosswalk, double stop, double depth, double stripe, double gap,
      boolean crosswalkVisible, boolean stopVisible) {
    this(crosswalk, stop, depth, stripe, gap, crosswalkVisible, stopVisible, -1);
  }

  public JunctionApproachStyle withArrow(double value) {
    return new JunctionApproachStyle(crosswalk, stop, depth, stripe, gap, crosswalkVisible, stopVisible, value);
  }

  public JunctionApproachStyle {
    if (!Double.isFinite(crosswalk)
        || !Double.isFinite(arrow) || arrow < -1 || arrow > 96
        || crosswalk < -1
        || crosswalk > 96
        || !Double.isFinite(stop)
        || stop < -1
        || stop > 96
        || !Double.isFinite(depth)
        || depth < .5
        || depth > 8
        || !Double.isFinite(stripe)
        || stripe < .2
        || stripe > 1
        || !Double.isFinite(gap)
        || gap < .2
        || gap > 2.5)
      throw new IllegalArgumentException("Invalid intersection marking dimensions.");
  }

  public static double available(
      RoadJunction junction, String key, java.util.Map<java.util.UUID, RoadSpline> roads) {
    for (var a : junction.attachments()) {
      if (!key.equals(key(a.road(), 1)) && !key.equals(key(a.road(), -1))) continue;
      var r = roads.get(a.road());
      if (r == null) return 0;
      var path = new RoadPath(r);
      double anchor = path.distance(a.segment(), a.t());
      return key.endsWith(":-1") ? anchor : path.length - anchor;
    }
    return 0;
  }

  public boolean fits(double available) {
    return (!crosswalkVisible || crosswalk < 0 || crosswalk + depth + .1 <= available)
        && (!stopVisible || stop < 0 || stop + .3 <= available)
        && (arrow < 0 || arrow + 3 < available);
  }

  public static JunctionApproachStyle defaults() {
    return new JunctionApproachStyle(-1, -1, 2.4, .5, .45, true, true);
  }

  public static String key(java.util.UUID road, int sign) {
    return road + ":" + sign;
  }
}
