package dev.jonny.createroads.client;

import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** One section, three appearance pages; staging never mutates the network. */
public final class RoadSectionScreen extends Screen {
  private final RoadSpline source;
  private RoadSettings settings;
  private RoadPaint paint;
  private List<RoadControlPoint> points;
  private AttachmentDraft attachments;
  private int page, x, y, w, h, row, scroll;
  private String note = "";
  private static RoadSettings copiedSettings;
  private static RoadPaint copiedPaint;
  private static List<RoadModule> copiedModules;

  public RoadSectionScreen(RoadSpline road) {
    super(Component.literal("Road Section"));
    source = road;
    settings = road == null ? RoadController.settings : road.settings();
    paint = road == null ? RoadController.futurePaint : road.paint();
    points = road == null ? List.of() : road.points();
    attachments =
        new AttachmentDraft(
            id(),
            road == null
                ? RoadAttachments.remap(RoadController.futureAttachments, id())
                : !ClientRoads.ROADS.containsKey(road.id())
                    ? RoadAttachments.remap(RoadController.futureAttachments, id())
                    : ClientRoads.MODULES.values().stream()
                        .filter(m -> m.attachment() && m.roads().contains(road.id()))
                        .toList());
  }

  private UUID id() {
    return source == null ? new UUID(0, 0) : source.id();
  }

  public RoadSpline staged() {
    return source == null
        ? null
        : new RoadSpline(
            source.id(),
            source.owner(),
            source.revision(),
            points,
            settings,
            source.junctions(),
            paint,
            settings.flow() == 0 ? source.oneWayDirection() : settings.flow());
  }

  private void preview() {
    var r = staged();
    if (r != null) {
      try {
        dev.jonny.createroads.anchor.AnchorRules.validateGrid(r, AnchorController.original);
        RoadController.valid = true;
      } catch (IllegalArgumentException invalid) {
        RoadController.valid = false;
        note = invalid.getMessage();
      }
      AnchorController.draft = r;
      RoadController.preview = r;
      RoadRenderer.previewChanged();
      EditorPreview.attachmentPreview(r, attachments.modules(), false);
    }
  }

  private void set(
      Integer lanes,
      Double laneWidth,
      Double shoulder,
      Integer yaw,
      Double grid,
      Double vertical,
      Integer flow,
      RoadSettings.Surface surface,
      RoadMarkings marks) {
    int n = lanes == null ? settings.lanes() : lanes;
    settings =
        new RoadSettings(
            n,
            laneWidth == null ? settings.laneWidth() : laneWidth,
            shoulder == null ? settings.shoulder() : shoulder,
            surface == null ? settings.surface() : surface,
            settings.centerMarkings(),
            settings.edgeMarkings(),
            grid == null ? settings.grid() : grid,
            yaw == null ? settings.yawStep() : yaw,
            vertical == null ? settings.verticalGrid() : vertical,
            settings.elevation(),
            settings.speedLimit(),
            marks == null ? settings.junctionMarkings() : marks,
            settings.trafficSide(),
            flow == null ? settings.flow() : flow,
            lanes == null ? settings.endLanes() : n,
            settings.transitionLength(),
            Math.min(settings.forwardLanes(), n));
  }

  private static double next(double n, double... values) {
    for (int i = 0; i < values.length; i++)
      if (Math.abs(n - values[i]) < 1e-7) return values[(i + 1) % values.length];
    return values[0];
  }

  private void button(int bx, int by, int bw, String text, Runnable action) {
    addRenderableWidget(
        Button.builder(
                Component.literal(text),
                b -> {
                  action.run();
                  if (minecraft.screen == this) {
                    rebuildWidgets();
                    preview();
                  }
                })
            .bounds(bx, by, bw, 20)
            .build());
  }

  private void row(String text, Runnable action) {
    int by = y + 58 + 22 * (row++ - scroll);
    if (by >= y + 58 && by + 20 <= y + h - 84) button(x + 12, by, w - 24, text, action);
  }

  private void shape(int end, java.util.function.UnaryOperator<RoadControlPoint> change) {
    if (points.isEmpty()) return;
    var p = new ArrayList<>(points);
    int i = end == 0 ? 0 : p.size() - 1;
    p.set(i, change.apply(p.get(i)));
    points = List.copyOf(p);
  }

  @Override
  protected void init() {
    w = Math.min(430, width - 12);
    h = Math.min(328, height - 8);
    x = (width - w) / 2;
    y = (height - h) / 2;
    row = 0;
    for (int i = 0; i < 3; i++) {
      final int n = i;
      button(
          x + 12 + i * (w - 24) / 3,
          y + 28,
          (w - 30) / 3,
          new String[] {"Road", "Markings", "Decorations"}[i],
          () -> {
            page = n;
            scroll = 0;
          });
    }
    if (page == 0) {
      row(
          "Lanes: " + settings.lanes(),
          () ->
              set(
                  (int) next(settings.lanes(), 1, 2, 3, 4, 5, 6, 7, 8, 9, 10),
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  null));
      row(
          "Lane width: " + settings.laneWidth() + " blocks",
          () ->
              set(
                  null,
                  next(settings.laneWidth(), 2.5, 3, 3.5, 4, 4.5, 5),
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  null));
      row(
          "Shoulder: " + settings.shoulder() + " blocks per side",
          () ->
              set(
                  null,
                  null,
                  next(settings.shoulder(), 0, .5, 1, 1.5, 2, 3),
                  null,
                  null,
                  null,
                  null,
                  null,
                  null));
      row(
          "Traffic: "
              + (settings.flow() == 0
                  ? "Two way / " + settings.trafficSide()
                  : settings.flow() == 1 ? "One way forward" : "One way reverse"),
          () ->
              set(
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  settings.flow() == 0 ? 1 : settings.flow() == 1 ? -1 : 0,
                  null,
                  null));
      row(
          "Surface: " + settings.surface(),
          () ->
              set(
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  RoadSettings.Surface.values()[
                      (settings.surface().ordinal() + 1) % RoadSettings.Surface.values().length],
                  null));
      row(
          "Grid: "
              + (settings.grid() == 0 ? "Free" : settings.grid() + " blocks")
              + "  | Yaw: "
              + settings.yawStep()
              + "°",
          () ->
              set(
                  null,
                  null,
                  null,
                  (int) next(settings.yawStep(), 45, 15, 90, 0),
                  null,
                  null,
                  null,
                  null,
                  null));
      row(
          "Advanced: slope, heading and snapping…",
          () -> {
            page = 3;
            scroll = 0;
          });
    } else if (page == 1) {
      row(
          "Stripe design: " + paint.stripe(),
          () ->
              paint =
                  paint.withStyle(
                      paint.asphalt(),
                      paint.shoulder(),
                      paint.marking(),
                      paint.strength(),
                      RoadPaint.Stripe.values()[
                          (paint.stripe().ordinal() + 1) % RoadPaint.Stripe.values().length],
                      paint.guides(),
                      paint.chevrons()));
      row(
          "Marking color: " + paint.marking(),
          () ->
              paint =
                  paint.withStyle(
                      paint.asphalt(),
                      paint.shoulder(),
                      (paint.marking() + 2) % 17 - 1,
                      paint.strength(),
                      paint.stripe(),
                      paint.guides(),
                      paint.chevrons()));
      row(
          "Asphalt color: " + paint.asphalt(),
          () ->
              paint =
                  paint.withStyle(
                      (paint.asphalt() + 2) % 17 - 1,
                      paint.shoulder(),
                      paint.marking(),
                      paint.strength(),
                      paint.stripe(),
                      paint.guides(),
                      paint.chevrons()));
      var m = settings.junctionMarkings();
      row(
          "Automatic crosswalks: " + m.crosswalks(),
          () ->
              set(
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  new RoadMarkings(m.arrows(), m.stopLines(), !m.crosswalks())));
      row(
          "Automatic stop lines: " + m.stopLines(),
          () ->
              set(
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  new RoadMarkings(m.arrows(), !m.stopLines(), m.crosswalks())));
      row("Move intersection crosswalks / stop lines…", () -> IntersectionScreen.open(source));
    } else if (page == 2) {
      for (String type :
          List.of("street_light", "guardrail", "barrier", "tunnel", "overpass", "tunnel_light")) {
        if (type.equals("tunnel") || type.equals("overpass")) {
          boolean on = attachments.find(type, null) != null;
          row(type + ": " + (on ? "On" : "Off"), () -> attachments.setEnabled(type, !on));
          continue;
        }
        String side =
            attachments.side(type, null, true)
                ? attachments.side(type, null, false) ? "Both" : "Left"
                : attachments.side(type, null, false) ? "Right" : "Off";
        row(
            type.replace('_', ' ') + ": " + side,
            () -> {
              if (type.equals("tunnel_light") && attachments.find("tunnel", null) == null) {
                note = "Enable a tunnel before its lights.";
                return;
              }
              boolean l = attachments.side(type, null, true),
                  r = attachments.side(type, null, false);
              if (!l && !r) attachments.toggle(type, null, true);
              else if (l && !r) {
                attachments.toggle(type, null, true);
                attachments.toggle(type, null, false);
              } else if (!l && r) attachments.toggle(type, null, true);
              else {
                attachments.toggle(type, null, true);
                attachments.toggle(type, null, false);
              }
            });
      }
      row(
          "Tunnel profile: "
              + (attachments.find("tunnel", null) == null
                  ? "ARCHED"
                  : attachments.find("tunnel", null).style()),
          () -> {
            var m = attachments.find("tunnel", null);
            if (m != null)
              attachments.parameter(
                  "tunnel",
                  null,
                  "style",
                  m.style() == RoadModule.TunnelStyle.ARCHED
                      ? "CONCRETE_BOX"
                      : m.style() == RoadModule.TunnelStyle.CONCRETE_BOX ? "CIRCULAR" : "ARCHED");
          });
      row(
          "Guardrail style: "
              + (attachments.find("guardrail", null) == null
                  ? "STEEL"
                  : attachments.find("guardrail", null).decorationStyle()),
          () -> {
            var m = attachments.find("guardrail", null);
            if (m != null)
              attachments.parameter(
                  "guardrail",
                  null,
                  "decorStyle",
                  m.decorationStyle().equals("STEEL") ? "SOLID" : "STEEL");
          });
      row(
          "Light style: cycle LED / CURVED / LANTERN",
          () -> {
            var m = attachments.find("street_light", null);
            String old = m == null ? "LED" : m.lightStyle();
            attachments.parameter(
                "street_light",
                null,
                "lightStyle",
                old.equals("LED") ? "CURVED" : old.equals("CURVED") ? "LANTERN" : "LED");
          });
      row(
          "Tunnel light style: "
              + (attachments.find("tunnel_light", null) == null
                  ? "WALL_STRIP"
                  : attachments.find("tunnel_light", null).lightStyle()),
          () -> {
            var m = attachments.find("tunnel_light", null);
            if (m != null)
              attachments.parameter(
                  "tunnel_light",
                  null,
                  "lightStyle",
                  m.lightStyle().equals("WALL_STRIP")
                      ? "BULKHEAD"
                      : m.lightStyle().equals("BULKHEAD") ? "CEILING_STRIP" : "WALL_STRIP");
            else note = "Enable tunnel lights first.";
          });
    } else {
      row(
          "Horizontal grid: " + settings.grid(),
          () ->
              set(
                  null,
                  null,
                  null,
                  null,
                  next(settings.grid(), 1, 2, 4, 8, .5, 0),
                  null,
                  null,
                  null,
                  null));
      row(
          "Yaw increment: " + settings.yawStep() + "°",
          () ->
              set(
                  null,
                  null,
                  null,
                  (int) next(settings.yawStep(), 45, 15, 90, 0),
                  null,
                  null,
                  null,
                  null,
                  null));
      row(
          "Vertical grid: " + settings.verticalGrid(),
          () ->
              set(
                  null,
                  null,
                  null,
                  null,
                  null,
                  next(settings.verticalGrid(), 1, .5, 0),
                  null,
                  null,
                  null));
      if (!points.isEmpty()) {
        var a = points.getFirst();
        var b = points.getLast();
        row(
            "Level connections: " + (a.grade() == 0 && b.grade() == 0),
            () -> {
              for (int e = 0; e < 2; e++) {
                final int end = e;
                shape(
                    end,
                    p ->
                        new RoadControlPoint(
                            p.position(),
                            p.yaw(),
                            p.bank(),
                            p.grade() == 0 ? Double.NaN : 0,
                            p.tension(),
                            p.transition() == 0 ? 12 : p.transition(),
                            p.anchor()));
              }
            });
        row(
            "Slope tension: " + a.tension(),
            () -> {
              double v = next(a.tension(), .5, .75, 1, 1.25, 1.5, 2, 3);
              shape(
                  0,
                  p ->
                      new RoadControlPoint(
                          p.position(),
                          p.yaw(),
                          p.bank(),
                          p.grade(),
                          v,
                          p.transition(),
                          p.anchor()));
              shape(
                  1,
                  p ->
                      new RoadControlPoint(
                          p.position(),
                          p.yaw(),
                          p.bank(),
                          p.grade(),
                          v,
                          p.transition(),
                          p.anchor()));
            });
        row(
            "Transition length: " + a.transition() + " blocks",
            () -> {
              double v = next(a.transition(), 4, 8, 12, 16, 24, 32, 48);
              shape(
                  0,
                  p ->
                      new RoadControlPoint(
                          p.position(), p.yaw(), p.bank(), p.grade(), p.tension(), v, p.anchor()));
              shape(
                  1,
                  p ->
                      new RoadControlPoint(
                          p.position(), p.yaw(), p.bank(), p.grade(), p.tension(), v, p.anchor()));
            });
        row(
            "Headings: " + (int) a.yaw() + "° → " + (int) b.yaw() + "° (rotate end)",
            () ->
                shape(
                    1,
                    p ->
                        p.heading(
                            dev.jonny.createroads.math.Snapping.wrap(
                                p.yaw() + (settings.yawStep() == 0 ? 15 : settings.yawStep())))));
      }
    }
    if (page == 3 && !points.isEmpty())
      row(
          "Start heading: " + (int) points.getFirst().yaw() + "°",
          () ->
              shape(
                  0,
                  p ->
                      p.heading(
                          dev.jonny.createroads.math.Snapping.wrap(
                              p.yaw() + (settings.yawStep() == 0 ? 15 : settings.yawStep())))));
    if (page == 3 && !points.isEmpty())
      row(
          "Banking: " + points.getFirst().bank() + "°",
          () -> {
            double bank =
                next(points.getFirst().bank(), 0, 2.5, 5, 7.5, 10, 15, -2.5, -5, -7.5, -10, -15);
            for (int end = 0; end < 2; end++)
              shape(
                  end,
                  p ->
                      new RoadControlPoint(
                          p.position(),
                          p.yaw(),
                          bank,
                          p.grade(),
                          p.tension(),
                          p.transition(),
                          p.anchor()));
          });
    if (page == 3) {
      row(
          "Clear grass / flowers on this section…",
          () -> {
            if (source != null && AnchorController.original != null)
              minecraft.setScreen(
                  new VegetationConfirmScreen(this, source, AnchorController.command(source)));
            else note = "Use Apply to build and clear a new section.";
          });
      if (source != null && source.points().stream().anyMatch(p -> p.anchor() == null))
        row(
            "Convert legacy road to anchor sections…",
            () ->
                minecraft.setScreen(
                    new net.minecraft.client.gui.screens.ConfirmScreen(
                        ok -> {
                          if (ok) {
                            var t = new net.minecraft.nbt.CompoundTag();
                            t.putString("op", "CONVERT_ANCHORS");
                            t.putUUID("id", source.id());
                            t.putLong("revision", source.revision());
                            RoadController.pending = true;
                            RoadController.request(t);
                            onClose();
                          } else minecraft.setScreen(this);
                        },
                        Component.literal("Convert to anchor sections?"),
                        Component.literal(
                            "Preserves the curves. Each original segment becomes an editable"
                                + " section."))));
      if (source != null && AnchorController.original != null)
        row(
            "Delete selected section…",
            () ->
                minecraft.setScreen(
                    new net.minecraft.client.gui.screens.ConfirmScreen(
                        ok -> {
                          if (ok) {
                            var t = new net.minecraft.nbt.CompoundTag();
                            t.putString("op", "DELETE");
                            t.putUUID("id", source.id());
                            t.putLong("revision", source.revision());
                            RoadController.pending = true;
                            RoadController.request(t);
                            onClose();
                          } else minecraft.setScreen(this);
                        },
                        Component.literal("Delete this road section?"),
                        Component.literal(
                            "Connected roads remain. Its attached decorations are removed."))));
    }
    button(
        x + 12,
        y + h - 74,
        (w - 30) / 2,
        "Copy Style",
        () -> {
          copiedSettings = settings;
          copiedPaint = paint;
          copiedModules = attachments.modules();
          note = "Appearance copied.";
        });
    button(
        x + 18 + (w - 30) / 2,
        y + h - 74,
        (w - 30) / 2,
        "Paste Style",
        () -> {
          if (copiedSettings == null) {
            note = "Copy a section's style first.";
            return;
          }
          settings = copiedSettings;
          paint =
              new RoadPaint(
                  copiedPaint.asphalt(),
                  copiedPaint.shoulder(),
                  copiedPaint.marking(),
                  copiedPaint.strength(),
                  copiedPaint.stripe(),
                  copiedPaint.guides(),
                  copiedPaint.chevrons(),
                  paint.stencils(),
                  copiedPaint.boundaries(),
                  copiedPaint.laneColors(),
                  copiedPaint.leftShoulder(),
                  copiedPaint.rightShoulder(),
                  paint.artwork(),
                  copiedPaint.asphaltMaterial());
          attachments =
              new AttachmentDraft(
                  id(),
                  copiedModules.stream()
                      .map(
                          m ->
                              new RoadModule(
                                  UUID.nameUUIDFromBytes(
                                      (id() + ":" + m.id())
                                          .getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                                  m.type(),
                                  List.of(id()),
                                  m.parameters()))
                      .toList());
        });

    int by = y + h - 48, bw = (w - 36) / 3;
    button(x + 12, by, bw, "Apply", this::apply);
    button(x + 18 + bw, by, bw, "Cancel", this::onClose);
    button(
        x + 24 + 2 * bw,
        by,
        bw,
        "Reset",
        () -> {
          settings = RoadSettings.defaults();
          paint = RoadPaint.defaults();
          attachments = new AttachmentDraft(id(), List.of());
          note = "Defaults staged; Apply to save.";
        });
  }

  private void apply() {
    if (source == null) {
      RoadController.settings = settings;
      RoadController.futurePaint = paint;
      RoadController.futureAttachments = attachments.modules();
      minecraft.setScreen(null);
      return;
    }
    var r = staged();
    var command = AnchorController.command(r);
    command.putBoolean("sectionEdit", true);
    command.putBoolean("replaceAttachments", true);
    var list = new net.minecraft.nbt.ListTag();
    attachments.modules().forEach(m -> list.add(RoadCodec.module(m)));
    command.put("modules", list);
    minecraft.setScreen(new VegetationConfirmScreen(this, r, command));
  }

  @Override
  public void onClose() {
    EditorPreview.clearPreview();
    AnchorController.cancel();
    minecraft.setScreen(null);
  }

  @Override
  public boolean mouseScrolled(double mx, double my, double dx, double dy) {
    scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, row - (h - 142) / 22));
    rebuildWidgets();
    return true;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}

  @Override
  public void render(GuiGraphics g, int mx, int my, float pt) {
    g.fill(x, y, x + w, y + h, 0xe91b2025);
    g.fill(x, y, x + w, y + 23, 0xff37434b);
    g.drawString(
        font,
        "ROAD SECTION  /  "
            + (page == 3 ? "Advanced" : new String[] {"Road", "Markings", "Decorations"}[page]),
        x + 12,
        y + 8,
        0xffe8d8aa);
    super.render(g, mx, my, pt);
    g.drawString(
        font,
        note.isEmpty() ? "Scroll for more • Apply saves changes" : note,
        x + 12,
        y + h - 20,
        0xffa8d5cf);
  }
}
