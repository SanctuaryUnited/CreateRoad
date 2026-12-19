package dev.jonny.createroads.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.GeometryWorkers;
import dev.jonny.createroads.road.LatestGeometry;
import dev.jonny.createroads.road.RoadMeshBuilder;
import java.util.*;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;

/** Common Hammer layout and orbit preview for every spline orientation. */
abstract class ConstructionScreen extends ToolPanelScreen {
  private static final String[] TABS = {"Road Shape", "Surface", "Markings", "Decorations", "Structures", "Traffic"};
  private static final String[] INVERSION_TABS = {"Road Shape", "Surface", "Markings", "Decorations", "Structures", "Traffic", "Inversions"};
  private static final int MARGIN = 8, ROW = 24;
  private final int[] offsets = new int[INVERSION_TABS.length];
  private final List<Numeric> numerics = new ArrayList<>();
  private final Map<Integer, String> numberLabels = new HashMap<>();
  private int tabRows, tabStart, contentStart, contentEnd, previewX, previewY, previewW, previewH;
  private int heldRow = -1, heldDirection, repeatDelay;
  private boolean reflow;
  private boolean previewRotated;
  private List<RoadMeshBuilder.Quad> geometry = List.of();
  private final LatestGeometry<List<RoadMeshBuilder.Quad>> voxelPreview =
      new LatestGeometry<>(GeometryWorkers.PREVIEW);
  private List<V3> anchors = List.of();
  private V3 center;
  private double radius, yaw = .65, pitch = .90, zoom = 1;
  private boolean orbiting;
  private List<Projected> projected = List.of();
  private boolean dirty = true;

  private record Point(float x, float y, double depth) {}
  private record Projected(Point a, Point b, Point c, Point d, int color) {
    double depth() { return a.depth + b.depth + c.depth + d.depth; }
  }

  ConstructionScreen(String title) { super(title); }

  protected boolean hasInversions() { return false; }
  @Override protected String[] tabs() { return hasInversions() ? INVERSION_TABS : TABS; }

  private record Numeric(int row, EditBox field, double value, double min, double max,
      double step, DoubleConsumer set) {}

  @Override protected void init() {
    dirty = true;
    rows = 0;
    numerics.clear();
    numberLabels.clear();
    var tabs = tabs();
    int columns = tabs.length == TABS.length ? (width >= 530 ? 6 : 3)
        : width >= 620 ? 7 : width >= 380 ? 4 : 3;
    tabRows = (tabs.length + columns - 1) / columns;
    tabStart = 29;
    int tabWidth = (width - 2 * MARGIN - (columns - 1) * 3) / columns;
    for (int i = 0; i < tabs.length; i++) {
      int destination = i;
      control(MARGIN + (i % columns) * (tabWidth + 3), tabStart + (i / columns) * 22,
          tabWidth, 20, tabs[i], i == tab, () -> {
            if (!commitFocused() || destination == tab) return;
            beforeTabChange(destination);
            offsets[tab] = scroll;
            tab = destination;
            scroll = offsets[tab];
            refresh();
          });
    }
    int main = tabStart + tabRows * 22 + 4;
    contentEnd = height - 36;
    boolean stacked = width < 485;
    if (stacked) {
      previewX = MARGIN;
      previewY = main;
      previewW = width - 2 * MARGIN;
      previewH = Math.clamp((contentEnd - main) / 3, 28, 105);
      panelX = MARGIN;
      panelW = previewW;
      contentStart = main + previewH + 6;
    } else {
      panelW = Math.clamp(width / 3, 242, 360);
      panelX = width - panelW - MARGIN;
      previewX = MARGIN;
      previewY = main;
      previewW = panelX - 2 * MARGIN;
      previewH = contentEnd - main;
      contentStart = main;
    }
    contents();
    int cap = Math.max(0, rows - visibleRows());
    if (!reflow && scroll > cap) {
      scroll = cap;
      reflow = true;
      rebuildWidgets();
      reflow = false;
      return;
    }
    int footer = height - 26;
    control(width - 73, footer, 65, 19, "Apply", true, () -> invoke(this::apply));
    control(width - 142, footer, 65, 19, "Cancel", false, this::onClose);
    control(MARGIN, footer, 56, 19, "Undo", false, () -> invoke(this::undo));
  }

  private Button control(int x, int y, int w, int h, String name, boolean selected, Runnable action) {
    return addRenderableWidget(new HammerTheme.Control(x, y, w, h, name, selected, action));
  }

  private void invoke(Runnable action) {
    try {
      if (!commitFocused()) return;
      action.run();
      if (minecraft.screen == this) refresh();
    } catch (IllegalArgumentException invalid) {
      notice = invalid.getMessage();
    }
  }

  private void refresh() {
    rebuildWidgets();
    changed();
  }

  private int visibleRows() { return Math.max(1, (contentEnd - contentStart - 4) / ROW); }
  private int rowY(int row) { return contentStart + 2 + (row - scroll) * ROW; }
  private boolean visible(int row) { return row >= scroll && row < scroll + visibleRows(); }

  @Override protected void row(String label, Runnable action) {
    choice(label,false,action);
  }

  protected void choice(String label, boolean selected, Runnable action) {
    int index = rows++;
    if (visible(index)) control(panelX + 5, rowY(index), panelW - 10, 20, label, selected, () -> invoke(action));
  }

  void number(String name, double value, double min, double max, double step, DoubleConsumer set) {
    int index = rows++;
    if (!visible(index)) return;
    int y = rowY(index), right = panelX + panelW - 6;
    var field = new EditBox(font, right - 82, y + 1, 60, 18, Component.literal(name));
    field.setMaxLength(14);
    field.setFilter(v -> v.matches("-?[0-9]*(\\.[0-9]*)?"));
    field.setValue(format(value));
    field.setTooltip(Tooltip.create(Component.literal(name)));
    numerics.add(new Numeric(index, field, value, min, max, step, set));
    addRenderableWidget(field);
    numberLabels.put(index, name);
    var minus = control(right - 105, y, 20, 20, "−", false, () -> startStep(index, -1));
    var plus = control(right - 20, y, 20, 20, "+", false, () -> startStep(index, 1));
    minus.active = value > min + 1e-8;
    plus.active = value < max - 1e-8;
    minus.setTooltip(Tooltip.create(Component.literal(name + " · Shift for five steps")));
    plus.setTooltip(Tooltip.create(Component.literal(name + " · Shift for five steps")));
  }

  private boolean commitFocused() {
    for (var control : numerics) {
      if (control.field != getFocused() || control.field.getValue().equals(format(control.value))) continue;
      try {
        double value = Double.parseDouble(control.field.getValue());
        control.set.accept(Math.clamp(value, control.min, control.max));
        control.field.setValue(format(Math.clamp(value, control.min, control.max)));
        notice = "";
        changed();
      } catch (IllegalArgumentException invalid) {
        notice = "Enter a valid number.";
        return false;
      }
      break;
    }
    return true;
  }

  private static String format(double value) {
    return java.math.BigDecimal.valueOf(value).setScale(4, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString();
  }

  private void startStep(int row, int direction) {
    heldRow = row;
    heldDirection = direction;
    repeatDelay = 8;
    step();
  }

  private void step() {
    for (var control : numerics) {
      if (control.row != heldRow) continue;
      double next = Math.clamp(control.value + heldDirection * control.step * (hasShiftDown() ? 5 : 1),
          control.min, control.max);
      if (next == control.value) { heldRow = -1; return; }
      invoke(() -> control.set.accept(Double.parseDouble(format(next))));
      return;
    }
    heldRow = -1;
  }

  @Override public void tick() {
    if (heldRow < 0) return;
    if (GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
      heldRow = -1;
    } else if (--repeatDelay == 0) {
      repeatDelay = 2;
      step();
    }
  }

  @Override public boolean keyPressed(int key, int scan, int mods) {
    if (getFocused() instanceof EditBox box) {
      if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
        if (commitFocused()) refresh();
        return true;
      }
      if (key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB) {
        box.keyPressed(key, scan, mods);
        return true;
      }
    }
    return super.keyPressed(key, scan, mods);
  }

  void icons(List<ItemStack> items, List<String> names, BitSet enabled, int selection,
      java.util.function.IntConsumer select) {
    int columns = Math.min(8, Math.max(1, (panelW - 10) / 24));
    for (int i = 0; i < items.size(); i += columns) {
      int index = rows++;
      if (!visible(index)) continue;
      for (int j = i; j < Math.min(items.size(), i + columns); j++) {
        int choice = j;
        var item = items.get(j);
        boolean on = enabled.get(j);
        addRenderableWidget(new HammerTheme.Control(panelX + 5 + (j - i) * 24, rowY(index), 22, 22,
            "", j == selection, () -> invoke(() -> select.accept(choice))) {
          @Override protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            super.renderWidget(g, mx, my, pt);
            g.renderItem(item, getX() + 3, getY() + 3);
            if (on) g.drawString(font, "✓", getX() + 13, getY() + 12, 0xff8ce18a);
          }
        }).setTooltip(Tooltip.create(Component.literal(names.get(j))));
      }
    }
  }

  void markingIcons(dev.jonny.createroads.road.RoadPaint.Pattern[] choices,
      dev.jonny.createroads.road.RoadPaint.Pattern chosen,
      java.util.function.Consumer<dev.jonny.createroads.road.RoadPaint.Pattern> select) {
    int index = rows++;
    if (!visible(index)) return;
    int width = Math.min(33, (panelW - 10) / choices.length);
    for (int i = 0; i < choices.length; i++) {
      var style = choices[i];
      var name = style.name().replace('_',' ').toLowerCase(Locale.ROOT);
      var control = new HammerTheme.Control(panelX + 5 + width * i, rowY(index), width - 2, 22,
          "", style == chosen, () -> invoke(() -> select.accept(style))) {
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
          super.renderWidget(g, mx, my, pt);
          int x = getX() + this.width / 2, y = getY();
          g.fill(x - 8, y + 3, x + 8, y + 19, 0xff40454a);
          if (name.equals("none")) return;
          for (int n = 0; n < (name.contains("double") || name.contains("solid dash") ? 2 : 1); n++) {
            int line = x + n * 4 - 1;
            if (name.contains("dash") && (!name.contains("solid") || n == 1)) {
              for (int pos = 5; pos < 18; pos += 5) g.fill(line, y + pos, line + 2, y + pos + 3, HammerTheme.TEXT);
            } else g.fill(line, y + 4, line + 2, y + 18, HammerTheme.TEXT);
          }
        }
      };
      control.setTooltip(Tooltip.create(Component.literal(name)));
      addRenderableWidget(control);
    }
  }

  protected final void geometry(List<RoadMeshBuilder.Quad> faces, List<V3> endpoints) {
    geometry = List.copyOf(faces);
    voxelPreview.clear();
    if(!geometry.isEmpty() && com.sanctuary.roads.client.RoadClientSettings.enabled("road_voxel")) {
      var smooth=geometry;
      voxelPreview.request(()->RoadRenderer.structureSections(RoadMeshBuilder.sections(smooth))
          .stream().flatMap(section->section.quads().stream()).toList());
    }
    anchors = List.copyOf(endpoints);
    dirty = true;
    if (geometry.isEmpty()) return;
    V3 low = geometry.getFirst().a(), high = low;
    for (var face : geometry) {
      for (var point : List.of(face.a(), face.b(), face.c(), face.d())) {
        low = new V3(Math.min(low.x(), point.x()), Math.min(low.y(), point.y()), Math.min(low.z(), point.z()));
        high = new V3(Math.max(high.x(), point.x()), Math.max(high.y(), point.y()), Math.max(high.z(), point.z()));
      }
    }
    center = low.add(high).mul(.5);
    radius = Math.max(2, low.distance(high));
  }

  private boolean over(double x, double y) {
    return !geometry.isEmpty() && x >= previewX && x < previewX + previewW && y >= previewY && y < previewY + previewH;
  }

  @Override public boolean mouseClicked(double x, double y, int button) {
    if (button == 0 && getFocused() instanceof EditBox box && !box.isMouseOver(x,y) && !commitFocused()) return true;
    if (button == 0 && over(x, y)) {
      orbiting = true;
      return true;
    }
    return super.mouseClicked(x, y, button);
  }

  @Override public boolean mouseReleased(double x, double y, int button) {
    if (button == 0) heldRow = -1;
    if (orbiting && button == 0) {
      orbiting = false;
      return true;
    }
    return super.mouseReleased(x, y, button);
  }

  @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
    if (!orbiting || button != 0) return super.mouseDragged(x, y, button, dx, dy);
    if (!previewRotated && previewW > previewH * 2) yaw += .75;
    previewRotated = true;
    yaw += dx * .02;
    pitch = Math.clamp(pitch + dy * .02, -1.5, 1.5);
    dirty = true;
    return true;
  }

  @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
    if (!over(x, y)) {
      if (!commitFocused()) return true;
      scroll = Math.clamp(scroll - (int)Math.signum(dy), 0, Math.max(0, rows - visibleRows()));
      rebuildWidgets();
      return true;
    }
    zoom = Math.clamp(zoom * Math.pow(1.12, dy), .5, 5);
    dirty = true;
    return true;
  }

  private Point project(V3 position) {
    boolean wideStrip = previewW > previewH * 2;
    double viewYaw = wideStrip && !previewRotated ? yaw + .75 : yaw;
    double scale = (wideStrip ? Math.min(previewW - 18, Math.max(16, previewH - 20) * 3)
        : Math.min(previewW - 12, Math.max(10, previewH - 23))) * zoom / radius;
    var p = position.sub(center);
    double x = Math.cos(viewYaw) * p.x() - Math.sin(viewYaw) * p.z();
    double z = Math.sin(viewYaw) * p.x() + Math.cos(viewYaw) * p.z();
    double y = p.y() * Math.cos(pitch) - z * Math.sin(pitch);
    return new Point((float) (previewX + previewW / 2.0 + x * scale),
        (float) (previewY + 6 + previewH / 2.0 - y * scale),
        z * Math.cos(pitch) + p.y() * Math.sin(pitch));
  }

  @Override public void removed() {
    voxelPreview.clear();
    super.removed();
  }

  @Override public void render(GuiGraphics graphics, int mx, int my, float pt) {
    try {
      var ready=voxelPreview.poll();
      if(ready!=null && !ready.isEmpty()) {
        geometry=ready;
        dirty=true;
      }
    } catch(IllegalStateException failure) {
      dev.jonny.createroads.CreateRoads.LOGGER.warn("Could not build voxel construction preview",failure);
    }
    HammerTheme.frame(graphics, 4, 4, width - 8, height - 8, 0xf2171817);
    graphics.fill(5, 5, width - 5, 24, 0xff30281f);
    graphics.drawString(font, title, 12, 11, HammerTheme.GOLD);
    String info = notice.isBlank() ? summary() : notice;
    String shortInfo = font.plainSubstrByWidth(info, Math.max(36, width - 124));
    graphics.drawString(font, shortInfo, width - font.width(shortInfo) - 12, 11, HammerTheme.MUTED);
    HammerTheme.frame(graphics, panelX, contentStart - 1, panelW, contentEnd - contentStart + 1, 0xff242321);
    HammerTheme.frame(graphics, previewX, previewY, previewW, previewH, 0xff101818);
    for (var numeric : numerics) {
      String label = numberLabels.get(numeric.row);
      graphics.drawString(font, font.plainSubstrByWidth(label, panelW - 122), panelX + 8,
          rowY(numeric.row) + 6, HammerTheme.TEXT);
    }
    graphics.drawString(font, "Spline preview", previewX + 6, previewY + 5, HammerTheme.GOLD);
    if (previewW >= 205) {
      String help = "Drag to orbit · Scroll to zoom";
      graphics.drawString(font, help, previewX + previewW - font.width(help) - 6, previewY + 5, HammerTheme.MUTED);
    }
    if (rows > visibleRows()) graphics.drawString(font, "Scroll for more", 72, height - 20, HammerTheme.MUTED);
    renderControls(graphics, mx, my, pt);
    if (geometry.isEmpty() || previewH < 23) return;
    graphics.flush();
    graphics.enableScissor(previewX + 1, previewY + 15, previewX + previewW - 1, previewY + previewH - 1);
    if (dirty) {
      var next = new ArrayList<Projected>(geometry.size());
      for (var face : geometry) {
        next.add(new Projected(project(face.a()), project(face.b()),
            project(face.c()), project(face.d()), 0xff000000 | face.color()));
      }
      next.sort(Comparator.comparingDouble(Projected::depth));
      projected = List.copyOf(next);
      dirty = false;
    }
    var matrix = graphics.pose().last().pose();
    RenderSystem.setShader(GameRenderer::getPositionColorShader);
    RenderSystem.disableCull();
    RenderSystem.disableDepthTest();
    try {
      var builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
      for (var face : projected) {
        for (var point : new Point[] {face.a, face.b, face.c, face.a, face.c, face.d})
          builder.addVertex(matrix, point.x, point.y, 0).setColor(face.color);
      }
      BufferUploader.drawWithShader(builder.buildOrThrow());
    } finally {
      RenderSystem.enableDepthTest();
      RenderSystem.enableCull();
    }
    for (int i = 0; i < anchors.size(); i++) {
      var point = project(anchors.get(i));
      int x = Math.round(point.x), y = Math.round(point.y);
      graphics.fill(x - 2, y - 2, x + 3, y + 3, 0xff79dcff);
      graphics.drawString(font, i == 0 ? "A" : "B", x + 4, y - 4, 0xffe0f4ff);
    }
    graphics.disableScissor();
  }
}
