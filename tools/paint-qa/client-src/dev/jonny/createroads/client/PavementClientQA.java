package dev.jonny.createroads.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.paint.*;
import dev.jonny.createroads.road.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Opt-in actual client screen/controller + queued server-edit test; never distributed. */
@EventBusSubscriber(modid = "create_roads", value = Dist.CLIENT)
public final class PavementClientQA {
  static int stage, ticks, photoFrames;
  static boolean done, reopen = Boolean.getBoolean("create_roads.qa.reopen");
  static volatile boolean saved, seeded;
  static String photo, worldId;
  static UUID roadId, transitionId;
  static UUID[] arrowBoards = new UUID[2];
  static RoadSpline road;
  static long began = System.nanoTime();

  static Path out() {
    return Path.of(System.getProperty("create_roads.qa.output"));
  }

  static void check(boolean value, String text) {
    if (!value) throw new IllegalStateException(text);
  }

  static void next(int s) {
    stage = s;
    ticks = 0;
    CreateRoads.LOGGER.info("Pavement native stage {}", s);
  }

  static void button(String prefix) {
    var mc = Minecraft.getInstance();
    for (int tries = 0; tries < 30; tries++) {
      var found =
          mc.screen.children().stream()
              .filter(w -> w instanceof Button)
              .map(w -> (Button) w)
              .filter(w -> w.active && w.getMessage().getString().startsWith(prefix))
              .findFirst();
      if (found.isPresent()) {
        found.get().onPress();
        return;
      }
      mc.screen.mouseScrolled(600, 200, 0, -1);
    }
    throw new IllegalStateException("Missing button " + prefix);
  }

  static void field(String name, String value) {
    Minecraft.getInstance().screen.children().stream()
        .filter(w -> w instanceof net.minecraft.client.gui.components.EditBox)
        .map(w -> (net.minecraft.client.gui.components.EditBox) w)
        .filter(w -> w.getMessage().getString().equals(name))
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("Missing field " + name))
        .setValue(value);
  }

  static boolean gpuReady() throws Exception {
    var field = RoadRenderer.class.getDeclaredField("CACHE");
    field.setAccessible(true);
    var cache = (Map<?, ?>) field.get(null);
    return cache.containsKey(roadId)
        && cache.containsKey(RoadRenderer.paintId(roadId))
        && cache.containsKey(transitionId);
  }

  static boolean ready() {
    return !RoadController.pending && !ClientRoads.rebuilding() && !RoadRenderer.updating();
  }

  static void view(double x, double y, double z, V3 target) {
    var mc = Minecraft.getInstance();
    mc.player.setPos(x, y, z);
    mc.player.getAbilities().flying = true;
    var delta = target.sub(new V3(x, y + mc.player.getEyeHeight(), z));
    mc.player.setYRot((float) Snapping.heading(new V3(0, 0, 0), delta));
    mc.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y(), delta.horizontal())));
    mc.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
  }

  static void roller() {
    var mc = Minecraft.getInstance();
    mc.player.setItemInHand(
        InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
    mc.getSingleplayerServer()
        .execute(
            () -> {
              var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
              p.setItemInHand(
                  InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
            });
  }

  static PaintWorkbenchScreen open() {
    road = ClientRoads.ROADS.get(roadId);
    var screen = new PaintWorkbenchScreen(road, 0, .5, -1.7);
    Minecraft.getInstance().setScreen(screen);
    return screen;
  }

  static void seed() {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () -> {
              var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
              p.setGameMode(GameType.CREATIVE);
              p.getAbilities().flying = true;
              p.onUpdateAbilities();
              p.serverLevel().setDayTime(6000);
              p.serverLevel().getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, p.server);
              road =
                  new RoadSpline(
                      UUID.randomUUID(),
                      p.getUUID(),
                      1,
                      List.of(
                          new RoadControlPoint(new V3(.5, -60, -39.5), 0),
                          new RoadControlPoint(new V3(.5, -60, 40.5), 0)),
                      RoadSettings.defaults(),
                      List.of());
              roadId = road.id();
              var n = RoadNetwork.get(p.serverLevel());
              n.put(road);
              for (int board = 0; board < 2; board++) {
                int direction = board == 0 ? 1 : -1;
                double x = board == 0 ? 70.5 : 120.5;
                var artwork = RoadArtwork.EMPTY;
                int lane = 0;
                for (var symbol : RoadArtwork.Symbol.values())
                  if (symbol.arrow())
                    artwork =
                        artwork.withDecal(
                            new RoadArtwork.Decal(
                                UUID.randomUUID(), symbol, lane++, .5, 1, 0, 0, 0, .2, false, ""));
                var boardRoad =
                    new RoadSpline(
                        UUID.randomUUID(),
                        p.getUUID(),
                        1,
                        List.of(
                            new RoadControlPoint(new V3(x, -60, -30.5), 0),
                            new RoadControlPoint(new V3(x, -60, 30.5), 0)),
                        new RoadSettings(
                                8,
                                3.5,
                                1,
                                RoadSettings.Surface.ASPHALT,
                                true,
                                true,
                                1,
                                15,
                                1,
                                0,
                                50)
                            .withProfile(direction, 8, 32),
                        List.of(),
                        RoadPaint.defaults().withArtwork(artwork));
                arrowBoards[board] = boardRoad.id();
                n.put(boardRoad);
              }
              n.refreshGeometry();
              RoadServer.snapshot(p);
              seeded = true;
            });
  }

  static void palette(int dye) {
    Minecraft.getInstance().screen.children().stream()
        .filter(w -> w instanceof Button && ((Button) w).getMessage().getString().isEmpty())
        .map(w -> (Button) w)
        .skip(dye)
        .findFirst()
        .orElseThrow()
        .onPress();
  }

  static void editorRegressions() {
    var mc = Minecraft.getInstance();
    var original = ClientRoads.ROADS.get(roadId);
    var four =
        new RoadSpline(
            original.id(),
            original.owner(),
            original.revision(),
            original.points(),
            RoadSettings.defaults().withProfile(0, 4, 48),
            original.junctions(),
            original.paint());
    var s = new PaintWorkbenchScreen(four, 0, .5, -5.25);
    mc.setScreen(s);
    button("Paint target:"); // right outside lane exposes only the right shoulder
    palette(14);
    check(s.stagedPaint().rightShoulder() == 14, "Outside lane can paint its shoulder");
    button("Selected lane:"); // interior lane must reset target to LANE
    palette(11);
    check(s.stagedPaint().rightShoulder() == 14, "Interior lane cannot retain shoulder access");
    check(
        s.stagedPaint().artwork().coats().stream().anyMatch(c -> c.lane() == 1 && c.color() == 11),
        "After changing lane, selected palette must paint that lane");
    button("Cancel");

    s = open();
    s.selectTab(2);
    button("Gallery page");
    button("NUMBER");
    boolean entered = false;
    for (int i = 0; i < 30 && !entered; i++) {
      var field =
          mc.screen.children().stream()
              .filter(w -> w instanceof net.minecraft.client.gui.components.EditBox)
              .map(w -> (net.minecraft.client.gui.components.EditBox) w)
              .filter(w -> w.getValue().equals("25"))
              .findFirst();
      if (field.isPresent()) {
        field.get().setValue("");
        entered = true;
      } else mc.screen.mouseScrolled(600, 200, 0, -1);
    }
    check(entered, "Native number input field must be exercised");
    for (int i = 0; i < 30; i++) mc.screen.mouseScrolled(600, 200, 0, 1);
    button("Gallery page");
    button("Gallery page");
    button("STRAIGHT");
    check(
        mc.screen == s && s.notice.contains("digits"),
        "Invalid number must remain an editable validation error on gallery selection");
    photo = "14-gallery-validation.png";
    button("Cancel");
    check(
        ClientRoads.ROADS.get(roadId).equals(original), "Validation/cancel cannot mutate the road");

    var hammer = new HammerScreen(original);
    mc.setScreen(hammer);
    button("Transition");
    button("Start lanes A:");
    check(
        AnchorController.draft.settings().transitionSide() != 0
            && AnchorController.draft.settings().valid(),
        "Changing start count alone must enable the new two-way taper profile");
    button("Cancel");
    CreateRoads.LOGGER.info(
        "Paint stabilization regressions passed: shoulder scope, gallery validation,"
            + " start-only two-way taper");
  }

  static void requestTransition() {
    var mc = Minecraft.getInstance();
    var p = mc.player;
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
    mc.getSingleplayerServer()
        .execute(
            () ->
                mc.getSingleplayerServer()
                    .getPlayerList()
                    .getPlayers()
                    .getFirst()
                    .setItemInHand(
                        InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get())));
    var settings = RoadSettings.defaults().withProfile(0, 3, 48).withTransitionSide(1);
    var r =
        new RoadSpline(
            UUID.randomUUID(),
            p.getUUID(),
            0,
            List.of(
                new RoadControlPoint(new V3(24.5, -60, -39.5), 0),
                new RoadControlPoint(new V3(24.5, -55, 40.5), 0)),
            settings,
            List.of());
    transitionId = r.id();
    AnchorController.original = null;
    AnchorController.draft = r;
    AnchorController.links = List.of();
    mc.setScreen(new HammerScreen(r));
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post e) {
    if (!Boolean.getBoolean("create_roads.qa.pavement") || done) return;
    var mc = Minecraft.getInstance();
    ticks++;
    try {
      Files.createDirectories(out());
      if (photo != null) return;
      if ((System.nanoTime() - began) / 1e9 > 600)
        throw new IllegalStateException("Timeout stage " + stage + " " + RoadController.status);
      if (mc.player != null) {
        mc.player.getAbilities().flying = true;
        mc.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
      }
      if (stage == 0
          && mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen
          && mc.getOverlay() == null) {
        mc.options.onboardingAccessibilityFinished();
        mc.options.save();
        mc.setScreen(new TitleScreen());
        return;
      }
      if (stage == 0 && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
        mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
        mc.options.renderDistance().set(8);
        mc.options.simulationDistance().set(4);
        mc.options.guiScale().set(2);
        mc.options.framerateLimit().set(30);
        mc.resizeDisplay();
        if (reopen) {
          worldId = Files.readString(out().resolve("world-id.txt")).trim();
          roadId = UUID.fromString(Files.readString(out().resolve("road-id.txt")).trim());
          transitionId =
              UUID.fromString(Files.readString(out().resolve("transition-id.txt")).trim());
          next(100);
          mc.createWorldOpenFlows().openWorld(worldId, () -> mc.setScreen(new TitleScreen()));
          return;
        }
        worldId = "Create-Roads-Pavement-QA-" + System.currentTimeMillis();
        next(1);
        mc.createWorldOpenFlows()
            .createFreshLevel(
                worldId,
                new LevelSettings(
                    "Create Roads — Paint and Transitions",
                    GameType.CREATIVE,
                    false,
                    Difficulty.PEACEFUL,
                    true,
                    new GameRules(),
                    WorldDataConfiguration.DEFAULT),
                new WorldOptions(713L, false, false),
                reg ->
                    reg.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT)
                        .value()
                        .createWorldDimensions(),
                mc.screen);
        return;
      }
      if (stage == 1 && mc.player != null && ticks > 50) {
        seed();
        view(20, -34, 28, new V3(.5, -60, 0));
        next(2);
        return;
      }
      if (stage == 2 && seeded && ClientRoads.ROADS.containsKey(roadId) && ready() && ticks > 40) {
        roller();
        next(3);
        return;
      }
      if (stage == 3 && ticks > 10) {
        editorRegressions();
        photo = null;
        open();
        photo = "01-lane-color-menu.png";
        next(4);
        return;
      }
      if (stage == 4 && ticks > 10) {
        var screen = (PaintWorkbenchScreen) mc.screen;
        screen.rangePreview(.2, .8);
        mc.screen.children().stream()
            .filter(w -> w instanceof Button && ((Button) w).getMessage().getString().isEmpty())
            .map(w -> (Button) w)
            .skip(14)
            .findFirst()
            .orElseThrow()
            .onPress();
        button("Stage selected color");
        photo = "02-lane-paint-preview.png";
        next(5);
        return;
      }
      if (stage == 5 && ticks > 30) {
        button("Apply");
        next(6);
        return;
      }
      if (stage == 6 && ready() && ticks > 20) {
        check(
            !ClientRoads.ROADS.get(roadId).paint().artwork().coats().isEmpty(),
            "Lane paint must commit");
        var s = open();
        s.selectTab(2);
        photo = "03-sticker-gallery.png";
        next(7);
        return;
      }
      if (stage == 7 && ticks > 20) {
        button("STRAIGHT RIGHT");
        photo = "04-arrow-preview.png";
        next(8);
        return;
      }
      if (stage == 8 && ticks > 30) {
        button("Apply");
        next(9);
        return;
      }
      if (stage == 9 && ready() && ticks > 20) {
        check(
            ClientRoads.ROADS.get(roadId).paint().artwork().decals().size() == 1,
            "Arrow must commit");
        var s = open();
        s.selectTab(2);
        button("Gallery page");
        button("TEXT");
        for (int i = 0; i < 8; i++) mc.screen.mouseScrolled(600, 200, 0, -1);
        next(90);
        return;
      }
      if (stage == 90 && ticks > 15) {
        field("Text input", "止まれ");
        field("Position (blocks)", "28");
        photo = "10-japanese-text-editor.png";
        next(91);
        return;
      }
      if (stage == 91 && ticks > 30) {
        button("Apply");
        next(92);
        return;
      }
      if (stage == 92 && ready() && ticks > 20) {
        check(
            ClientRoads.ROADS.get(roadId).paint().artwork().decals().size() == 2,
            "Japanese text must commit");
        var s = open();
        s.selectTab(1);
        button("○ Left edge");
        button("Pattern");
        photo = "11-independent-line-editor.png";
        next(93);
        return;
      }
      if (stage == 93 && ticks > 30) {
        button("Apply");
        next(94);
        return;
      }
      if (stage == 94 && ready() && ticks > 20) {
        check(
            ClientRoads.ROADS.get(roadId).paint().boundary(-1, road.settings()).pattern()
                == RoadPaint.Pattern.DASHED,
            "Independent left edge must commit");
        var s = open();
        s.selectTab(4);
        button("Copy selected lane style");
        button("Save current lane style");
        next(95);
        return;
      }
      if (stage == 95
          && ticks > 20
          && ((PaintWorkbenchScreen) mc.screen).notice.contains("Preset saved")) {
        button("Load named preset");
        next(96);
        return;
      }
      if (stage == 96 && ticks > 30) {
        photo = "12-paint-presets.png";
        button("Cancel");
        check(
            ClientRoads.ROADS.get(roadId).equals(road),
            "Loading a preset must not apply until confirmed");
        var s = open();
        s.selectTab(3);
        button("New crosswalk");
        field("Position (blocks)", "60");
        next(97);
        return;
      }
      if (stage == 97 && ticks > 30) {
        photo = "05-crosswalk-editor.png";
        next(10);
        return;
      }
      if (stage == 10 && ticks > 30) {
        button("Apply");
        next(11);
        return;
      }
      if (stage == 11 && ready() && ticks > 20) {
        check(
            ClientRoads.ROADS.get(roadId).paint().artwork().crossings().size() == 1,
            "Crosswalk must commit");
        var before = ClientRoads.ROADS.get(roadId);
        open();
        button("Lane Colors");
        mc.screen.mouseScrolled(600, 200, 0, -3);
        button("Reset selected lane paint");
        button("Cancel");
        check(
            ClientRoads.ROADS.get(roadId).equals(before),
            "Cancel must not edit authoritative paint");
        open();
        button("Undo");
        check(mc.screen == null, "Roller Undo closes its stale preview");
        next(12);
        return;
      }
      if (stage == 12 && ready() && ticks > 20) {
        check(
            ClientRoads.ROADS.get(roadId).paint().artwork().crossings().isEmpty(),
            "Undo removes crossing only");
        FourTools.history("REDO");
        next(13);
        return;
      }
      if (stage == 13 && ready() && ticks > 20) {
        check(
            ClientRoads.ROADS.get(roadId).paint().artwork().crossings().size() == 1,
            "Redo restores crossing");
        requestTransition();
        photo = "06-hammer-transition-preview.png";
        next(14);
        return;
      }
      if (stage == 14 && ticks > 20) {
        button("Transition");
        photo = "07-hammer-transition-menu.png";
        next(15);
        return;
      }
      if (stage == 15 && ticks > 30) {
        button("Apply");
        next(16);
        return;
      }
      if (stage == 16 && ticks > 15) {
        if (mc.screen instanceof VegetationConfirmScreen) button("Build Without Clearing");
        next(17);
        return;
      }
      if (stage == 17 && ready() && ticks > 30 && gpuReady()) {
        check(ClientRoads.ROADS.containsKey(transitionId), "Hammer transition must commit");
        check(
            ClientRoads.ROADS.get(transitionId).settings().flow() == 0,
            "Two-way Hammer transition may not silently become one-way");
        mc.options.hideGui = true;
        view(70.5, -35, -3, new V3(70.5, -60, 0));
        next(22);
        return;
      }
      if (stage == 22 && ticks > 40 && ready()) {
        photo = "14-forward-arrow-family.png";
        next(23);
        return;
      }
      if (stage == 23 && ticks > 30) {
        view(120.5, -35, 3, new V3(120.5, -60, 0));
        next(24);
        return;
      }
      if (stage == 24 && ticks > 40 && ready()) {
        photo = "15-reverse-arrow-family.png";
        next(25);
        return;
      }
      if (stage == 25 && ticks > 30) {
        view(48, -20, 50, new V3(10, -60, 0));
        photo = "08-painted-road-and-transition.png";
        next(18);
        return;
      }
      if (stage == 18 && ticks > 45) {
        mc.getSingleplayerServer()
            .execute(() -> mc.getSingleplayerServer().overworld().setDayTime(18000));
        next(20);
        return;
      }
      if (stage == 20 && ticks > 60 && ready() && gpuReady()) {
        photo = "13-painted-road-night.png";
        next(21);
        return;
      }
      if (stage == 21 && ticks > 30) {
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  try {
                    mc.getSingleplayerServer().overworld().setDayTime(6000);
                    Files.writeString(out().resolve("world-id.txt"), worldId);
                    Files.writeString(out().resolve("road-id.txt"), roadId.toString());
                    Files.writeString(out().resolve("transition-id.txt"), transitionId.toString());
                    mc.getSingleplayerServer().saveEverything(false, true, true);
                    saved = true;
                  } catch (Exception x) {
                    throw new RuntimeException(x);
                  }
                });
        next(19);
        return;
      }
      if (stage == 19 && saved && ticks > 30) {
        Files.writeString(
            out().resolve("pavement.status"),
            "PASSED: actual Paint Roller screens and queued lane paint, arrow, Japanese"
                + " EditBox text, independent line, crossing, Cancel, Undo/Redo; Hammer"
                + " transition Apply; world saved. Base road seeded directly for this"
                + " focused test.\n");
        done = true;
        mc.stop();
        return;
      }
      if (stage == 100
          && mc.player != null
          && ticks > 50
          && ready()
          && ClientRoads.ROADS.containsKey(roadId)) {
        var r = ClientRoads.ROADS.get(roadId);
        check(
            r.paint().artwork().coats().size() == 1
                && r.paint().artwork().decals().size() == 2
                && r.paint().artwork().crossings().size() == 1,
            "All new paint must survive reopen");
        check(
            ClientRoads.ROADS.get(transitionId).settings().transitionSide() == 1,
            "Transition side must persist");
        check(
            ClientRoads.ROADS.get(transitionId).settings().flow() == 0,
            "Two-way transition must survive reopening");
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                  p.teleportTo(p.server.getLevel(Level.NETHER), 0, 80, 0, 0, 0);
                });
        next(104);
        return;
      }
      if (stage == 104 && ticks > 40 && mc.level.dimension().equals(Level.NETHER) && ready()) {
        check(ClientRoads.ROADS.isEmpty(), "Overworld paint may not leak across dimensions");
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                  p.teleportTo(p.server.overworld(), 48, -20, 50, 0, 0);
                });
        next(105);
        return;
      }
      if (stage == 105
          && ticks > 40
          && mc.level.dimension().equals(Level.OVERWORLD)
          && ready()
          && ClientRoads.ROADS.containsKey(roadId)) {
        check(
            ClientRoads.ROADS.get(roadId).paint().artwork().decals().size() == 2,
            "Paint resynchronizes on dimension return");
        mc.options.hideGui = true;
        view(48, -20, 50, new V3(10, -60, 0));
        next(103);
        return;
      }
      if (stage == 103 && ticks > 40 && ready() && gpuReady()) {
        photo = "09-reopened-paint-world.png";
        next(101);
        return;
      }
      if (stage == 101 && ticks > 50) {
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  mc.getSingleplayerServer().saveEverything(false, true, true);
                  saved = true;
                });
        next(102);
        return;
      }
      if (stage == 102 && saved && ticks > 30) {
        Files.writeString(
            out().resolve("reopen.status"),
            "PASSED: native saved world reopened; lane coats, new arrow, crosswalk+stop"
                + " line and transition side retained.\n");
        done = true;
        mc.stop();
      }
    } catch (Throwable x) {
      try {
        Files.writeString(
            out().resolve(reopen ? "reopen.status" : "pavement.status"),
            "FAILED stage " + stage + ": " + x + "\n");
      } catch (Exception ignored) {
      }
      CreateRoads.LOGGER.error("Pavement QA failed", x);
      done = true;
      mc.stop();
    }
  }

  @SubscribeEvent
  public static void capture(RenderFrameEvent.Post e) {
    if (photo == null || !Boolean.getBoolean("create_roads.qa.pavement")) return;
    if (++photoFrames < 8) return;
    photoFrames = 0;
    try (var image = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
      image.writeToFile(out().resolve(photo));
      photo = null;
    } catch (Exception x) {
      throw new RuntimeException(x);
    }
  }
}
