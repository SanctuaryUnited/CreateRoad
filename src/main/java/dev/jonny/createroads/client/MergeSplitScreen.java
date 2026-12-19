package dev.jonny.createroads.client;

import dev.jonny.createroads.road.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Staged width/flow editor. World preview uses the existing cancellable spline draft. */
public final class MergeSplitScreen extends Screen {
  private RoadSettings staged;
  private final RoadSpline selected = RoadController.selectedRoad();
  private int x, y, w, panelHeight, rowStep;

  public MergeSplitScreen() {
    super(Component.literal("Merge / Split"));
    staged = selected == null ? RoadController.settings : selected.settings();
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private void button(int row, String label, Runnable action) {
    addRenderableWidget(
        Button.builder(
                Component.literal(label),
                b -> {
                  action.run();
                  rebuildWidgets();
                })
            .bounds(x + 12, y + 34 + row * rowStep, w - 24, 20)
            .build());
  }

  @Override
  protected void init() {
    w = Math.min(410, width - 12);
    panelHeight = Math.min(258, height - 8);
    rowStep = height < 260 ? 20 : 23;
    x = (width - w) / 2;
    y = Math.max(4, (height - panelHeight) / 2);
    button(
        0,
        "Traffic: "
            + (staged.flow() == 0
                ? (staged.lanes() == 1 ? "One-way (saved direction)" : "Two-way")
                : staged.flow() > 0 ? "One-way along spline" : "One-way against spline"),
        () -> {
          int flow = staged.flow() == 0 ? 1 : staged.flow() == 1 ? -1 : 0;
          staged =
              staged.withProfile(
                  flow, flow == 0 ? staged.lanes() : staged.endLanes(), staged.transitionLength());
        });
    button(
        1,
        "Lane transition: " + staged.lanes() + " → " + staged.endLanes(),
        () -> {
          int[] counts = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
          int next = 0;
          for (int i = 0; i < counts.length; i++)
            if (counts[i] == staged.endLanes()) next = (i + 1) % counts.length;
          staged =
              staged.withProfile(
                  staged.flow() == 0 ? 1 : staged.flow(), counts[next], staged.transitionLength());
        });
    button(
        2,
        "Transition length: " + (int) staged.transitionLength() + " blocks",
        () ->
            staged =
                staged.withProfile(
                    staged.flow(),
                    staged.endLanes(),
                    staged.transitionLength() >= 128 ? 8 : staged.transitionLength() + 8));
    button(3, "On / off ramp settings…", () -> minecraft.setScreen(new RampScreen()));
    button(
        4,
        "Preview in world · Enter applies / Esc cancels",
        () -> {
          if (selected != null) RoadController.begin(RoadController.Mode.EDIT);
          RoadController.settings = staged;
          RoadController.refreshPreview();
          minecraft.setScreen(null);
        });
    button(
        5,
        "Apply traffic / transition",
        () -> {
          RoadController.applySettings(staged);
          minecraft.setScreen(null);
        });
    button(6, "Cancel", this::onClose);
  }

  @Override
  public void onClose() {
    minecraft.setScreen(new RoadDetailsScreen());
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float dt) {
    renderBackground(g, mx, my, dt);
    g.fill(x, y, x + w, y + panelHeight, 0xf0181c22);
    g.fill(x, y, x + w, y + 3, 0xffc9a35c);
    g.drawString(font, "MERGE / SPLIT WORKSHOP", x + 12, y + 13, 0xffedcf8d);
    for (var widget : renderables) widget.render(g, mx, my, dt);
    String[] notes = {
      "Width eases into the last section of the spline.",
      "Short roads use their full length for the taper.",
      "Different widths connect at matching end profiles."
    };
    int top = 34 + 7 * rowStep + 5;
    for (int i = 0; i < notes.length && top + i * 14 + 9 < panelHeight; i++)
      g.drawString(font, notes[i], x + 12, y + top + i * 14, 0xffb8c7ca);
  }
}
