package dev.jonny.createroads.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.*;
import dev.jonny.createroads.paint.*;
import dev.jonny.createroads.road.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Opt-in native regression for the reported 1920x1080, GUI scale 4 gallery. Not shipped. */
@EventBusSubscriber(modid = "create_roads", value = Dist.CLIENT)
public final class GalleryClientQA {
  static int stage, ticks, frames;
  static boolean done;
  static volatile boolean seeded;
  static UUID id;
  static String photo;
  static long start = System.nanoTime();

  static Path out() {
    return Path.of(System.getProperty("create_roads.qa.gallery.output"));
  }

  static void check(boolean b, String message) {
    if (!b) throw new IllegalStateException(message);
  }

  static void next(int n) {
    stage = n;
    ticks = 0;
    CreateRoads.LOGGER.info("Gallery QA stage {}", n);
  }

  static void button(String name) {
    PavementClientQA.button(name);
  }

  static boolean ready() {
    return !RoadController.pending && !ClientRoads.rebuilding() && !RoadRenderer.updating();
  }

  static List<Button> tiles() {
    return Minecraft.getInstance().screen.children().stream()
        .filter(w -> w instanceof Button && w.getClass().getSimpleName().equals("SymbolTile"))
        .map(w -> (Button) w)
        .toList();
  }

  static PaintWorkbenchScreen open() {
    var mc = Minecraft.getInstance();
    var s = new PaintWorkbenchScreen(ClientRoads.ROADS.get(id), 1, .5, 0);
    mc.setScreen(s);
    s.selectTab(2);
    return s;
  }

  static void reachable(int pages, int expected) {
    var seen = new HashSet<String>();
    for (int p = 0; p < pages; p++) {
      check(!tiles().isEmpty(), "Every page must show selectable cards");
      for (var b : tiles()) {
        check(
            b.getY() >= 42 && b.getY() + b.getHeight() < Minecraft.getInstance().screen.height - 84,
            "Card may not overlap footer");
        seen.add(b.getMessage().getString());
      }
      button("Gallery page");
    }
    check(seen.size() == expected, "All stickers must be reachable, found " + seen);
  }

  static void seed() {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () -> {
              var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
              p.setGameMode(GameType.CREATIVE);
              p.setItemInHand(
                  InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
              var r =
                  new RoadSpline(
                      UUID.randomUUID(),
                      p.getUUID(),
                      1,
                      List.of(
                          new RoadControlPoint(new V3(.5, -60, -30.5), 0),
                          new RoadControlPoint(new V3(.5, -60, 30.5), 0)),
                      new RoadSettings(
                          3, 3.5, 1, RoadSettings.Surface.ASPHALT, true, true, 1, 15, 1, 0, 50),
                      List.of());
              id = r.id();
              var n = RoadNetwork.get(p.serverLevel());
              n.put(r);
              n.refreshGeometry();
              RoadServer.snapshot(p);
              seeded = true;
            });
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post e) {
    if (!Boolean.getBoolean("create_roads.qa.gallery") || done) return;
    var mc = Minecraft.getInstance();
    ticks++;
    try {
      Files.createDirectories(out());
      if (photo != null) return;
      if ((System.nanoTime() - start) / 1e9 > 900)
        throw new IllegalStateException("Timeout at " + stage);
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
        mc.options.guiScale().set(4);
        mc.options.renderDistance().set(6);
        mc.options.framerateLimit().set(30);
        mc.resizeDisplay();
        check(mc.getWindow().getGuiScaledHeight() == 270, "Match supplied 1080p/scale4 screenshot");
        next(1);
        mc.createWorldOpenFlows()
            .createFreshLevel(
                "Gallery-QA-" + System.currentTimeMillis(),
                new LevelSettings(
                    "Gallery scale QA",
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
      if (stage == 2 && seeded && ClientRoads.ROADS.containsKey(id) && ready() && ticks > 30) {
        mc.player.setItemInHand(
            InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.PAINT_BRUSH.get()));
        PavementClientQA.view(20, -34, 28, new V3(.5, -60, 0));
        open();
        check(tiles().size() == 3, "Initial scale4 gallery must show three cards");
        photo = "01-gallery-scale4.png";
        next(3);
        return;
      }
      if (stage == 3 && ticks > 30) {
        reachable(6, 16);
        button("Category:");
        reachable(3, 8);
        PavementClientQA.field("Search stickers", "zzzz");
        button("Search");
        check(tiles().isEmpty(), "No false search matches");
        button("Clear search");
        check(!tiles().isEmpty(), "Clear search restores cards");
        PavementClientQA.field("Search stickers", "RIGHT");
        button("Search");
        check(
            tiles().stream().allMatch(b -> b.getMessage().getString().contains("RIGHT")),
            "Search filters cards");
        var before = ClientRoads.ROADS.get(id);
        button("RIGHT");
        check(
            ((PaintWorkbenchScreen) mc.screen).stagedPaint().artwork().decals().size() == 1,
            "Card stages actual sticker");
        check(ClientRoads.ROADS.get(id).equals(before), "Preview cannot mutate road");
        button("Apply");
        next(4);
        return;
      }
      if (stage == 4 && ticks > 30 && ready()) {
        var art = ClientRoads.ROADS.get(id).paint().artwork();
        check(
            art.decals().size() == 1
                && art.decals().getFirst().symbol() == RoadArtwork.Symbol.RIGHT,
            "Selected sticker must commit");
        FourTools.history("UNDO");
        next(5);
        return;
      }
      if (stage == 5 && ticks > 30 && ready()) {
        check(
            ClientRoads.ROADS.get(id).paint().artwork().decals().isEmpty(),
            "Undo removes placed sticker");
        open();
        button("LEFT");
        button("Cancel");
        check(
            ClientRoads.ROADS.get(id).paint().artwork().decals().isEmpty(),
            "Cancel keeps authoritative road unchanged");
        mc.options.guiScale().set(3);
        mc.resizeDisplay();
        open();
        check(tiles().size() == 6, "Scale3 keeps six cards");
        reachable(3, 16);
        photo = "02-gallery-scale3.png";
        next(6);
        return;
      }
      if (stage == 6 && ticks > 30) {
        mc.options.guiScale().set(4);
        mc.resizeDisplay();
        open();
        button("Gallery page");
        check(tiles().size() == 3, "Scale4 page survives resizing");
        photo = "03-gallery-scale4-next-page.png";
        next(7);
        return;
      }
      if (stage == 7 && ticks > 30) {
        button("Cancel");
        Files.writeString(
            out().resolve("gallery.status"),
            "PASSED: native scale4 initial gallery, all 16 stickers, categories, search/clear,"
                + " select/preview/apply/undo/cancel, scale3/4 resize.\n");
        done = true;
        mc.stop();
      }
    } catch (Throwable x) {
      try {
        Files.writeString(
            out().resolve("gallery.status"), "FAILED stage " + stage + ": " + x + "\n");
      } catch (Exception ignored) {
      }
      CreateRoads.LOGGER.error("Gallery QA failed", x);
      done = true;
      mc.stop();
    }
  }

  @SubscribeEvent
  public static void capture(RenderFrameEvent.Post e) {
    if (photo == null || !Boolean.getBoolean("create_roads.qa.gallery")) return;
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
