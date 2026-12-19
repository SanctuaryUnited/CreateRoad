package dev.jonny.createroads.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class HammerTheme {
  public static final int TEXT = 0xfff5e6c5, MUTED = 0xffb6aba0, GOLD = 0xffffca78;
  public static final int STEEL = 0xff292927, BACK = 0xff171817, BORDER = 0xff555049;

  private HammerTheme() {}

  public static void frame(GuiGraphics g, int x, int y, int w, int h, int fill) {
    g.fill(x, y, x + w, y + h, fill);
    g.renderOutline(x, y, w, h, BORDER);
  }

  public static class Control extends Button {
    private final boolean selected;

    public Control(int x, int y, int w, int h, String label, boolean selected, Runnable action) {
      super(x, y, w, h, Component.literal(label), b -> action.run(), DEFAULT_NARRATION);
      this.selected = selected;
    }

    @Override protected void renderWidget(GuiGraphics g, int mx, int my, float dt) {
      int x = getX(), y = getY();
      int fill = !active ? BACK : selected ? 0xff4f3921 : isHoveredOrFocused() ? 0xff45413b : STEEL;
      g.fill(x, y, x + width, y + height, fill);
      g.renderOutline(x, y, width, height, selected || isFocused() ? GOLD : BORDER);
      if (active) g.fill(x + 1, y + height - 3, x + width - 1, y + height - 1,
          selected ? 0xff9a652f : 0xff201f1c);
      var font = Minecraft.getInstance().font;
      g.drawCenteredString(font, font.plainSubstrByWidth(getMessage().getString(), width - 6),
          x + width / 2, y + (height - 8) / 2, active ? TEXT : 0xff827b71);
    }
  }
}
