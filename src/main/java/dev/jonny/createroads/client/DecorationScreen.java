package dev.jonny.createroads.client;

import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;

/** Staged roadside editor. Apply is one authoritative Roller transaction with undo. */
public final class DecorationScreen extends ToolPanelScreen {
  public final RoadSpline source;
  private final PaintWorkbenchScreen parent;
  private final RoadPaint paint;
  private final List<RoadModule> draft = new ArrayList<>();
  private final List<Runnable> validators = new ArrayList<>();
  private final Map<EditBox, String> invalidFields = new HashMap<>();
  private UUID selected;
  private final Map<UUID, List<RoadModule>> extraDrafts = new LinkedHashMap<>();
  private final Map<UUID, RoadSpline> routeRoads = new LinkedHashMap<>();
  private final Map<UUID, UUID> routeIds = new HashMap<>();
  private List<RoadModule> routeBase;
  private Map<UUID, List<RoadModule>> routeExtrasBase;
  private RoadModule routeTemplate;
  private double gap = 1, splitAt, step = 1, moveBy;
  private boolean measuring;
  private String previewProblem = "";

  private record Icon(int x, int y, String type, String style) {}

  private final List<Icon> icons = new ArrayList<>();
  private static final String[] TYPES = {"barrier", "guardrail", "street_light", "overpass"};
  private static final String[] LIGHTS = {"SINGLE_ARM", "DOUBLE_ARM", "CURVED"};

  public DecorationScreen(RoadSpline source, PaintWorkbenchScreen parent, RoadPaint paint) {
    super("ROADSIDE / STRUCTURES");
    this.source = source;
    this.parent = parent;
    this.paint = paint;
    ClientRoads.MODULES.values().stream()
        .filter(m -> m.attachment() && m.roads().contains(source.id()))
        .sorted(Comparator.comparing(RoadModule::id))
        .forEach(draft::add);
    selected = draft.isEmpty() ? null : draft.getFirst().id();
    splitAt = new RoadPath(source).length / 2;
  }

  private double length() {
    return new RoadPath(source).length;
  }

  private RoadModule current() {
    return draft.stream().filter(m -> m.id().equals(selected)).findFirst().orElse(null);
  }

  private void replace(RoadModule m) {
    draft.removeIf(old -> old.id().equals(m.id()));
    draft.add(m);
    selected = m.id();
  }

  private void param(String key, String value) {
    var m = current();
    if (m != null) replace(DecorationSections.parameter(m, key, value));
  }

  private void add(String type, String style) {
    if ((type.equals("overpass") || type.equals("tunnel"))
        && draft.stream().anyMatch(m -> m.type().equals(type)))
      throw new IllegalArgumentException("Select the existing " + type + " section to edit it.");
    var m = DecorationSections.defaults(source.id(), type, style);
    replace(m);
    tab = 1;
  }

  @Override
  protected String[] tabs() {
    return new String[] {"Gallery", "Section", "Structure"};
  }

  @Override
  protected String help() {
    return "Roller decorations • A → B follows road edges • Esc: cancel staged changes";
  }

  @Override
  protected String summary() {
    return previewProblem.isBlank() ? draft.size() + " attachments • Preview only" : previewProblem;
  }

  @Override
  protected void init() {
    validators.clear();
    invalidFields.clear();
    icons.clear();
    super.init();
    preview();
  }

  @Override
  protected void changed() {
    preview();
  }

  @Override
  protected void contents() {
    if (tab == 0) {
      gallery("barrier", null, "Concrete barrier");
      gallery("guardrail", "WOOD_POST", "Wood-post guardrail");
      gallery("guardrail", "STEEL", "Steel-post guardrail");
      gallery("street_light", "SINGLE_ARM", "Single-arm light");
      gallery("street_light", "DOUBLE_ARM", "Double-arm light");
      gallery("street_light", "CURVED", "Curved-arm light");
      gallery("overpass", null, "Wide overpass deck");
      row(
          "Back to Paint Roller",
          () -> {
            EditorPreview.clearPreview();
            minecraft.setScreen(parent);
          });
      for (var m : List.copyOf(draft))
        row(
            (m.id().equals(selected) ? "✓ " : "") + label(m),
            () -> {
              selected = m.id();
              tab = m.type().equals("overpass") ? 2 : 1;
            });
      return;
    }
    var m = current();
    if (m == null) {
      row("Choose a decoration in Gallery", () -> tab = 0);
      return;
    }
    row(
        "Selected: " + label(m),
        () -> {
          int i = draft.indexOf(current());
          selected = draft.get((i + 1) % draft.size()).id();
        });
    if (tab == 2 && !m.type().equals("overpass")) {
      row("Select an overpass in Gallery", () -> tab = 0);
      return;
    }
    double len = length();
    if (!m.type().equals("overpass")) {
      row(
          "Side: " + m.side(),
          () ->
              param(
                  "side",
                  switch (current().side()) {
                    case "LEFT" -> "RIGHT";
                    case "RIGHT" -> "BOTH";
                    default -> "LEFT";
                  }));
    }
    number(
        "Start / blocks",
        m.from() * len,
        0,
        len,
        v -> replace(DecorationSections.span(current(), v, current().to() * len, len)));
    number(
        "End / blocks",
        m.to() * len,
        0,
        len,
        v -> replace(DecorationSections.span(current(), current().from() * len, v, len)));
    number(
        "Total length",
        (m.to() - m.from()) * len,
        .25,
        len,
        v ->
            replace(
                DecorationSections.span(
                    current(), current().from() * len, current().from() * len + v, len)));
    number("Move by / blocks", moveBy, -len, len, v -> moveBy = v);
    row(
        "Move section",
        () ->
            replace(
                DecorationSections.span(
                    current(),
                    current().from() * len + moveBy,
                    current().to() * len + moveBy,
                    len)));
    number("Placement grid", step, .25, 8, v -> step = v);
    row(
        "Pick Point A → Point B",
        () -> {
          validators.forEach(Runnable::run);
          measuring = true;
          routeTemplate = current();
          routeBase = List.copyOf(draft);
          routeExtrasBase = new LinkedHashMap<>();
          extraDrafts.forEach((id, list) -> routeExtrasBase.put(id, List.copyOf(list)));
          DecorationPlacement.begin(this, step);
          minecraft.setScreen(null);
        });
    if (m.type().equals("overpass")) {
      number(
          "Deck extra / each edge",
          m.deckExtra(),
          0,
          16,
          v -> param("deckExtra", Double.toString(v)));
      number(
          "Deck thickness",
          m.deckThickness(),
          .2,
          4,
          v -> param("deckThickness", Double.toString(v)));
      row(
          "Supports: " + (m.autoSupports() ? "AUTO / solid bottom" : "MANUAL / length"),
          () -> param("supportMode", current().autoSupports() ? "MANUAL" : "AUTO"));
      if (!m.autoSupports())
        number(
            "Support length",
            m.supportLength(),
            1,
            60000000,
            v -> param("supportLength", Double.toString(v)));
      number(
          "Support width",
          m.supportWidth(),
          .25,
          4,
          v -> param("supportWidth", Double.toString(v)));
      number("Support spacing", m.spacing(), 1, 4096, v -> param("spacing", Double.toString(v)));
    } else {
      if (m.type().equals("guardrail")) {
        row(
            "Posts: " + (m.woodenPosts() ? "WOOD" : "STEEL"),
            () -> param("decorStyle", current().woodenPosts() ? "STEEL" : "WOOD_POST"));
      }
      if (m.type().equals("street_light")) {
        row(
            "Style: " + m.lightStyle(),
            () -> {
              int i = Arrays.asList(LIGHTS).indexOf(current().lightStyle());
              param("lightStyle", LIGHTS[(i + 1) % LIGHTS.length]);
            });
        number("Pole height", m.height(), 1, 60000000, v -> param("height", Double.toString(v)));
        number("Light spacing", m.spacing(), 1, 4096, v -> param("spacing", Double.toString(v)));
        number(
            "Brightness",
            m.brightness(),
            1,
            15,
            v -> param("brightness", Integer.toString((int) v)));
      }
      number("Split at / blocks", splitAt, .25, len - .25, v -> splitAt = v);
      number("Gap length", gap, .25, len, v -> gap = v);
      row("Split section here", () -> split(0));
      row("Create gap here", () -> split(gap));
    }
    row(
        "Delete this section",
        () -> {
          draft.remove(current());
          selected = draft.isEmpty() ? null : draft.getFirst().id();
        });
    row(
        "Reset selected settings",
        () -> {
          var old = current();
          var next = DecorationSections.defaults(source.id(), old.type(), null);
          replace(new RoadModule(old.id(), next.type(), old.roads(), next.parameters()));
        });
  }

  private RoadModule galleryModule(String type, String style) {
    return draft.stream()
        .filter(
            m ->
                m.type().equals(type)
                    && (style == null
                        || (type.equals("street_light") ? m.lightStyle() : m.decorationStyle())
                            .equals(style)))
        .findFirst()
        .orElse(null);
  }

  private void gallery(String type, String style, String label) {
    int y = 42 + (rows - scroll) * 24;
    rows += 3;
    if (y < 42 || y + 49 >= height - 84) return;
    var existing = galleryModule(type, style);
    icons.add(new Icon(panelX + 12, y + 6, type, style));
    button(
        panelX + 47,
        y,
        panelW - 57,
        21,
        label,
        () -> {
          var m = galleryModule(type, style);
          if (m == null) add(type, style);
          else {
            selected = m.id();
            tab = type.equals("overpass") ? 2 : 1;
          }
        });
    if (!type.equals("overpass")) {
      int w = (panelW - 24) / 2;
      for (boolean left : new boolean[] {true, false}) {
        boolean on =
            existing != null
                && (existing.side().equals("BOTH")
                    || existing.side().equals(left ? "LEFT" : "RIGHT"));
        button(
            panelX + 10 + (left ? 0 : w + 4),
            y + 25,
            w,
            20,
            (on ? "✓ " : "") + (left ? "◀ Left" : "Right ▶"),
            () -> {
              var m = galleryModule(type, style);
              if (m == null) {
                m = DecorationSections.defaults(source.id(), type, style);
                replace(DecorationSections.parameter(m, "side", left ? "LEFT" : "RIGHT"));
                return;
              }
              boolean l = m.side().equals("BOTH") || m.side().equals("LEFT"),
                  r = m.side().equals("BOTH") || m.side().equals("RIGHT");
              if (left) l = !l;
              else r = !r;
              if (!l && !r) {
                draft.remove(m);
                selected = null;
              } else
                replace(
                    DecorationSections.parameter(
                        m, "side", l && r ? "BOTH" : l ? "LEFT" : "RIGHT"));
            });
      }
    } else
      button(
          panelX + 10,
          y + 25,
          panelW - 20,
          20,
          existing == null ? "Add bridge structure" : "Edit deck / foundations",
          () -> {
            var m = galleryModule(type, style);
            if (m == null) add(type, style);
            else {
              selected = m.id();
              tab = 2;
            }
          });
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float pt) {
    super.render(g, mx, my, pt);
    if (collapsed) return;
    for (var icon : icons) {
      int x = icon.x(), y = icon.y();
      g.fill(x, y, x + 28, y + 28, 0xff152b3c);
      if (icon.type().equals("street_light")) {
        g.fill(x + 12, y + 5, x + 15, y + 26, 0xff899ba7);
        g.fill(x + 4, y + 5, x + 15, y + 8, 0xff899ba7);
        g.fill(x + 3, y + 8, x + 9, y + 10, 0xffffe8a3);
        if ("DOUBLE_ARM".equals(icon.style())) {
          g.fill(x + 15, y + 5, x + 25, y + 8, 0xff899ba7);
          g.fill(x + 21, y + 8, x + 27, y + 10, 0xffffe8a3);
        }
        if ("CURVED".equals(icon.style())) {
          g.fill(x + 10, y + 3, x + 14, y + 6, 0xff899ba7);
          g.fill(x + 5, y + 2, x + 11, y + 5, 0xff899ba7);
        }
      } else if (icon.type().equals("overpass")) {
        g.fill(x + 1, y + 8, x + 27, y + 14, 0xffafb4b3);
        g.fill(x + 5, y + 14, x + 9, y + 27, 0xff7c8789);
        g.fill(x + 20, y + 14, x + 24, y + 27, 0xff7c8789);
      } else if (icon.type().equals("barrier")) {
        g.fill(x + 2, y + 12, x + 26, y + 26, 0xffaeb3b4);
        g.fill(x + 5, y + 8, x + 23, y + 12, 0xffc5c6c0);
      } else {
        int post = "WOOD_POST".equals(icon.style()) ? 0xffa67b4c : 0xff8798a4;
        g.fill(x + 5, y + 9, x + 8, y + 27, post);
        g.fill(x + 21, y + 9, x + 24, y + 27, post);
        g.fill(x + 1, y + 11, x + 27, y + 17, 0xffc3cbd0);
      }
    }
  }

  private void split(double gap) {
    var old = current();
    var parts = DecorationSections.split(old, splitAt / length(), gap, length());
    draft.remove(old);
    draft.addAll(parts);
    selected = parts.getFirst().id();
  }

  private String label(RoadModule m) {
    return m.type().replace('_', ' ')
        + " / "
        + m.side()
        + " / "
        + fmt((m.to() - m.from()) * length())
        + "m";
  }

  private static String fmt(double value) {
    return String.format(Locale.ROOT, "%.2f", value);
  }

  private void number(String label, double value, double min, double max, DoubleConsumer change) {
    int y = 42 + (rows++ - scroll) * 24;
    if (y < 42 || y + 21 >= height - 84) return;
    button(panelX + 10, y, panelW - 104, 21, label, () -> {});
    var field = new EditBox(font, panelX + panelW - 90, y + 2, 77, 18, Component.literal(label));
    field.setMaxLength(16);
    field.setValue(fmt(value));
    java.util.function.DoubleSupplier read =
        () -> {
          try {
            double d = Double.parseDouble(field.getValue());
            if (!Double.isFinite(d) || d < min || d > max) throw new NumberFormatException();
            return d;
          } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(label + ": enter " + min + "–" + max);
          }
        };
    Runnable check =
        () -> {
          read.getAsDouble();
          if (invalidFields.containsKey(field))
            throw new IllegalArgumentException(invalidFields.get(field));
        };
    field.setResponder(
        v -> {
          try {
            change.accept(read.getAsDouble());
            invalidFields.remove(field);
            field.setTextColor(0xffe4edf5);
            notice = "";
            preview();
          } catch (IllegalArgumentException e) {
            invalidFields.put(field, e.getMessage());
            field.setTextColor(0xffff6868);
            notice = e.getMessage();
          }
        });
    validators.add(check);
    addRenderableWidget(field);
  }

  public void range(double a, double b) {
    replace(DecorationSections.span(current(), a * length(), b * length(), length()));
    preview();
  }

  public boolean accepts(UUID road) {
    return source.id().equals(road);
  }

  public void route(double a, UUID target, double b) {
    var spans =
        DecorationRoute.find(
            ClientRoads.ROADS, ClientRoads.JUNCTIONS.values(), source.id(), a, target, b);
    if (spans.stream().noneMatch(v -> v.road().equals(source.id())))
      throw new IllegalArgumentException("Place A at least 0.25 blocks before the junction.");
    var next = new LinkedHashMap<UUID, List<RoadModule>>();
    next.put(source.id(), new ArrayList<>(routeBase));
    routeExtrasBase.forEach((id, list) -> next.put(id, new ArrayList<>(list)));
    next.get(source.id()).removeIf(m -> m.id().equals(routeTemplate.id()));
    boolean initial = spans.getFirst().forward();
    for (var span : spans) {
      var r = ClientRoads.ROADS.get(span.road());
      if (r == null) throw new IllegalArgumentException("Road disappeared.");
      double len = new RoadPath(r).length;
      if ((span.to() - span.from()) * len < .25)
        throw new IllegalArgumentException("Every route section needs at least 0.25 blocks.");
      var list =
          next.computeIfAbsent(
              r.id(),
              id ->
                  new ArrayList<>(
                      ClientRoads.MODULES.values().stream()
                          .filter(m -> m.attachment() && m.roads().contains(id))
                          .toList()));
      UUID id =
          r.id().equals(source.id())
              ? routeTemplate.id()
              : routeIds.computeIfAbsent(r.id(), k -> UUID.randomUUID());
      if ((routeTemplate.type().equals("overpass") || routeTemplate.type().equals("tunnel"))
          && list.stream()
              .anyMatch(m -> m.type().equals(routeTemplate.type()) && !m.id().equals(id)))
        throw new IllegalArgumentException(
            "A neighboring road already has that structure. Edit it separately.");
      list.removeIf(m -> m.id().equals(id));
      var parameters = new HashMap<>(routeTemplate.parameters());
      parameters.remove("gallery");
      parameters.put("from", Double.toString(span.from()));
      parameters.put("to", Double.toString(span.to()));
      parameters.put("side", DecorationRoute.side(routeTemplate.side(), initial, span.forward()));
      var m = new RoadModule(id, routeTemplate.type(), List.of(r.id()), parameters);
      m.validate();
      list.add(m);
      routeRoads.put(r.id(), r);
    }
    draft.clear();
    draft.addAll(next.remove(source.id()));
    extraDrafts.clear();
    extraDrafts.putAll(next);
    selected = routeTemplate.id();
    preview();
    previewProblem = "Route staged across " + spans.size() + " road sections";
  }

  public void resume() {
    measuring = false;
    DecorationPlacement.clear();
    minecraft.setScreen(this);
  }

  private void preview() {
    try {
      var groups = new LinkedHashMap<UUID, List<RoadModule>>(extraDrafts);
      groups.put(source.id(), draft);
      for (var entry : groups.entrySet())
        for (var m : entry.getValue())
          RoadAttachments.validateWorld(
              m,
              entry.getKey().equals(source.id()) ? source : routeRoads.get(entry.getKey()),
              minecraft.level.getMinBuildHeight(),
              minecraft.level.getMaxBuildHeight());
      var modules = new ArrayList<RoadModule>();
      previewProblem = "";
      for (var entry : groups.entrySet())
        for (var m : entry.getValue()) {
          var owner = entry.getKey().equals(source.id()) ? source : routeRoads.get(entry.getKey());
          if (m.type().equals("overpass")) {
            var previous = ClientRoads.MODULES.get(m.id());
            m =
                previous != null && previous.parameters().equals(m.parameters())
                    ? previous
                    : ModuleSupportPlanner.preview(m, owner, minecraft.level);
            if (m.piers().isEmpty())
              previewProblem = "No loaded foundation in sample; server checks on Apply";
          }
          modules.add(m);
        }
      EditorPreview.attachmentNetworkPreview(source, modules, groups.keySet());
    } catch (IllegalArgumentException e) {
      notice = e.getMessage();
    }
  }

  @Override
  protected void apply() {
    validators.forEach(Runnable::run);
    var command = new CompoundTag();
    command.putString("op", "TOOL_EDIT");
    command.putString("action", "DECORATE_NETWORK");
    var edits = new ListTag();
    var groups = new LinkedHashMap<UUID, List<RoadModule>>(extraDrafts);
    groups.put(source.id(), draft);
    for (var entry : groups.entrySet()) {
      var r = entry.getKey().equals(source.id()) ? source : routeRoads.get(entry.getKey());
      var edit = new CompoundTag();
      edit.putUUID("id", r.id());
      edit.putLong("revision", r.revision());
      var list = new ListTag();
      entry.getValue().forEach(m -> list.add(RoadCodec.module(m)));
      edit.put("decorations", list);
      if (r.id().equals(source.id())) edit.put("paint", RoadCodec.paint(paint));
      edits.add(edit);
    }
    command.put("edits", edits);
    FourTools.send(command);
    DecorationPlacement.clear();
    EditorPreview.clearPreview();
    minecraft.setScreen(null);
  }

  @Override
  protected void undo() {
    FourTools.history("UNDO");
    DecorationPlacement.clear();
    super.onClose();
  }

  @Override
  public void onClose() {
    DecorationPlacement.clear();
    EditorPreview.clearPreview();
    if (parent != null) minecraft.setScreen(parent);
    else super.onClose();
  }
}
