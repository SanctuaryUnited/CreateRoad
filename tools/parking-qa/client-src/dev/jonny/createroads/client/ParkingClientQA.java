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
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/**
 * Native widgets/controllers + actual integrated server, opt-in and excluded from production JAR.
 */
@EventBusSubscriber(modid = "create_roads", value = Dist.CLIENT)
public final class ParkingClientQA {
  static int stage, ticks, frames;
  static boolean done, reopen = Boolean.getBoolean("create_roads.qa.parking.reopen");
  static volatile boolean seeded;
  static UUID id;
  static String photo;
  static String world;
  static long began = System.nanoTime();
  static final BlockPos A = new BlockPos(0, -60, -20), B = new BlockPos(0, -60, 20);

  static Path out() {
    return Path.of(System.getProperty("create_roads.qa.parking.output"));
  }

  static void check(boolean b, String text) {
    if (!b) throw new IllegalStateException(text);
  }

  static void next(int s) {
    stage = s;
    ticks = 0;
    CreateRoads.LOGGER.info("Parking native stage {}", s);
  }

  static void button(String s) {
    PavementClientQA.button(s);
  }

  static boolean ready() {
    return !RoadController.pending && !ClientRoads.rebuilding() && !RoadRenderer.updating();
  }

  static void aim(BlockPos pos) {
    var mc = Minecraft.getInstance();
    mc.hitResult = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    AnchorController.use();
  }

  static void seed() {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () -> {
              var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
              p.setGameMode(GameType.CREATIVE);
              p.setPos(0, -45, 0);
              p.getAbilities().flying = true;
              p.onUpdateAbilities();
              p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
              p.serverLevel().setDayTime(6000);
              p.serverLevel().getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, p.server);
              for (var pos : List.of(A, B)) {
                p.serverLevel()
                    .setBlockAndUpdate(pos, CreateRoads.PARKING_ANCHOR.get().defaultBlockState());
                ((RoadAnchorBlockEntity) p.serverLevel().getBlockEntity(pos))
                    .placed(p.getUUID(), 0);
              }
              seeded = true;
            });
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post e) {
    if (!Boolean.getBoolean("create_roads.qa.parking") || done) return;
    var mc = Minecraft.getInstance();
    ticks++;
    try {
      Files.createDirectories(out());
      if (photo != null) return;
      if ((System.nanoTime() - began) / 1e9 > 900)
        throw new IllegalStateException("Timeout stage " + stage);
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
        mc.options.guiScale().set(3);
        mc.options.renderDistance().set(6);
        mc.options.framerateLimit().set(30);
        mc.resizeDisplay();
        if (reopen) {
          world = Files.readString(out().resolve("world.txt")).trim();
          id = UUID.fromString(Files.readString(out().resolve("lot.txt")).trim());
          next(100);
          mc.createWorldOpenFlows().openWorld(world, () -> mc.setScreen(new TitleScreen()));
          return;
        }
        world = "Parking-QA-" + System.currentTimeMillis();
        Files.writeString(out().resolve("world.txt"), world);
        next(1);
        mc.createWorldOpenFlows()
            .createFreshLevel(
                world,
                new LevelSettings(
                    "Parking QA",
                    GameType.CREATIVE,
                    false,
                    Difficulty.PEACEFUL,
                    true,
                    new GameRules(),
                    WorldDataConfiguration.DEFAULT),
                new WorldOptions(413L, false, false),
                reg ->
                    reg.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT)
                        .value()
                        .createWorldDimensions(),
                mc.screen);
        return;
      }
      if (stage == 1 && mc.player != null && ticks > 40) {
        seed();
        next(2);
        return;
      }
      if (stage == 2
          && seeded
          && mc.level.getBlockEntity(A) instanceof RoadAnchorBlockEntity
          && mc.level.getBlockEntity(B) instanceof RoadAnchorBlockEntity
          && ticks > 40) {
        mc.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
        PavementClientQA.view(25, -28, -35, new V3(-8.5, -60, 0));
        aim(A);
        check(ParkingController.firstPos != null, "Frontage A selected");
        next(3);
        return;
      }
      if (stage == 3 && ticks > 10) {
        aim(B);
        check(mc.screen instanceof ParkingScreen, "Frontage B must open parking review");
        var s = (ParkingScreen) mc.screen;
        id = s.draft().aisle().id();
        Files.writeString(out().resolve("lot.txt"), id.toString());
        check(ClientRoads.ROADS.isEmpty(), "Preview must not build roads");
        photo = "01-parking-preview.png";
        next(4);
        return;
      }
      if (stage == 4 && ticks > 30) {
        button("Apply");
        check(
            mc.screen instanceof VegetationConfirmScreen, "Parking uses grass/flower confirmation");
        next(5);
        return;
      }
      if (stage == 5 && ticks > 40) {
        button("Build Without Clearing");
        next(6);
        return;
      }
      if (stage == 6 && ticks > 40 && ready() && ClientRoads.ROADS.containsKey(id)) {
        check(
            ClientRoads.MODULES.values().stream()
                .anyMatch(m -> m.type().equals("parking") && m.roads().contains(id)),
            "Parking module synchronized");
        mc.options.hideGui = true;
        photo = "02-parking-built.png";
        next(7);
        return;
      }
      if (stage == 7 && ticks > 30) {
        mc.options.hideGui = false;
        PavementClientQA.roller();
        var r = ClientRoads.ROADS.get(id);
        var s = new PaintWorkbenchScreen(r, 0, .5, -1.75);
        mc.setScreen(s);
        s.selectTab(2);
        PavementClientQA.field("Search stickers", "NUMBER");
        button("Search");
        button("NUMBER");
        button("Text layout:");
        // Scroll to text field after earlier controls. All text is entered through Minecraft's
        // EditBox.
        for (int tries = 0;
            tries < 30
                && mc.screen.children().stream()
                    .noneMatch(
                        w ->
                            w instanceof net.minecraft.client.gui.components.EditBox f
                                && f.getMessage().getString().equals("Text input"));
            tries++) mc.screen.mouseScrolled(600, 200, 0, -1);
        PavementClientQA.field("Text input", "2026");
        check(s.stagedPaint().artwork().decals().getFirst().vertical(), "Vertical layout stages");
        check(
            s.stagedPaint().artwork().decals().getFirst().text().equals("2026"),
            "Full number entered");
        button("Apply");
        next(8);
        return;
      }
      if (stage == 8 && ticks > 40 && ready()) {
        check(
            ClientRoads.ROADS.get(id).paint().artwork().decals().getFirst().vertical(),
            "Vertical numbers committed and synchronized");
        PavementClientQA.view(5, -35, -12, new V3(-8.5, -60, 0));
        mc.options.hideGui = true;
        photo = "03-vertical-numbers.png";
        next(9);
        return;
      }
      if (stage == 9 && ticks > 30) {
        mc.options.hideGui = false;
        var r = ClientRoads.ROADS.get(id);
        var s = new PaintWorkbenchScreen(r, 0, .5, -1.75);
        mc.setScreen(s);
        s.selectTab(2);
        button("Place / move on road");
        check(PavementRoller.placing(), "Placement resumes outside menu");
        var path = new RoadPath(r);
        var sample = path.at(path.length * .7);
        PavementClientQA.view(
            1, -48, 2, RoadMeshBuilder.edge(sample, path.laneOffset(0, sample), 0));
        next(10);
        return;
      }
      if (stage == 10 && ticks > 40) {
        check(
            PavementRoller.hover != null && PavementRoller.hover.lane() == 0,
            "Native ray picks selected lane");
        var s = PavementRoller.placementScreen;
        check(s.station != .5, "Hover moves ghost along lane");
        photo = "04-sticker-ghost.png";
        next(11);
        return;
      }
      if (stage == 11 && ticks > 30) {
        var s = PavementRoller.placementScreen;
        PavementRoller.placementScreen = null;
        mc.setScreen(s);
        button("Cancel");
        check(
            Math.abs(ClientRoads.ROADS.get(id).paint().artwork().decals().getFirst().station() - .5)
                < 1e-6,
            "Cancel ghost keeps original paint");
        // Inspect real server persistence and dimension-scoped client snapshots.
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                  var n = RoadNetwork.get(p.serverLevel());
                  var loaded =
                      RoadNetwork.load(
                          n.save(new CompoundTag(), p.registryAccess()), p.registryAccess());
                  check(
                      loaded.road(id).paint().artwork().decals().getFirst().vertical(),
                      "Native serialized vertical text");
                  check(
                      loaded.modules().stream().anyMatch(m -> m.type().equals("parking")),
                      "Native serialized parking");
                  mc.execute(() -> next(12));
                });
        next(99);
        return;
      }
      if (stage == 12 && ticks > 20) {
        mc.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
        mc.getSingleplayerServer()
            .execute(
                () ->
                    mc.getSingleplayerServer()
                        .getPlayerList()
                        .getPlayers()
                        .getFirst()
                        .setItemInHand(
                            InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get())));
        aim(A);
        check(mc.screen instanceof ParkingScreen, "Existing frontage reopens lot editor");
        button("Space width:");
        button("Apply");
        next(13);
        return;
      }
      if (stage == 13 && ticks > 30) {
        button("Build Without Clearing");
        next(14);
        return;
      }
      if (stage == 14 && ticks > 40 && ready()) {
        check(
            ClientRoads.MODULES.values().stream()
                .anyMatch(m -> m.type().equals("parking") && m.value("spaceWidth", 0) == 3),
            "Existing space width updates");
        check(
            ClientRoads.ROADS.get(id).paint().artwork().decals().getFirst().vertical(),
            "Lot editing preserves paint");
        FourTools.history("UNDO");
        next(15);
        return;
      }
      if (stage == 15 && ticks > 40 && ready()) {
        check(
            ClientRoads.MODULES.values().stream()
                .anyMatch(m -> m.type().equals("parking") && m.value("spaceWidth", 0) == 2.5),
            "Hammer undo restores parking layout");
        mc.getSingleplayerServer()
            .execute(() -> mc.getSingleplayerServer().saveEverything(false, true, true));
        next(16);
        return;
      }
      if (stage == 16 && ticks > 30) {
        Files.writeString(
            out().resolve("parking.status"),
            "PASSED: native frontage A/B, lot preview/confirmation/build/sync, vertical number"
                + " menu/apply, lane-locked hover ghost/cancel, server serialization, existing lot"
                + " editing and undo.\n");
        done = true;
        mc.stop();
      }
      if (stage == 100
          && mc.player != null
          && ticks > 50
          && ready()
          && ClientRoads.ROADS.containsKey(id)) {
        check(
            ClientRoads.ROADS.get(id).paint().artwork().decals().getFirst().vertical(),
            "Vertical paint survives real world reopen");
        check(
            ClientRoads.MODULES.values().stream().anyMatch(m -> m.type().equals("parking")),
            "Parking survives real world reopen");
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                  p.teleportTo(p.server.getLevel(Level.NETHER), 0, 80, 0, 0, 0);
                });
        next(101);
        return;
      }
      if (stage == 101
          && ticks > 40
          && mc.level != null
          && mc.level.dimension().equals(Level.NETHER)
          && ready()) {
        check(
            ClientRoads.ROADS.isEmpty() && ClientRoads.MODULES.isEmpty(),
            "Parking must not leak into Nether");
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                  p.teleportTo(p.server.overworld(), 5, -35, -12, 0, 0);
                });
        next(102);
        return;
      }
      if (stage == 102
          && ticks > 40
          && mc.level != null
          && mc.level.dimension().equals(Level.OVERWORLD)
          && ready()
          && ClientRoads.ROADS.containsKey(id)) {
        check(
            ClientRoads.MODULES.values().stream().anyMatch(m -> m.type().equals("parking")),
            "Parking resynchronizes on return");
        check(
            ClientRoads.ROADS.get(id).paint().artwork().decals().getFirst().text().equals("2026"),
            "Text resynchronizes on return");
        next(103);
        return;
      }
      if (stage == 103 && ticks > 300) {
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  mc.getSingleplayerServer().saveEverything(false, true, true);
                  mc.execute(() -> next(104));
                });
        next(199);
        return;
      }
      if (stage == 104 && ticks > 40) {
        Files.writeString(
            out().resolve("parking-reopen.status"),
            "PASSED: actual saved-world reopen, parking and vertical number persistence, Nether"
                + " isolation and Overworld resync.\n");
        var watchdog =
            new Thread(
                () -> {
                  try {
                    Thread.sleep(30000);
                    var dump = new StringBuilder();
                    Thread.getAllStackTraces()
                        .forEach(
                            (thread, stack) -> {
                              dump.append(thread.getName()).append("\n");
                              for (var frame : stack) dump.append("  ").append(frame).append("\n");
                            });
                    Files.writeString(out().resolve("shutdown-threads.txt"), dump.toString());
                    Thread.sleep(30000);
                    Runtime.getRuntime().halt(2);
                  } catch (Exception ignored) {
                  }
                },
                "Parking-QA-shutdown-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
        done = true;
        mc.stop();
      }
    } catch (Throwable x) {
      try {
        Files.writeString(
            out().resolve(reopen ? "parking-reopen.status" : "parking.status"),
            "FAILED stage " + stage + ": " + x + "\n");
      } catch (Exception ignored) {
      }
      CreateRoads.LOGGER.error("Parking QA failed", x);
      done = true;
      mc.stop();
    }
  }

  @SubscribeEvent
  public static void capture(RenderFrameEvent.Post e) {
    if (photo == null || !Boolean.getBoolean("create_roads.qa.parking")) return;
    if (++frames < 12) return;
    frames = 0;
    try (var image = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
      image.writeToFile(out().resolve(photo));
      photo = null;
    } catch (Exception x) {
      throw new RuntimeException(x);
    }
  }
}
