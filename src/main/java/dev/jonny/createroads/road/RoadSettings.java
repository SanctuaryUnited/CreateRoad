package dev.jonny.createroads.road;

import java.util.Set;

public record RoadSettings(
    int lanes,
    double laneWidth,
    double shoulder,
    Surface surface,
    boolean centerMarkings,
    boolean edgeMarkings,
    double grid,
    int yawStep,
    double verticalGrid,
    double elevation,
    double speedLimit,
    RoadMarkings junctionMarkings,
    TrafficSide trafficSide,
    int flow,
    int endLanes,
    double transitionLength,
    int forwardLanes,
    int transitionSide) {
  /** Compatibility constructor: zero retains the old centred, sequential taper layout. */
  public RoadSettings(
      int lanes,
      double laneWidth,
      double shoulder,
      Surface surface,
      boolean centerMarkings,
      boolean edgeMarkings,
      double grid,
      int yawStep,
      double verticalGrid,
      double elevation,
      double speedLimit,
      RoadMarkings junctionMarkings,
      TrafficSide trafficSide,
      int flow,
      int endLanes,
      double transitionLength,
      int forwardLanes) {
    this(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        junctionMarkings,
        trafficSide,
        flow,
        endLanes,
        transitionLength,
        forwardLanes,
        0);
  }

  /** +1 = physical left, -1 = physical right, viewed from A toward B. */
  public RoadSettings withTransitionSide(int side) {
    return new RoadSettings(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        junctionMarkings,
        trafficSide,
        flow,
        endLanes,
        transitionLength,
        forwardLanes,
        side);
  }

  public int extraRight() {
    return LaneLayout.addedOnNegativeEdge(lanes, endLanes, transitionSide);
  }

  public int extraLeft() {
    return Math.abs(endLanes - lanes) - extraRight();
  }

  public double laneWidthAt(int lane, double distance, double total) {
    return LaneLayout.laneWidth(lanes, endLanes, laneWidth, transitionSide,
        lane, laneCountAt(distance, total));
  }

  public double laneBoundaryAt(int boundary, double distance, double total) {
    return LaneLayout.boundary(lanes, endLanes, laneWidth, transitionSide,
        boundary, laneCountAt(distance, total));
  }

  public RoadSettings(
      int lanes,
      double laneWidth,
      double shoulder,
      Surface surface,
      boolean centerMarkings,
      boolean edgeMarkings,
      double grid,
      int yawStep,
      double verticalGrid,
      double elevation,
      double speedLimit,
      RoadMarkings junctionMarkings,
      TrafficSide trafficSide,
      int flow,
      int endLanes,
      double transitionLength) {
    this(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        junctionMarkings,
        trafficSide,
        flow,
        endLanes,
        transitionLength,
        -1);
  }

  public int forwardCount() {
    return flow > 0
        ? lanes
        : flow < 0 ? 0 : forwardLanes >= 0 ? forwardLanes : lanes == 1 ? 1 : lanes / 2;
  }

  public int medianBoundary() {
    int forward = forwardCount();
    if (transitioning() && transitionSide != 0 && endLanes > lanes)
      forward += trafficSide == TrafficSide.RIGHT ? extraRight() : extraLeft();
    int count = transitioning() && transitionSide != 0 ? maxLanes() : lanes;
    return trafficSide == TrafficSide.RIGHT ? forward : count - forward;
  }

  public RoadSettings withForwardLanes(int count) {
    return new RoadSettings(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        junctionMarkings,
        trafficSide,
        flow,
        endLanes,
        transitionLength,
        count,
        transitionSide);
  }

  /** Old settings constructors retain their exact two-way behavior on load. */
  public RoadSettings(
      int lanes,
      double laneWidth,
      double shoulder,
      Surface surface,
      boolean centerMarkings,
      boolean edgeMarkings,
      double grid,
      int yawStep,
      double verticalGrid,
      double elevation,
      double speedLimit,
      RoadMarkings junctionMarkings,
      TrafficSide trafficSide) {
    this(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        junctionMarkings,
        trafficSide,
        0,
        lanes,
        32);
  }

  /** 0 = legacy/two-way, +1 = along the spline, -1 = against the spline. */
  public RoadSettings withProfile(int flow, int endLanes, double length) {
    return new RoadSettings(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        junctionMarkings,
        trafficSide,
        flow,
        endLanes,
        length,
        forwardLanes,
        transitionSide);
  }

  public boolean transitioning() {
    return endLanes != lanes;
  }

  public int maxLanes() {
    return Math.max(lanes, endLanes);
  }

  public double maxWidth() {
    return maxLanes() * laneWidth + 2 * shoulder;
  }

  public double laneCountAt(double distance, double total) {
    return LaneLayout.count(lanes, endLanes, distance, total, transitionLength);
  }

  public double widthAt(double distance, double total) {
    return laneCountAt(distance, total) * laneWidth + 2 * shoulder;
  }

  public boolean sameDimensions(RoadSettings other) {
    return lanes == other.lanes
        && shoulder == other.shoulder
        && width() == other.width()
        && endLanes == other.endLanes
        && laneWidth == other.laneWidth
        && transitionLength == other.transitionLength
        && transitionSide == other.transitionSide;
  }

  public enum TrafficSide {
    RIGHT,
    LEFT
  }

  public RoadSettings(
      int lanes,
      double laneWidth,
      double shoulder,
      Surface surface,
      boolean centerMarkings,
      boolean edgeMarkings,
      double grid,
      int yawStep,
      double verticalGrid,
      double elevation,
      double speedLimit,
      RoadMarkings junctionMarkings) {
    this(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        junctionMarkings,
        TrafficSide.RIGHT);
  }

  public RoadSettings withTrafficSide(TrafficSide side) {
    return new RoadSettings(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        junctionMarkings,
        side,
        flow,
        endLanes,
        transitionLength,
        forwardLanes,
        transitionSide);
  }

  public RoadSettings(
      int lanes,
      double laneWidth,
      double shoulder,
      Surface surface,
      boolean centerMarkings,
      boolean edgeMarkings,
      double grid,
      int yawStep,
      double verticalGrid,
      double elevation,
      double speedLimit) {
    this(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        RoadMarkings.defaults());
  }

  public RoadSettings withJunctionMarkings(RoadMarkings markings) {
    return new RoadSettings(
        lanes,
        laneWidth,
        shoulder,
        surface,
        centerMarkings,
        edgeMarkings,
        grid,
        yawStep,
        verticalGrid,
        elevation,
        speedLimit,
        markings,
        trafficSide,
        flow,
        endLanes,
        transitionLength,
        forwardLanes,
        transitionSide);
  }

  public RoadSettings {
    if (surface != null && surface.racetrack()) {
      if (flow == 0) flow = 1;
      centerMarkings = false;
    }
  }

  public enum Surface {
    ASPHALT, CONCRETE, DIRT, RACETRACK_ASPHALT, RACETRACK_DIRT;

    public boolean racetrack() { return this == RACETRACK_ASPHALT || this == RACETRACK_DIRT; }
    public boolean loose() { return this == DIRT || this == RACETRACK_DIRT; }
    public boolean asphalt() { return this == ASPHALT || this == RACETRACK_ASPHALT; }

    @Override public String toString() {
      return switch (this) {
        case RACETRACK_ASPHALT -> "Racetrack Asphalt";
        case RACETRACK_DIRT -> "Racetrack Dirt / Sand";
        default -> name();
      };
    }
  }

  public static RoadSettings defaults() {
    return new RoadSettings(2, 3.5, 1.0, Surface.ASPHALT, true, true, 1, 15, 1, 0, 50);
  }

  public double width() {
    return lanes * laneWidth + 2 * shoulder;
  }

  public boolean valid() {
    return transitionSide >= -2
        && transitionSide <= 2
        && flow >= -1
        && flow <= 1
        && endLanes >= 1
        && endLanes <= LaneLayout.MAX_LANES
        && Double.isFinite(transitionLength)
        && transitionLength >= 8
        && transitionLength <= 256
        && (!transitioning() || flow != 0 || transitionSide != 0)
        && trafficSide != null
        && junctionMarkings != null
        && lanes >= 1
        && lanes <= LaneLayout.MAX_LANES
        && forwardLanes >= -1
        && forwardLanes <= lanes
        && Double.isFinite(laneWidth)
        && laneWidth >= 1
        && laneWidth <= 6
        && Double.isFinite(shoulder)
        && shoulder >= 0
        && shoulder <= 2
        && surface != null
        && Set.of(0d, 0.5, 1d, 2d, 4d, 8d).contains(grid)
        && Set.of(0, 15, 45, 90).contains(yawStep)
        && Set.of(0d, 0.5, 1d).contains(verticalGrid)
        && Double.isFinite(elevation)
        && Math.abs(elevation) <= 128
        && Double.isFinite(speedLimit)
        && speedLimit >= 5
        && speedLimit <= 200;
  }
}
