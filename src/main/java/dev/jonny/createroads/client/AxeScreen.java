package dev.jonny.createroads.client;

import dev.jonny.createroads.math.Snapping;
import dev.jonny.createroads.road.*;
import java.util.*;

public final class AxeScreen extends ToolPanelScreen {
  private final RoadControlPoint anchor;
  private double yaw;

  public AxeScreen(RoadControlPoint anchor) {
    super("ROAD AXE / ANCHOR ROTATION");
    this.anchor = anchor;
    yaw = anchor == null ? 0 : anchor.yaw();
  }

  @Override
  protected String[] tabs() {
    return new String[] {"Rotation"};
  }

  @Override
  protected String help() {
    return "Aim at a Parent Anchor. Left-click: +15°. Shift-left: −15°. Right-click: preview menu.";
  }

  @Override
  protected String summary() {
    return "Current yaw: " + (int) yaw + "° • position preserved";
  }

  @Override
  protected void contents() {
    if (anchor == null) {
      row("Aim at a Parent Anchor first", () -> {});
      return;
    }
    row("Rotate left −15°", () -> yaw = Snapping.wrap(yaw - 15));
    row("Rotate right +15°", () -> yaw = Snapping.wrap(yaw + 15));
    row(
        "Reset to reference: " + (int) FourTools.axeReference + "°",
        () -> yaw = FourTools.axeReference);
    row("Undo rotation", () -> FourTools.history("UNDO"));
    row("Redo rotation", () -> FourTools.history("REDO"));
  }

  @Override
  protected void changed() {
    if (anchor == null) return;
    FourTools.axeAnchor = anchor.heading(yaw);
    try {
      var before = FourTools.input();
      var after = NetworkOperations.rotateAnchor(before, anchor.anchor(), yaw);
      FourTools.groupPreview =
          after.roads().values().stream()
              .filter(r -> !r.equals(before.roads().get(r.id())))
              .toList();
    } catch (IllegalArgumentException e) {
      notice = e.getMessage();
      FourTools.groupPreview = List.of();
    }
  }

  @Override
  protected void apply() {
    if (anchor == null) throw new IllegalArgumentException("Select a Parent Anchor first.");
    FourTools.rotate(anchor, yaw);
    onClose();
  }

  @Override
  public void onClose() {
    FourTools.groupPreview = List.of();
    FourTools.axeAnchor = null;
    super.onClose();
  }
}
