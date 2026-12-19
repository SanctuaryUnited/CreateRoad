package dev.jonny.createroads.client;

import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;

final class RoadPaletteScreen extends Screen {
  private final Screen parent;
  private final int selected;
  private final boolean defaults;
  private final IntConsumer pick;
  private int left, top;

  RoadPaletteScreen(Screen parent, int selected, boolean defaults, IntConsumer pick) {
    super(Component.literal("Choose color"));
    this.parent = parent;
    this.selected = selected;
    this.defaults = defaults;
    this.pick = pick;
  }

  static int rgb(DyeColor dye) { return dye.getTextureDiffuseColor() & 0xffffff; }

  @Override protected void init() {
    left = (width - 224) / 2;
    top = (height - 120) / 2;
    for (var dye : DyeColor.values()) {
      int id = dye.getId();
      var button = new Swatch(left + 12 + id % 8 * 25, top + 29 + id / 8 * 26, dye);
      button.setTooltip(Tooltip.create(Component.literal(dye.getName())));
      addRenderableWidget(button);
    }
    if (defaults) addRenderableWidget(Button.builder(Component.literal("Default"), ignored -> choose(-1))
        .bounds(left + 12, top + 87, 92, 20).build());
    addRenderableWidget(Button.builder(Component.literal("Cancel"), ignored -> onClose())
        .bounds(left + 119, top + 87, 92, 20).build());
  }

  private final class Swatch extends Button {
    private final DyeColor dye;
    Swatch(int x, int y, DyeColor dye) {
      super(x, y, 23, 23, Component.literal(dye.getName()),
          ignored -> choose(dye.getId()), DEFAULT_NARRATION);
      this.dye = dye;
    }

    @Override protected void renderWidget(GuiGraphics graphics, int mx, int my, float pt) {
      int x = getX(), y = getY();
      graphics.fill(x, y, x + 23, y + 23,
          dye.getId() == selected || isHoveredOrFocused() ? 0xffebf7ff : 0xff4f728a);
      graphics.fill(x + 2, y + 2, x + 21, y + 21, 0xff000000 | dye.getTextureDiffuseColor());
    }
  }

  private void choose(int color) {
    pick.accept(color);
    onClose();
  }

  @Override public void onClose() { minecraft.setScreen(parent); }
  @Override public boolean isPauseScreen() { return false; }
  @Override public void renderBackground(GuiGraphics g, int x, int y, float pt) {
    g.fill(0, 0, width, height, 0xaa0a1019);
    g.fill(left, top, left + 224, top + 120, 0xff182a3b);
    g.drawString(font, title, left + 12, top + 12, 0xffe7f2f9);
  }
}
