package dev.jonny.createroads.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.paint.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Input and cached white lane highlight for the replacement paint-only tool. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class PavementRoller {
  public record Pick(
      RoadSpline road, RoadPath path, RoadSpline.Sample sample, int lane, double lateral) {}

  public static Pick hover, selected;
  public static final Set<Integer> boundaries = new LinkedHashSet<>();
  public static List<RoadMeshBuilder.Quad> highlight = List.of();
  private static Object highlightKey;
  private static long nextClick;
  public static PaintWorkbenchScreen rangeScreen, placementScreen;

  public static boolean placing() {
    return placementScreen != null;
  }

  public static Double rangeStart;

  public static boolean holding() {
    var p = Minecraft.getInstance().player;
    return p != null && !(p.getVehicle() instanceof com.sanctuary.roads.vehicle.RoadVehicle)
        && p.getMainHandItem().is(CreateRoads.PAINT_BRUSH.get());
  }

  public static boolean ranging() {
    return rangeScreen != null;
  }

  public static void clear() {
    DecorationPlacement.clear();
    hover = selected = null;
    boundaries.clear();
    placementScreen = null;
    rangeScreen = null;
    rangeStart = null;
    highlight = List.of();
    highlightKey = null;
  }

  public static Pick pick() {
    var road = AnchorController.pick();
    if (road == null) return null;
    var hit = RoadController.pickRoad(road);
    if (hit == null) return null;
    var path = new RoadPath(road);
    var sample = path.closest(hit.position());
    double distance =
        Math.clamp(
            DecalPlacement.snap(sample.distance(), path.length, PaintWorkbenchScreen.placementStep),
            0,
            path.length);
    sample = path.at(distance);
    double lateral = hit.position().sub(sample.position()).dot(sample.right());
    int lane = path.laneAt(sample, lateral);
    if (lane < 0) return null;
    return new Pick(road, path, sample, lane, lateral);
  }

  public static double station(Pick p) {
    return p.sample().distance() / p.path().length;
  }

  public static void open() {
    if (selected == null) {
      RoadController.status = "Aim at a lane and click to select paint.";
      return;
    }
    var road = ClientRoads.ROADS.get(selected.road().id());
    if (road == null) return;
    Minecraft.getInstance()
        .setScreen(
            new PaintWorkbenchScreen(road, selected.lane(), station(selected), selected.lateral()));
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    var mc = Minecraft.getInstance();
    if (!holding() || mc.player == null) {
      if (rangeScreen != null) EditorPreview.clearPreview();
      clear();
      return;
    }
    if (dev.jonny.createroads.hybrid.client.HybridClient.modularAim()) return;
    if (DecorationPlacement.active()) {
      DecorationPlacement.tick();
      return;
    }
    if (mc.screen == null) {
      if (!placing() && !ranging() && MagneticTools.tick(MagneticTools.Tool.ROLLER)) return;
      hover = pick();
      while (RoadClient.CANCEL.consumeClick()) {
        ToolSelection.deselect();
        clear();
        return;
      }
      while (RoadClient.DECK.consumeClick()) RoadController.cycleDeck();
      if (placing()
          && hover != null
          && hover.road().id().equals(placementScreen.source.id())
          && hover.lane() == placementScreen.lane) placementScreen.placementPreview(station(hover));
      while (RoadClient.SETTINGS.consumeClick()) {
        if (placing()) {
          var s = placementScreen;
          placementScreen = null;
          mc.setScreen(s);
          return;
        }
        selected = hover != null ? hover : selected;
        open();
      }
      while (RoadClient.UNDO.consumeClick()) FourTools.history("UNDO");
      while (RoadClient.REDO.consumeClick()) FourTools.history("REDO");
      if (ranging()
          && rangeStart != null
          && hover != null
          && hover.road().id().equals(rangeScreen.source.id())
          && hover.lane() == rangeScreen.lane) rangeScreen.rangePreview(rangeStart, station(hover));
    }
    var pick = mc.screen == null ? hover : selected;
    if (pick == null) {
      highlight = List.of();
      highlightKey = null;
      return;
    }
    var decal =
        pick.road().paint().artwork().decals().stream()
            .filter(
                d ->
                    DecalPlacement.contains(
                        pick.path(), d, pick.sample().distance(), pick.lateral()))
            .min(
                Comparator.comparingDouble(
                    d -> Math.abs(d.station() * pick.path().length - pick.sample().distance())))
            .orElse(null);
    if (decal != null && !placing()) {
      var key = List.of(pick.road(), decal);
      if (!key.equals(highlightKey)) {
        highlightKey = key;
        highlight = DecalPlacement.outline(pick.road(), decal, 0xffffffff);
      }
      return;
    }
    var boundary =
        PaintWorkbenchScreen.boundaryAt(pick.road(), pick.path(), pick.sample(), pick.lateral());
    var key = List.of(pick.road(), pick.lane(), boundary == null ? 0 : boundary);
    if (boundary != null) {
      if (key.equals(highlightKey)) return;
      highlightKey = key;
      highlight =
          BoundaryMeshBuilder.build(pick.road(), List.of(boundary)).stream()
              .map(
                  q ->
                      new RoadMeshBuilder.Quad(
                          q.a().add(0, .07, 0),
                          q.b().add(0, .07, 0),
                          q.c().add(0, .07, 0),
                          q.d().add(0, .07, 0),
                          0xfaffffff))
              .toList();
      return;
    }
    if (key.equals(highlightKey)) return;
    highlightKey = key;
    var faces = new ArrayList<RoadMeshBuilder.Quad>();
    var path = pick.path();
    var samples = path.samples;
    for (int i = 1; i < samples.size(); i++) {
      var a = samples.get(i - 1);
      var b = samples.get(i);
      double la = path.boundary(pick.lane(), a),
          ra = path.boundary(pick.lane() + 1, a),
          lb = path.boundary(pick.lane(), b),
          rb = path.boundary(pick.lane() + 1, b);
      faces.add(
          new RoadMeshBuilder.Quad(
              RoadMeshBuilder.edge(a, la, .07),
              RoadMeshBuilder.edge(b, lb, .07),
              RoadMeshBuilder.edge(b, rb, .07),
              RoadMeshBuilder.edge(a, ra, .07),
              0x32ffffff));
      for (int side : new int[] {0, 1}) {
        double x = side == 0 ? la : ra, z = side == 0 ? lb : rb;
        faces.add(
            new RoadMeshBuilder.Quad(
                RoadMeshBuilder.edge(a, x - .035, .08),
                RoadMeshBuilder.edge(b, z - .035, .08),
                RoadMeshBuilder.edge(b, z + .035, .08),
                RoadMeshBuilder.edge(a, x + .035, .08),
                0xfaffffff));
      }
    }
    highlight = List.copyOf(faces);
  }

  @SubscribeEvent
  public static void use(InputEvent.InteractionKeyMappingTriggered event) {
    var mc = Minecraft.getInstance();
    if (!holding() || mc.screen != null) return;
    if (!(event.isAttack() || event.isUseItem())) return;
    event.setCanceled(true);
    event.setSwingHand(false);
    if (event.getHand() != InteractionHand.MAIN_HAND
        || mc.level.getGameTime() < nextClick
        || RoadController.pending) return;
    nextClick = mc.level.getGameTime() + 5;
    if (DecorationPlacement.active()) {
      DecorationPlacement.click();
      return;
    }
    if (!placing() && !ranging() && MagneticTools.use(MagneticTools.Tool.ROLLER, event.isUseItem(), null)) return;
    var pick = pick();
    if (pick == null) return;
    if (placing()) {
      if (!pick.road().id().equals(placementScreen.source.id())
          || pick.lane() != placementScreen.lane) {
        RoadController.status = "Placement is locked to the selected lane.";
        return;
      }
      var s = placementScreen;
      s.placementPreview(station(pick));
      placementScreen = null;
      mc.setScreen(s);
      return;
    }
    if (ranging()) {
      if (!pick.road().id().equals(rangeScreen.source.id()) || pick.lane() != rangeScreen.lane) {
        RoadController.status = "Choose A and B on the selected lane of this road section.";
        return;
      }
      if (rangeStart == null) {
        rangeStart = station(pick);
        RoadController.status = "Paint start selected. Choose B; Backspace cancels.";
      } else {
        var screen = rangeScreen;
        screen.rangePreview(rangeStart, station(pick));
        rangeScreen = null;
        rangeStart = null;
        mc.setScreen(screen);
      }
      return;
    }
    var boundary =
        PaintWorkbenchScreen.boundaryAt(pick.road(), pick.path(), pick.sample(), pick.lateral());
    if (!mc.player.isShiftKeyDown()) boundaries.clear();
    if (boundary != null) boundaries.add(boundary);
    selected = pick;
    open();
  }
}
