package dev.jonny.createroads.client;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Shared compact construction UI. The world remains visible and no transaction occurs on tab
 * changes.
 */
public abstract class ToolPanelScreen extends Screen {
  protected int panelX, panelW, tab, scroll, rows;
  protected boolean collapsed;
  protected String notice = "";

  protected ToolPanelScreen(String title) {
    super(Component.literal(title));
  }

  protected abstract String[] tabs();

  protected abstract void contents();

  protected abstract void apply();

  protected void changed() {}

  protected void beforeTabChange(int selected) {}

  protected void undo() {
    FourTools.history("UNDO");
  }

  protected String help() {
    return "R: properties  •  Esc: cancel";
  }

  protected String summary() {
    return "Preview changes before Apply";
  }

  @Override
  protected void init() {
    panelW = Math.min(258, Math.max(190, width / 2));
    panelX = width - panelW - 8;
    rows = 0;
    String[] tabs = tabs();
    int bw = Math.min(116, (width - 16) / tabs.length);
    for (int i = 0; i < tabs.length; i++) {
      final int selected = i;
      button(
          8 + i * bw,
          height - 29,
          bw - 2,
          21,
          tabs[i],
          () -> {
            beforeTabChange(selected);
            tab = selected;
            scroll = 0;
          });
    }
    button(width - 30, 9, 20, 18, collapsed ? "<" : ">", () -> collapsed = !collapsed);
    button(
        8,
        62,
        146,
        20,
        "Deselect [" + RoadClient.CANCEL.getTranslatedKeyMessage().getString() + "]",
        ToolSelection::deselect);
    if (collapsed) return;
    contents();
    int w = (panelW - 28) / 3;
    button(panelX + 10, height - 59, w, 20, "Apply", this::apply);
    button(panelX + 14 + w, height - 59, w, 20, "Cancel", this::onClose);
    button(panelX + 18 + w * 2, height - 59, w, 20, "Undo", this::undo);
  }

  protected Button button(int x, int y, int w, int h, String label, Runnable action) {
    var button =
        new FlatButton(
            x,
            y,
            w,
            h,
            label,
            () -> {
              try {
                action.run();
                if (minecraft.screen == this) {
                  rebuildWidgets();
                  changed();
                }
              } catch (IllegalArgumentException e) {
                notice = e.getMessage();
              }
            });
    addRenderableWidget(button);
    return button;
  }

  protected void row(String label, Runnable action) {
    int y = 42 + (rows++ - scroll) * 24;
    if (y >= 42 && y + 21 < height - 84) button(panelX + 10, y, panelW - 20, 21, label, action);
  }

  protected static double next(double old, double... values) {
    for (int i = 0; i < values.length; i++)
      if (Math.abs(old - values[i]) < 1e-7) return values[(i + 1) % values.length];
    return values[0];
  }

  @Override
  public boolean keyPressed(int key, int scan, int modifiers) {
    if (!(getFocused() instanceof EditBox) && RoadClient.CANCEL.matches(key, scan)) {
      ToolSelection.deselect();
      return true;
    }
    return super.keyPressed(key, scan, modifiers);
  }

  @Override
  public boolean mouseScrolled(double x, double y, double dx, double dy) {
    scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, rows - (height - 129) / 24));
    rebuildWidgets();
    return true;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public void renderBackground(GuiGraphics g, int x, int y, float pt) {}

  @Override
  public void onClose() {
    EditorPreview.clearPreview();
    RoadController.preview = null;
    RoadRenderer.previewChanged();
    minecraft.setScreen(null);
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float pt) {
    if (!collapsed) {
      g.fill(panelX, 8, width - 8, height - 67, 0xed101b28);
      g.fill(panelX, 8, width - 8, 34, 0xff203c57);
      g.fill(panelX, height - 81, width - 8, height - 33, 0xed101b28);
      g.drawString(font, title, panelX + 10, 17, 0xffe6eff9);
    }
    g.fill(8, 8, Math.min(panelX - 8, 238), 57, 0xce101b28);
    g.drawString(font, "CREATE: ROADS / TOOLS", 16, 16, 0xff62bcf4);
    g.drawWordWrap(
        font,
        Component.literal(help()),
        16,
        31,
        Math.max(100, Math.min(panelX - 30, 208)),
        0xffc6d4df);
    g.fill(5, height - 33, width - 5, height - 4, 0xf0101b28);
    if (!collapsed) {
      String info = notice.isBlank() ? summary() : notice;
      g.drawString(
          font,
          font.plainSubstrByWidth(info, panelW - 20),
          panelX + 10,
          height - 77,
          notice.isBlank() ? 0xff90abbf : 0xffffc787);
    }
    super.render(g, mx, my, pt);
  }

  protected final void renderControls(GuiGraphics g, int mx, int my, float pt) {
    super.render(g, mx, my, pt);
  }

  private static final class FlatButton extends Button {
    FlatButton(int x, int y, int w, int h, String label, Runnable action) {
      super(x, y, w, h, Component.literal(label), b -> action.run(), DEFAULT_NARRATION);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
      int color = !active ? 0xff1b2734 : isHoveredOrFocused() ? 0xff326c94 : 0xff233e55;
      g.fill(getX(), getY(), getX() + width, getY() + height, color);
      g.fill(
          getX(),
          getY() + height - 1,
          getX() + width,
          getY() + height,
          isHoveredOrFocused() ? 0xff70caff : 0xff41617a);
      var font = net.minecraft.client.Minecraft.getInstance().font;
      g.drawCenteredString(
          font,
          font.plainSubstrByWidth(getMessage().getString(), width - 8),
          getX() + width / 2,
          getY() + (height - 8) / 2,
          active ? 0xffe4edf5 : 0xff718498);
    }
  }
}
