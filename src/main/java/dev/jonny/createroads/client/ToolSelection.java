package dev.jonny.createroads.client;

import net.minecraft.client.Minecraft;

/** Clear local editing state, never cancel an accepted server job or modify road data. */
public final class ToolSelection {
  private ToolSelection() {}

  public static void deselect() {
    RoadController.cancel();
    AnchorController.reset();
    ParkingController.clear();
    AnchorController.enabled = true;
    FourTools.clear();
    MagneticTools.clear();
    MagneticBuild.cancel();
    PavementRoller.clear();
    RoadController.selected = null;
    RoadController.deckFocus = null;
    RoadController.target = null;
    RoadController.preview = null;
    RoadController.valid = true;
    EditorPreview.clearPreview();
    RoadRenderer.previewChanged();
    RoadController.status = "Deselected. Existing roads and submitted jobs are unchanged.";
    Minecraft.getInstance().setScreen(null);
  }
}
