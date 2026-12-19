package dev.jonny.createroads.module;

import java.util.*;

/** Staged gallery state shared by draft construction and built-road editing. */
public final class AttachmentDraft {
  private final UUID road;
  private final List<RoadModule> staged;

  public AttachmentDraft(UUID road, Collection<RoadModule> modules) {
    this.road = road;
    staged = new ArrayList<>(modules);
  }

  public List<RoadModule> modules() {
    return List.copyOf(staged);
  }

  public RoadModule find(String type, String style) {
    return staged.stream()
        .filter(
            m ->
                m.type().equals(type)
                    && (style == null || m.lightStyle().equals(style))
                    && (m.parameters().getOrDefault("gallery", "false").equals("true")
                        || m.from() == 0 && m.to() == 1
                        || type.equals("tunnel")
                        || type.equals("overpass")))
        .findFirst()
        .orElse(null);
  }

  public boolean side(String type, String style, boolean left) {
    return staged.stream()
        .anyMatch(
            m ->
                gallery(m, type, style)
                    && (m.side().equals("BOTH") || m.side().equals(left ? "LEFT" : "RIGHT")));
  }

  private static boolean gallery(RoadModule m, String type, String style) {
    return m.type().equals(type)
        && (style == null || m.lightStyle().equals(style))
        && (m.from() == 0 && m.to() == 1
            || m.parameters().getOrDefault("gallery", "false").equals("true"));
  }

  public void toggle(String type, String style, boolean left) {
    // Older gallery arrows must respect the independent edges created by the new Roller.
    var matches = staged.stream().filter(m -> gallery(m, type, style)).toList();
    if (matches.size() > 1) {
      var selected =
          matches.stream()
              .filter(m -> m.side().equals("BOTH") || m.side().equals(left ? "LEFT" : "RIGHT"))
              .findFirst()
              .orElse(null);
      if (selected != null) {
        staged.remove(selected);
        if (selected.side().equals("BOTH")) {
          var keep = new HashMap<>(selected.parameters());
          keep.put("side", left ? "RIGHT" : "LEFT");
          staged.add(new RoadModule(selected.id(), type, selected.roads(), keep, selected.piers()));
        }
      } else {
        var parameters = new HashMap<>(matches.getFirst().parameters());
        parameters.put("side", left ? "LEFT" : "RIGHT");
        var added = new RoadModule(UUID.randomUUID(), type, List.of(road), parameters);
        added.validate();
        staged.add(added);
      }
      return;
    }
    boolean l = side(type, style, true), r = side(type, style, false);
    if (left) l = !l;
    else r = !r;
    var old = find(type, style);
    if (!l && !r) {
      if (old != null) staged.remove(old);
      return;
    }
    var p = new HashMap<String, String>(old == null ? Map.of() : old.parameters());
    p.put("side", l && r ? "BOTH" : l ? "LEFT" : "RIGHT");
    if (style != null) p.put("lightStyle", style);
    if (type.equals("guardrail")) p.putIfAbsent("decorStyle", "STEEL");
    if (type.equals("barrier")) p.putIfAbsent("decorStyle", "SOLID");
    replace(type, style, p);
  }

  public RoadModule edge(String type, boolean left) {
    return staged.stream()
        .filter(
            m ->
                m.type().equals(type)
                    && (m.from() == 0 && m.to() == 1
                        || m.parameters().getOrDefault("gallery", "false").equals("true"))
                    && (m.side().equals("BOTH") || m.side().equals(left ? "LEFT" : "RIGHT")))
        .findFirst()
        .orElse(null);
  }

  public void edgeParameter(String type, boolean left, String key, String value) {
    var m = edge(type, left);
    if (m == null) return;
    isolate(m, left);
    m = edge(type, left);
    var p = new HashMap<>(m.parameters());
    p.put(key, value);
    var next = new RoadModule(m.id(), type, List.of(road), p);
    next.validate();
    staged.remove(m);
    staged.add(next);
  }

  private void isolate(RoadModule m, boolean left) {
    if (!m.side().equals("BOTH")) return;
    staged.remove(m);
    var keep = new HashMap<>(m.parameters());
    keep.put("side", left ? "RIGHT" : "LEFT");
    var edit = new HashMap<>(m.parameters());
    edit.put("side", left ? "LEFT" : "RIGHT");
    staged.add(new RoadModule(m.id(), m.type(), m.roads(), keep, m.piers()));
    staged.add(new RoadModule(UUID.randomUUID(), m.type(), m.roads(), edit, m.piers()));
  }

  public void toggleEdge(String type, boolean left) {
    var m = edge(type, left);
    if (m != null) {
      isolate(m, left);
      staged.remove(edge(type, left));
      return;
    }
    var p = new HashMap<String, String>();
    p.put("side", left ? "LEFT" : "RIGHT");
    p.put("gallery", "true");
    if (type.equals("guardrail")) p.put("decorStyle", "STEEL");
    if (type.equals("barrier")) p.put("decorStyle", "SOLID");
    var next = new RoadModule(UUID.randomUUID(), type, List.of(road), p);
    next.validate();
    staged.add(next);
  }

  public void setEnabled(String type, boolean enabled) {
    var old = find(type, null);
    if (enabled) {
      if (old == null) replace(type, null, Map.of());
    } else if (old != null) {
      staged.remove(old);
      if (type.equals("tunnel")) staged.removeIf(m -> m.type().equals("tunnel_light"));
    }
  }

  public void parameter(String type, String style, String key, String value) {
    var old = find(type, style);
    if (old == null) return;
    var p = new HashMap<>(old.parameters());
    p.put(key, value);
    if (key.equals("from") && Double.parseDouble(value) >= old.to()) p.put("to", "1");
    if (key.equals("to") && Double.parseDouble(value) <= old.from()) p.put("from", "0");
    replace(type, style, p);
  }

  private void replace(String type, String style, Map<String, String> parameters) {
    var old = find(type, style);
    var p = new HashMap<>(parameters);
    p.put("gallery", "true");
    var m = new RoadModule(old == null ? UUID.randomUUID() : old.id(), type, List.of(road), p);
    m.validate();
    if (old != null) staged.remove(old);
    staged.add(m);
  }
}
