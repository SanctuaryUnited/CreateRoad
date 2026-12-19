package dev.jonny.createroads.client;

import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.road.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class RampScreen extends Screen {
  private final RoadSpline selected = RoadController.selectedRoad();
  private final RoadModule existing =
      selected == null
          ? null
          : ClientRoads.MODULES.values().stream()
              .filter(m -> m.type().equals("ramp") && m.roads().get(1).equals(selected.id()))
              .findFirst()
              .orElse(null);
  private final RoadSpline parent =
      existing == null ? selected : ClientRoads.ROADS.get(existing.roads().get(0));
  private int lane;
  private double taper = 16;
  private int angle = 30;
  private boolean entrance, added;
  private int x, y, w, h, step;

  public RampScreen() {
    super(Component.literal("Merge / Split: ramp"));
    if (existing != null) {
      lane = (int) existing.value("lane", 0);
      taper = existing.value("taper", 16);
      angle = (int) existing.value("angle", 30);
      entrance = Boolean.parseBoolean(existing.parameters().get("entrance"));
      added = Boolean.parseBoolean(existing.parameters().get("addedLane"));
    }
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private void button(int row, String text, Runnable action) {
    addRenderableWidget(
        Button.builder(
                Component.literal(text),
                b -> {
                  action.run();
                  rebuildWidgets();
                })
            .bounds(x + 12, y + 34 + row * step, w - 24, 20)
            .build());
  }

  @Override
  protected void init() {
    w = Math.min(400, width - 12);
    h = Math.min(252, height - 8);
    step = height < 270 ? 20 : 24;
    x = (width - w) / 2;
    y = Math.max(4, (height - h) / 2);
    if (parent == null) {
      button(0, "Select a parent road first", () -> minecraft.setScreen(null));
      return;
    }
    lane = Math.clamp(lane, 0, parent.settings().maxLanes() - 1);
    button(0, "Module: " + (entrance ? "On-ramp" : "Off-ramp"), () -> entrance = !entrance);
    button(
        1,
        "Parent child lane: " + (lane + 1) + " / " + parent.settings().maxLanes(),
        () -> lane = lane == 0 ? parent.settings().maxLanes() - 1 : 0);
    button(
        2, "Taper length: " + (int) taper + " blocks", () -> taper = taper >= 64 ? 8 : taper + 8);
    button(3, "Departure handle: " + angle + " degrees", () -> angle = angle >= 45 ? 5 : angle + 5);
    button(
        4,
        "Connection: " + (added ? "Add parallel auxiliary lane" : "Merge with chosen lane"),
        () -> added = !added);
    button(
        5,
        existing == null ? "Position merge in world" : "Reposition existing merge",
        () -> {
          var spec = new RampBuilder.Spec(lane, taper, angle, entrance, added);
          if (existing == null) RoadController.beginRamp(spec);
          else RoadController.beginRampEdit(existing, spec);
          minecraft.setScreen(null);
        });
    button(
        6,
        existing == null ? "Cancel" : "Apply merge settings",
        () -> {
          if (existing == null) minecraft.setScreen(new RoadDetailsScreen());
          else {
            RoadController.reconfigureRamp(
                existing,
                new RampBuilder.Spec(lane, taper, angle, entrance, added),
                (int) existing.value("segment", 0),
                existing.value("t", 0));
            minecraft.setScreen(null);
          }
        });
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float dt) {
    renderBackground(g, mx, my, dt);
    g.fill(x, y, x + w, y + h, 0xf0181c22);
    g.fill(x, y, x + w, y + 3, 0xffc9a35c);
    g.drawString(font, "MERGE / SPLIT: RAMP", x + 12, y + 14, 0xffedcf8d);
    for (var b : renderables) b.render(g, mx, my, dt);
    int notes = Math.max(34 + 7 * step + 4, h - 28);
    if (notes + 9 < h)
      g.drawString(
          font, "Lock the merge, draw outward, then Enter.", x + 12, y + notes, 0xffb8c7ca);
    if (notes + 22 < h)
      g.drawString(
          font, "On-ramp traffic travels toward the parent.", x + 12, y + notes + 13, 0xff81d9cb);
  }
}
