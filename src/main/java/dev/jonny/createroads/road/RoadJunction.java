package dev.jonny.createroads.road;

import dev.jonny.createroads.math.V3;
import java.util.*;

/**
 * Parameter-space attachments preserve curves; bounded offsets join grid-aligned branch anchors.
 */
public record RoadJunction(
    UUID id,
    V3 position,
    List<Attachment> attachments,
    String kind,
    Set<String> turningRestrictions,
    String signalMetadata,
    Map<String, JunctionApproachStyle> markingOverrides) {
  public RoadJunction(
      UUID id,
      V3 position,
      List<Attachment> attachments,
      String kind,
      Set<String> restrictions,
      String signal) {
    this(id, position, attachments, kind, restrictions, signal, Map.of());
  }

  public RoadJunction withMarkings(Map<String, JunctionApproachStyle> styles) {
    return new RoadJunction(
        id, position, attachments, kind, turningRestrictions, signalMetadata, styles);
  }

  private static final String HIDDEN_GUIDES = "\ncreate_roads:hide_lane_guides";

  public boolean showLaneGuides() { return !signalMetadata.endsWith(HIDDEN_GUIDES); }

  public RoadJunction withLaneGuides(boolean visible) {
    if (visible == showLaneGuides()) return this;
    var metadata = visible
        ? signalMetadata.substring(0, signalMetadata.length() - HIDDEN_GUIDES.length())
        : signalMetadata + HIDDEN_GUIDES;
    return new RoadJunction(id, position, attachments, kind, turningRestrictions, metadata, markingOverrides);
  }

  public RoadJunction {
    markingOverrides = Map.copyOf(markingOverrides);
    if (markingOverrides.size() > 32)
      throw new IllegalArgumentException("Too many approach overrides.");
    attachments = List.copyOf(attachments);
    turningRestrictions = Set.copyOf(turningRestrictions);
  }

  public static final double MAX_HORIZONTAL_OFFSET = 1.5, MAX_VERTICAL_OFFSET = 0.6;

  public record Attachment(UUID road, int segment, double t, V3 offset, int lane) {
    public Attachment(UUID road, int segment, double t, V3 offset) {
      this(road, segment, t, offset, -1);
    }

    public Attachment(UUID road, int segment, double t) {
      this(road, segment, t, new V3(0, 0, 0), -1);
    }

    public Attachment {
      if (offset == null
          || !offset.finite()
          || offset.horizontal() > (lane >= 0 ? 32 : MAX_HORIZONTAL_OFFSET) + 1e-6
          || lane < -1
          || lane >= LaneLayout.MAX_LANES
          || Math.abs(offset.y()) > MAX_VERTICAL_OFFSET + 1e-6)
        throw new IllegalArgumentException("Connection offset is outside the junction footprint.");
    }

    public V3 position(RoadJunction junction) {
      return junction.position().add(offset);
    }
  }
}
