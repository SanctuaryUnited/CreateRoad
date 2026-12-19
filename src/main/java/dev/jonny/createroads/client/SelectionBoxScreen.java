package dev.jonny.createroads.client;

import dev.jonny.createroads.math.V3;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.joml.Vector4f;

/**
 * Screen-space rectangle, projected from the actual world render camera. No selection mutates
 * roads.
 */
public final class SelectionBoxScreen extends Screen {
  private final Screen back;
  private double x0, y0, x1, y1;
  private boolean dragging;

  public SelectionBoxScreen(Screen back) {
    super(Component.literal("Box selection"));
    this.back = back;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public void renderBackground(GuiGraphics g, int x, int y, float pt) {}

  @Override
  public boolean mouseClicked(double x, double y, int button) {
    if (button != 0) return super.mouseClicked(x, y, button);
    x0 = x1 = x;
    y0 = y1 = y;
    dragging = true;
    return true;
  }

  @Override
  public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
    if (!dragging) return false;
    x1 = x;
    y1 = y;
    return true;
  }

  private boolean inside(V3 p) {
    if (FourTools.worldToClip == null) return false;
    var v = new Vector4f((float) p.x(), (float) p.y(), (float) p.z(), 1).mul(FourTools.worldToClip);
    if (v.w <= 0) return false;
    double x = (v.x / v.w + 1) * width / 2, y = (1 - v.y / v.w) * height / 2;
    return x >= Math.min(x0, x1)
        && x <= Math.max(x0, x1)
        && y >= Math.min(y0, y1)
        && y <= Math.max(y0, y1);
  }

  @Override
  public boolean mouseReleased(double x, double y, int button) {
    if (!dragging) return false;
    x1 = x;
    y1 = y;
    dragging = false;
    if (!hasShiftDown()) {
      FourTools.selection.clear();
      FourTools.anchors.clear();
    }
    for (var road : ClientRoads.ROADS.values()) {
      for (var cp : road.points())
        if (cp.anchored() && inside(cp.position())) FourTools.anchors.add(cp.anchor());
      if (road.samples(1).stream().anyMatch(s -> inside(s.position())))
        FourTools.selection.add(road.id());
    }
    minecraft.setScreen(back);
    return true;
  }

  @Override
  public void onClose() {
    minecraft.setScreen(back);
  }

  @Override
  public void render(GuiGraphics g, int x, int y, float pt) {
    if (dragging) {
      int a = (int) Math.min(x0, x1),
          b = (int) Math.min(y0, y1),
          c = (int) Math.max(x0, x1),
          d = (int) Math.max(y0, y1);
      g.fill(a, b, c, d, 0x393a9fff);
      g.renderOutline(a, b, Math.max(1, c - a), Math.max(1, d - b), 0xff62bdff);
    }
    g.fill(8, 8, 290, 34, 0xd0101b28);
    g.drawString(font, "Drag to select roads • Shift adds • Esc cancels", 15, 18, 0xffb7dfff);
    super.render(g, x, y, pt);
  }
}
