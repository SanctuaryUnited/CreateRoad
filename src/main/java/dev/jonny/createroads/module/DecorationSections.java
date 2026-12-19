package dev.jonny.createroads.module;

import java.util.*;

/** Pure section operations; editing a span never modifies its road or neighbors. */
public final class DecorationSections {
  private DecorationSections() {}

  public static RoadModule defaults(UUID road, String type, String style) {
    var p = new HashMap<String, String>();
    p.put("side", "BOTH");
    if (type.equals("overpass")) {
      p.put("deckExtra", "2");
      p.put("deckThickness", ".5");
      p.put("supportMode", "AUTO");
    }
    if (type.equals("guardrail")) p.put("decorStyle", style == null ? "WOOD_POST" : style);
    if (type.equals("street_light")) {
      p.put("lightStyle", style == null ? "SINGLE_ARM" : style);
      p.put("height", "8");
    }
    return new RoadModule(UUID.randomUUID(), type, List.of(road), p);
  }

  public static RoadModule parameter(RoadModule m, String key, String value) {
    var p = new HashMap<>(m.parameters());
    p.put(key, value);
    p.remove("gallery");
    var next = new RoadModule(m.id(), m.type(), m.roads(), p);
    next.validate();
    return next;
  }

  public static RoadModule span(RoadModule m, double a, double b, double length) {
    if (!Double.isFinite(a)
        || !Double.isFinite(b)
        || !Double.isFinite(length)
        || length <= 0
        || Math.abs(b - a) < .25
        || Math.min(a, b) < 0
        || Math.max(a, b) > length + 1e-6)
      throw new IllegalArgumentException(
          "Choose a section of at least 0.25 blocks within this road.");
    var p = new HashMap<>(m.parameters());
    p.put("from", Double.toString(Math.min(a, b) / length));
    p.put("to", Double.toString(Math.max(a, b) / length));
    p.remove("gallery");
    var next = new RoadModule(m.id(), m.type(), m.roads(), p);
    next.validate();
    return next;
  }

  public static List<RoadModule> split(RoadModule m, double station, double gap, double length) {
    if (m.type().equals("tunnel") || m.type().equals("overpass"))
      throw new IllegalArgumentException(
          "Split rails, barriers or lights; structural modules use one span per road.");
    double at = station * length;
    var a = span(m, m.from() * length, at - gap / 2, length);
    var b = span(m, at + gap / 2, m.to() * length, length);
    return List.of(a, new RoadModule(UUID.randomUUID(), b.type(), b.roads(), b.parameters()));
  }
}
