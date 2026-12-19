package dev.jonny.createroads.client;

import dev.jonny.createroads.parking.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Typed dimensions and an editor-independent background job. */
public final class ParkingScreen extends ToolPanelScreen {
  private final BlockPos aPos, bPos;
  private final RoadControlPoint a, b;
  private UUID id = UUID.randomUUID();
  private RoadSpline existing;
  private dev.jonny.createroads.module.RoadModule existingModule;
  private final Map<String, String> values = new LinkedHashMap<>();
  private boolean flipped;

  public ParkingScreen(BlockPos ap, RoadControlPoint a, BlockPos bp, RoadControlPoint b) {
    super("PARKING LOT");
    aPos = ap;
    bPos = bp;
    this.a = a;
    this.b = b;
    defaults();
    plan();
  }

  public ParkingScreen(
      BlockPos ap,
      RoadControlPoint a,
      BlockPos bp,
      RoadControlPoint b,
      RoadSpline road,
      dev.jonny.createroads.module.RoadModule module) {
    this(ap, a, bp, b);
    existing = road;
    existingModule = module;
    id = road.id();
    var s = ParkingLot.spec(module);
    put("Depth", s.depth());
    put("Space width", s.spaceWidth());
    flipped = s.flipped();
    if (ParkingPlan.modern(module)) {
      var p = ParkingPlan.read(module, road.owner());
      put("Aisle width", p.aisleWidth());
      put("Space depth", p.spaceDepth());
      put("Row spacing", p.rowSpacing());
      put("Aisles (0 = Auto)", p.requestedAisles());
    }
  }

  private void defaults() {
    put("Depth", 18);
    put("Space width", 2.5);
    put("Aisle width", 7);
    put("Space depth", 5.5);
    put("Row spacing", 11);
    put("Aisles (0 = Auto)", 0);
    flipped = false;
  }

  private void put(String k, double v) {
    values.put(k, Double.toString(v));
  }

  private double value(String k) {
    try {
      double v = Double.parseDouble(values.get(k));
      if (!Double.isFinite(v)) throw new NumberFormatException();
      return v;
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("Check " + k + ".");
    }
  }

  public ParkingPlan plan() {
    double count = value("Aisles (0 = Auto)");
    if (count < 0 || count != Math.floor(count) || count > Integer.MAX_VALUE)
      throw new IllegalArgumentException("Aisles must be a whole number, or 0 for Auto.");
    var owner =
        existing == null
            ? net.minecraft.client.Minecraft.getInstance().player.getUUID()
            : existing.owner();
    return new ParkingPlan(
        id,
        owner,
        a,
        b,
        new ParkingLot.Spec(value("Depth"), value("Space width"), flipped),
        value("Aisle width"),
        value("Space depth"),
        value("Row spacing"),
        (int) count);
  }

  public ParkingLot.Draft draft() {
    var p = plan();
    return new ParkingLot.Draft(p.road(0, 0), p.unit(0).modules().getFirst());
  }

  protected String[] tabs() {
    return new String[] {"Layout", "Background job"};
  }

  protected String summary() {
    try {
      var p = plan();
      return p.rows() + " aisles • up to " + p.spaces() + " spaces • " + p.total() + " pieces";
    } catch (IllegalArgumentException e) {
      return e.getMessage();
    }
  }

  protected String help() {
    return "A → B is the FRONT. Dimensions start at 1 block. Apply queues a background build.";
  }

  protected void init() {
    super.init();
    try {
      changed();
    } catch (IllegalArgumentException e) {
      notice = e.getMessage();
    }
  }

  protected void contents() {
    if (tab == 1) {
      row(
          "Check background progress",
          () -> {
            var t = new CompoundTag();
            t.putString("op", "JOB_STATUS");
            RoadController.request(t);
          });
      row(
          "Cancel job; keep completed pieces",
          () -> {
            var t = new CompoundTag();
            t.putString("op", "CANCEL_JOB");
            RoadController.request(t);
          });
      row("Undo completed / canceled lot", () -> FourTools.history("UNDO"));
      return;
    }
    row("Back: " + (flipped ? "LEFT" : "RIGHT") + " of A → B", () -> flipped = !flipped);
    for (String k : values.keySet()) number(k);
    row("Reset layout defaults", this::defaults);
    if (existing != null)
      row("Delete entire lot…", () -> FourTools.confirmDelete(Set.of(id), this));
  }

  private void number(String key) {
    int y = 42 + (rows++ - scroll) * 24;
    if (y < 42 || y + 21 >= height - 84) return;
    button(panelX + 10, y, panelW - 112, 21, key, () -> {});
    var box = new EditBox(font, panelX + panelW - 99, y + 2, 86, 18, Component.literal(key));
    box.setMaxLength(16);
    box.setValue(values.get(key));
    box.setResponder(
        text -> {
          values.put(key, text);
          try {
            changed();
            notice = "";
          } catch (IllegalArgumentException e) {
            notice = e.getMessage();
          }
        });
    addRenderableWidget(box);
  }

  protected void changed() {
    var p = plan();
    if (existing != null)
      ParkingGeneration.validateUpdate(
          new GeometryState.Input(ClientRoads.ROADS, ClientRoads.JUNCTIONS, ClientRoads.MODULES),
          p);
    EditorPreview.parkingPreview(p);
  }

  public CompoundTag command() {
    var p = plan();
    var t = new CompoundTag();
    p.write(t);
    t.putString("op", existing == null ? "PARKING_CREATE" : "PARKING_UPDATE");
    t.put("frontA", ParkingController.anchor(aPos, a));
    t.put("frontB", ParkingController.anchor(bPos, b));
    t.put("road", RoadCodec.road(p.road(0, 0)));
    if (existing != null) {
      t.putLong("revision", existing.revision());
      t.put("expectedModule", RoadCodec.module(existingModule));
    }
    return t;
  }

  protected void apply() {
    changed();
    minecraft.setScreen(new VegetationConfirmScreen(this, draft().aisle(), command()));
  }
}
