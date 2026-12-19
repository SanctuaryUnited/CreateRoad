package dev.jonny.createroads.crossing;

import dev.jonny.createroads.math.V3;
import java.util.*;

/** Immutable world-space rail centreline, independent of optional Create classes. */
public record RailPath(
    String id, String dimension, List<V3> points, String startNode, String endNode) {
  /** Geometry-only callers can join exact endpoints; the live adapter supplies graph identities. */
  public RailPath(String id, String dimension, List<V3> points) {
    this(id, dimension, points, null, null);
  }

  public RailPath {
    points = List.copyOf(points);
    if (id == null
        || dimension == null
        || (startNode == null) != (endNode == null)
        || startNode != null && (startNode.isBlank() || endNode.isBlank())
        || points.size() < 2
        || points.size() > 4096
        || points.stream()
            .anyMatch(p -> !p.finite() || Math.abs(p.x()) > 30000000 || Math.abs(p.z()) > 30000000))
      throw new IllegalArgumentException("Invalid rail geometry.");
  }
}
