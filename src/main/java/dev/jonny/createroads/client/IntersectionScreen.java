package dev.jonny.createroads.client;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Per-approach offsets remain local until Apply. Numeric controls and drag tracks share a grid. */
public final class IntersectionScreen extends Screen {
  private final RoadJunction original;
  private final Screen back;
  private RoadJunction staged;
  private final List<String> approaches = new ArrayList<>();
  private int approach, page, x, y, w;
  private double grid = 1;
  private boolean distanceValid = true;
  private String notice = "";

  public IntersectionScreen(RoadJunction j) { this(j, null); }

  public IntersectionScreen(RoadJunction j, Screen back) {
    super(Component.literal("Intersection"));
    original = staged = j;
    this.back = back;
    for (var a : j.attachments()) {
      var r = ClientRoads.ROADS.get(a.road());
      if (r == null) continue;
      var path = new RoadPath(r);
      double d = path.distance(a.segment(), a.t());
      if (d > .2) approaches.add(JunctionApproachStyle.key(r.id(), -1));
      if (d < path.length - .2) approaches.add(JunctionApproachStyle.key(r.id(), 1));
    }
  }

  public static void open(RoadSpline r) {
    if (r == null) return;
    var mc = net.minecraft.client.Minecraft.getInstance();
    var j =
        r.junctions().stream()
            .map(ClientRoads.JUNCTIONS::get)
            .filter(Objects::nonNull)
            .filter(v -> !v.kind().equals("RAMP"))
            .min(
                Comparator.comparingDouble(
                    v ->
                        v.position()
                            .distance(
                                new V3(mc.player.getX(), mc.player.getY(), mc.player.getZ()))))
            .orElse(null);
    if (j != null) mc.setScreen(new IntersectionScreen(j));
    else RoadController.status = "This section has no regular intersection.";
  }

  private JunctionApproachStyle style() {
    return staged
        .markingOverrides()
        .getOrDefault(approaches.get(approach), JunctionApproachStyle.defaults());
  }

  private void change(java.util.function.UnaryOperator<JunctionApproachStyle> f) {
    var map = new LinkedHashMap<>(staged.markingOverrides());
    map.put(approaches.get(approach), f.apply(style()).withArrow(style().arrow()));
    staged = staged.withMarkings(map);
    preview();
    rebuildWidgets();
  }

  private void preview() {
    EditorPreview.intersectionPreview(staged);
  }

  private void button(int xx, int yy, int ww, String t, Runnable a) {
    addRenderableWidget(new HammerTheme.Control(xx, yy, ww, 20, t, t.equals("Apply"), () -> {
      a.run();
      if (minecraft.screen == this) {
        preview();
        rebuildWidgets();
      }
    }));
  }

  @Override
  protected void init() {
    w = Math.min(420, width - 12);
    x = (width - w) / 2;
    y = Math.max(4, (height - 206) / 2);
    if (approaches.isEmpty()) return;
    button(x + 12, y + 30, (w - 30) / 2, "Crosswalks", () -> page = 0);
    button(x + 18 + (w - 30) / 2, y + 30, (w - 30) / 2, "Stop Lines", () -> page = 1);
    button(
        x + 12,
        y + 55,
        w - 24,
        "Approach " + (approach + 1) + " / " + approaches.size() + "  (next)",
        () -> approach = (approach + 1) % approaches.size());
    var m = style();
    double value = page == 0 ? m.crosswalk() : m.stop();
    button(
        x + 12,
        y + 81,
        32,
        "−",
        () -> position(Math.max(0, (distance() < 0 ? 12 : distance()) - grid * (hasShiftDown() ? 5 : 1))));
    var field =
        new EditBox(
            font,
            x + 50,
            y + 81,
            w - 100,
            20,
            Component.literal("Distance from junction in blocks; auto for automatic"));
    field.setMaxLength(12);
    field.setValue(value < 0 ? "auto" : String.format(Locale.ROOT, "%.2f", value));
    distanceValid = true;
    field.setResponder(
        text -> {
          try {
            double d = text.equalsIgnoreCase("auto") ? -1 : Double.parseDouble(text);
            if (!Double.isFinite(d) || d < -1 || d > 96) throw new IllegalArgumentException();
            if (d >= 0) d = Math.round(d / grid) * grid;
            var old = style();
            var next =
                new JunctionApproachStyle(
                    page == 0 ? d : old.crosswalk(),
                    page == 1 ? d : old.stop(),
                    old.depth(),
                    old.stripe(),
                    old.gap(),
                    old.crosswalkVisible(),
                    old.stopVisible(), old.arrow());
            if (!next.fits(
                JunctionApproachStyle.available(
                    staged, approaches.get(approach), ClientRoads.ROADS)))
              throw new IllegalArgumentException();
            var map = new LinkedHashMap<>(staged.markingOverrides());
            map.put(approaches.get(approach), next);
            staged = staged.withMarkings(map);
            distanceValid = true;
            field.setTextColor(0xffe5e5e5);
            preview();
          } catch (RuntimeException invalid) {
            distanceValid = false;
            field.setTextColor(0xffff6969);
          }
        });
    addRenderableWidget(field);
    button(
        x + w - 44,
        y + 81,
        32,
        "+",
        () -> position(Math.min(96, (distance() < 0 ? 12 : distance()) + grid * (hasShiftDown() ? 5 : 1))));
    button(
        x + 12,
        y + 111,
        (w - 30) / 2,
        "Snap: " + grid,
        () -> grid = grid == 1 ? .5 : grid == .5 ? .25 : 1);
    button(
        x + 18 + (w - 30) / 2,
        y + 111,
        (w - 30) / 2,
        "Visible: " + (page == 0 ? m.crosswalkVisible() : m.stopVisible()),
        () ->
            change(
                s ->
                    new JunctionApproachStyle(
                        s.crosswalk(),
                        s.stop(),
                        s.depth(),
                        s.stripe(),
                        s.gap(),
                        page == 0 ? !s.crosswalkVisible() : s.crosswalkVisible(),
                        page == 1 ? !s.stopVisible() : s.stopVisible())));
    button(
        x + 12,
        y + 135,
        (w - 30) / 2,
        "Crosswalk depth: " + m.depth(),
        () ->
            change(
                s ->
                    new JunctionApproachStyle(
                        s.crosswalk(),
                        s.stop(),
                        s.depth() >= 5 ? 1 : s.depth() + .5,
                        s.stripe(),
                        s.gap(),
                        s.crosswalkVisible(),
                        s.stopVisible())));
    button(
        x + 18 + (w - 30) / 2,
        y + 135,
        (w - 30) / 2,
        "Stripe style: " + m.stripe() + " / " + m.gap(),
        () ->
            change(
                s ->
                    new JunctionApproachStyle(
                        s.crosswalk(),
                        s.stop(),
                        s.depth(),
                        s.stripe() > .6 ? .3 : .8,
                        s.gap() > .5 ? .3 : .8,
                        s.crosswalkVisible(),
                        s.stopVisible())));
    button(
        x + 12,
        y + 158,
        w - 24,
        "Reset this approach to Automatic",
        () -> {
          var map = new LinkedHashMap<>(staged.markingOverrides());
          map.remove(approaches.get(approach));
          staged = staged.withMarkings(map);
        });
    button(
        x + 12,
        y + 182,
        (w - 30) / 2,
        "Apply",
        () -> {
          if (!distanceValid) {
            notice = "Enter a valid distance or auto.";
            return;
          }
          if (staged.markingOverrides().entrySet().stream()
              .anyMatch(
                  e ->
                      !e.getValue()
                          .fits(
                              JunctionApproachStyle.available(
                                  staged, e.getKey(), ClientRoads.ROADS)))) {
            notice = "Marking outside its approach; adjust or reset.";
            return;
          }
          var t = new CompoundTag();
          t.putString("op", "JUNCTION_MARKINGS");
          t.putUUID("id", original.id());
          t.put("expected", RoadCodec.junction(original));
          t.put("junction", RoadCodec.junction(staged));
          RoadController.pending = true;
          RoadController.request(t);
          onClose();
        });
    button(x + 18 + (w - 30) / 2, y + 182, (w - 30) / 2, "Cancel", this::onClose);
    preview();
  }

  private double distance() {
    return page == 0 ? style().crosswalk() : style().stop();
  }

  private void position(double v) {
    double max =
        JunctionApproachStyle.available(staged, approaches.get(approach), ClientRoads.ROADS)
            - (page == 0 ? style().depth() + .1 : .3);
    double snapped =
        Math.max(0, Math.min(Math.floor(max / grid) * grid, Math.round(v / grid) * grid));
    change(
        s ->
            new JunctionApproachStyle(
                page == 0 ? snapped : s.crosswalk(),
                page == 1 ? snapped : s.stop(),
                s.depth(),
                s.stripe(),
                s.gap(),
                s.crosswalkVisible(),
                s.stopVisible()));
  }

  @Override
  public void onClose() {
    EditorPreview.clearPreview();
    minecraft.setScreen(back);
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}

  @Override
  public void render(GuiGraphics g, int mx, int my, float pt) {
    HammerTheme.frame(g, x, y, w, Math.min(204, height - y - 3), 0xf21e1e1c);
    g.drawString(font, page == 0 ? "Intersection / Crosswalks" : "Intersection / Stop lines",
        x + 12, y + 10, HammerTheme.GOLD);
    super.render(g, mx, my, pt);
    if (!notice.isEmpty()) g.drawString(font, font.plainSubstrByWidth(notice,w-145), x + 140, y + 15, 0xffff7676);
  }
}
