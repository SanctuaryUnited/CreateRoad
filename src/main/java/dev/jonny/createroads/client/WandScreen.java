package dev.jonny.createroads.client;

import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.ToolEdits;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

public final class WandScreen extends ToolPanelScreen {
  private V3 origin, translation = new V3(0, 0, 0);
  private double yaw;
  private String operation = "MOVE", name = "Road group";
  private List<String> names = List.of();
  private int blueprint, highwayLanes=4;
  private String loadedBlueprint;

  public WandScreen() {
    super("ROAD WAND");
    origin = FourTools.center(NetworkOperations.selection(FourTools.input(), FourTools.selection));
    BlueprintStore.names()
        .thenAccept(
            n ->
                net.minecraft.client.Minecraft.getInstance()
                    .execute(
                        () -> {
                          names = n;
                          if (minecraft != null && minecraft.screen == this) rebuildWidgets();
                        }));
  }

  @Override
  protected String[] tabs() {
    return new String[] {"Select", "Clipboard", "Blueprints", "Bulk"};
  }

  @Override
  protected String help() {
    return "Left-click: select. Shift-click: add/remove. Right-click: menu. Box selection: drag in"
        + " world view.";
  }

  @Override
  protected String summary() {
    return FourTools.selection.size() + " sections • " + operation + " • " + (int) yaw + "°";
  }

  private void copy() {
    if (FourTools.selection.isEmpty()) throw new IllegalArgumentException("Select roads first.");
    loadedBlueprint=null;
    FourTools.clipboard = NetworkOperations.selection(FourTools.input(), FourTools.selection);
    FourTools.clipboardOrigin = FourTools.center(FourTools.clipboard);
    notice = "Copied " + FourTools.clipboard.roads().size() + " sections.";
  }

  private void paste() {
    if (FourTools.clipboard == null)
      throw new IllegalArgumentException("Copy or load a blueprint first.");
    operation = "PASTE";
    origin = FourTools.clipboardOrigin;
    translation = FourTools.target().sub(origin);
  }

  @Override
  protected void contents() {
    if (tab == 0) {
      row(
          "Select connected roads",
          () -> {
            var connected = NetworkOperations.connected(FourTools.input(), FourTools.selection);
            FourTools.selection.clear();
            FourTools.selection.addAll(connected);
          });
      row("Drag box selection…", () -> minecraft.setScreen(new SelectionBoxScreen(this)));
      row(
          "Clear selection",
          () -> {
            FourTools.selection.clear();
            FourTools.anchors.clear();
            FourTools.groupPreview = List.of();
          });
    } else if (tab == 1) {
      row("Copy selected roads", this::copy);
      row("Paste clipboard preview", ()->{ loadedBlueprint=null; paste(); });
      row(
          "Cut and move preview",
          () -> {
            copy();
            operation = "MOVE";
            origin = FourTools.clipboardOrigin;
            translation = FourTools.target().sub(origin);
          });
      row(
          "Duplicate selection preview",
          () -> {
            operation = "DUPLICATE";
            translation = new V3(8, 0, 0);
          });
      transforms();
    } else if (tab == 2) {
      int y = 42 + (rows++ - scroll) * 24;
      if (y >= 42 && y + 20 < height - 84) {
        var edit =
            new EditBox(font, panelX + 10, y, panelW - 20, 20, Component.literal("Blueprint name"));
        edit.setMaxLength(48);
        edit.setValue(name);
        edit.setResponder(v -> name = v);
        addRenderableWidget(edit);
      }
      row(
          "Save / export selection",
          () -> {
            copy();
            notice = "Saving…";
            BlueprintStore.save(name, FourTools.clipboard)
                .whenComplete(
                    (v, e) ->
                        minecraft.execute(
                            () -> {
                              notice =
                                  e == null
                                      ? "Saved in create_roads/blueprints"
                                      : e.getCause().getMessage();
                              BlueprintStore.names()
                                  .thenAccept(
                                      n ->
                                          minecraft.execute(
                                              () -> {
                                                names = n;
                                                rebuildWidgets();
                                              }));
                            }));
          });
      row(
          "Blueprint: " + (names.isEmpty() ? "None" : names.get(blueprint % names.size())),
          () -> {
            if (!names.isEmpty()) blueprint = (blueprint + 1) % names.size();
          });
      row(
          "Load / import preview",
          () -> {
            if (names.isEmpty())
              throw new IllegalArgumentException("Place .snbt files in create_roads/blueprints.");
            String selected=names.get(blueprint % names.size());
            BlueprintStore.load(selected)
                .whenComplete(
                    (in, e) ->
                        minecraft.execute(
                            () -> {
                              if (e != null) {
                                notice = e.getCause().getMessage();
                                return;
                              }
                              loadedBlueprint=selected;
                              highwayLanes=4;
                              FourTools.clipboard = in;
                              FourTools.clipboardOrigin = BlueprintStore.builtIn(selected)
                                  ? new V3(0,0,0) : FourTools.center(in);
                              paste();
                              changed();
                              rebuildWidgets();
                            }));
          });
      if(operation.equals("PASTE") && BlueprintStore.resizable(loadedBlueprint))
        row("Highway Lanes: "+highwayLanes,()->{
          int lanes=(int)next(highwayLanes,4,6,8);
          var variant=BlueprintStore.preset(loadedBlueprint,lanes);
          FourTools.clipboard=variant;
          highwayLanes=lanes;
        });
      row(
          "Delete saved blueprint…",
          () -> {
            if (names.isEmpty()) return;
            String n = names.get(blueprint % names.size());
            if(BlueprintStore.builtIn(n))throw new IllegalArgumentException("This blueprint is built in.");
            minecraft.setScreen(
                new ConfirmScreen(
                    ok -> {
                      if (ok)
                        BlueprintStore.delete(n)
                            .thenRun(
                                () ->
                                    minecraft.execute(
                                        () -> {
                                          names = names.stream().filter(v -> !v.equals(n)).toList();
                                          minecraft.setScreen(this);
                                        }));
                      else minecraft.setScreen(this);
                    },
                    Component.literal("Delete blueprint " + n + "?"),
                    Component.literal("Placed roads remain.")));
          });
      transforms();
    } else {
      row("Mass delete selected roads…", () -> FourTools.confirmDelete(FourTools.selection, this));
      row("Move selected network", () -> operation = "MOVE");
      row("Copy and duplicate", () -> operation = "DUPLICATE");
      row("Undo last Wand action", () -> FourTools.history("UNDO"));
      row("Redo last Wand action", () -> FourTools.history("REDO"));
      transforms();
    }
  }

  private void transforms() {
    row("X offset: " + translation.x() + " (+1)", () -> translation = translation.add(1, 0, 0));
    row("X offset: −1", () -> translation = translation.add(-1, 0, 0));
    row("Elevation: " + translation.y() + " (+1)", () -> translation = translation.add(0, 1, 0));
    row("Elevation: −1", () -> translation = translation.add(0, -1, 0));
    row("Z offset: " + translation.z() + " (+1)", () -> translation = translation.add(0, 0, 1));
    row("Z offset: −1", () -> translation = translation.add(0, 0, -1));
    row("Rotate preview: " + (int) yaw + "°", () -> yaw = Snapping.wrap(yaw + 15));
    row(
        "Reset transform",
        () -> {
          translation = new V3(0, 0, 0);
          yaw = 0;
        });
  }

  @Override
  protected void changed() {
    try {
      var in = operation.equals("PASTE") ? FourTools.clipboard : FourTools.input();
      if (in == null) return;
      var ids = operation.equals("PASTE") ? in.roads().keySet() : Set.copyOf(FourTools.selection);
      var transformed =
          NetworkOperations.transform(
              NetworkOperations.selection(in, ids),
              ids,
              origin,
              translation,
              yaw,
              false,
              minecraft.player.getUUID());
      FourTools.groupPreview = List.copyOf(transformed.roads().values());
    } catch (IllegalArgumentException e) {
      notice = e.getMessage();
      FourTools.groupPreview = List.of();
    }
  }

  @Override
  protected void apply() {
    if (tab == 0) {
      onClose();
      return;
    }
    var t = FourTools.command(operation, FourTools.selection);
    t.put("origin", RoadCodec.vector(origin));
    t.put("translation", RoadCodec.vector(translation));
    t.putDouble("yaw", yaw);
    if (operation.equals("PASTE")) {
      if (FourTools.clipboard == null)
        throw new IllegalArgumentException("Copy or load a blueprint first.");
      t.put("blueprint", ToolEdits.encode(FourTools.clipboard));
      if(RoadController.pending)throw new IllegalArgumentException("Wait for the queued road operation.");
      minecraft.setScreen(VegetationConfirmScreen.blueprint(this,t,FourTools.clipboard.roads().size(),
          ()->{ RoadController.pending=true; FourTools.groupPreview=List.of(); }));
      return;
    }
    if (operation.equals("MOVE")) {
      minecraft.setScreen(
          new ConfirmScreen(
              ok -> {
                if (ok) {
                  FourTools.send(t);
                  onClose();
                } else minecraft.setScreen(this);
              },
              Component.literal("Move the selected road network?"),
              Component.literal(
                  "Relative geometry is preserved. Unselected joined roads prevent the"
                      + " operation.")));
    } else {
      FourTools.send(t);
      onClose();
    }
  }

  @Override
  public void onClose() {
    FourTools.groupPreview = List.of();
    super.onClose();
  }
}
