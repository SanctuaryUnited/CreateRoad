package dev.jonny.createroads.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.network.*;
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
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Real native menus/controllers and synchronized server edits. Opt-in, never distributed. */
@EventBusSubscriber(modid = "create_roads", value = Dist.CLIENT)
public final class PhaseOneClientQA {
  static int stage, ticks, jobIndex, photoFrames;
  static long began = System.nanoTime(), orbitBegan;
  static boolean done, reopen = Boolean.getBoolean("create_roads.qa.reopen");
  static boolean focus = Boolean.getBoolean("create_roads.qa.focus");
  static volatile boolean saved;
  static String photo, worldId;
  static UUID pendingRoad;
  static int beforeCount;
  static final List<RoadSpline> fix2Roads = new ArrayList<>();
  static final List<RoadJunction> fix2Nodes = new ArrayList<>();
  static volatile boolean fix2Seeded, fix2Removed;
  static final List<UUID> created = new ArrayList<>();
  static final List<Job> jobs = new ArrayList<>();
  static final Map<BlockPos, Double> parents = new LinkedHashMap<>();
  static final BlockPos A = new BlockPos(220, -60, 0),
      B = new BlockPos(220, -60, 40),
      C = new BlockPos(184, -60, 0),
      D = new BlockPos(256, -60, 0),
      E = new BlockPos(220, -60, 80),
      F = new BlockPos(256, -60, 40),
      G = new BlockPos(280, -60, 40);

  record End(BlockPos parent, int road, int lane, double t) {
    static End parent(BlockPos p) {
      return new End(p, -1, -1, 0);
    }

    static End child(int r, int lane, double t) {
      return new End(null, r, lane, t);
    }

    V3 point() {
      if (parent != null)
        return new V3(parent.getX() + .5, parent.getY() + .28, parent.getZ() + .5);
      var r = ClientRoads.ROADS.get(created.get(road));
      return RoadConnections.lanePoint(r, lane, 0, t).add(0, .28, 0);
    }
  }

  record Job(String name, End a, End b, RoadSettings settings, String picture) {}

  static Path out() {
    return Path.of(System.getProperty("create_roads.qa.output"));
  }

  static void next(int value) {
    stage = value;
    ticks = 0;
    CreateRoads.LOGGER.info("Phase 1 native stage {} job {}", value, jobIndex);
  }

  static void check(boolean value, String message) {
    if (!value) throw new IllegalStateException(message);
  }

  static void button(String prefix) {
    var mc = Minecraft.getInstance();
    var button =
        mc.screen.children().stream()
            .filter(w -> w instanceof Button)
            .map(w -> (Button) w)
            .filter(w -> w.active && w.getMessage().getString().startsWith(prefix))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Missing active button: " + prefix));
    button.onPress();
  }

  static RoadSettings settings(int lanes) {
    return new RoadSettings(
        lanes,
        3.5,
        1,
        RoadSettings.Surface.ASPHALT,
        true,
        true,
        1,
        15,
        1,
        0,
        lanes == 1 ? 50 : 90,
        new RoadMarkings(false, false, false),
        RoadSettings.TrafficSide.RIGHT,
        lanes == 1 ? 1 : 0,
        lanes,
        32,
        -1);
  }

  static void setupJobs() {
    parents.put(A, 0d);
    parents.put(B, 0d);
    parents.put(C, 90d);
    parents.put(D, 270d);
    parents.put(E, 0d);
    parents.put(F, 270d);
    parents.put(G, 0d);
    for (int i = 0; i < 5; i++)
      parents.put(new BlockPos(218 + i * 2, -60, -12), new double[] {0, 90, 180, 270, 17}[i]);
    jobs.add(
        new Job(
            "A to B", End.parent(A), End.parent(B), settings(2), "02-parent-parent-preview.png"));
    jobs.add(new Job("A to C", End.parent(A), End.parent(C), settings(2), null));
    jobs.add(
        new Job(
            "A to D", End.parent(A), End.parent(D), settings(2), "03-reusable-parent-branch.png"));
    jobs.add(
        new Job(
            "B to E continuation",
            End.parent(B),
            End.parent(E),
            settings(2),
            "04-continuation-preview.png"));
    jobs.add(new Job("B to F branch", End.parent(B), End.parent(F), settings(2), null));
    var lower =
        List.of(
            new BlockPos(-120, -60, 0),
            new BlockPos(-40, -60, 0),
            new BlockPos(40, -60, 0),
            new BlockPos(120, -60, 0));
    var upper =
        List.of(
            new BlockPos(0, -60, -120),
            new BlockPos(0, -50, -40),
            new BlockPos(0, -50, 40),
            new BlockPos(0, -60, 120));
    lower.forEach(p -> parents.put(p, 270d));
    upper.forEach(p -> parents.put(p, 0d));
    for (int i = 0; i < 3; i++)
      jobs.add(
          new Job(
              "Lower highway " + i,
              End.parent(lower.get(i)),
              End.parent(lower.get(i + 1)),
              settings(4),
              null));
    for (int i = 0; i < 3; i++)
      jobs.add(
          new Job(
              "Upper highway " + i,
              End.parent(upper.get(i)),
              End.parent(upper.get(i + 1)),
              settings(4),
              null));
    var nw = new BlockPos(-20, -55, -60);
    var ne = new BlockPos(60, -55, -60);
    var se = new BlockPos(20, -55, 60);
    var sw = new BlockPos(-60, -55, 60);
    parents.put(nw, 270d);
    parents.put(ne, 0d);
    parents.put(se, 90d);
    parents.put(sw, 180d);
    jobs.add(
        new Job(
            "NW exit: Child to Parent",
            End.child(5, 0, 1),
            End.parent(nw),
            settings(1),
            "06-child-parent-preview.png"));
    jobs.add(
        new Job(
            "NW entry: Parent to Child",
            End.parent(nw),
            End.child(8, 0, 1),
            settings(1),
            "07-parent-child-preview.png"));
    jobs.add(new Job("NE exit", End.child(8, 3, 1), End.parent(ne), settings(1), null));
    jobs.add(new Job("NE entry", End.parent(ne), End.child(7, 0, 0), settings(1), null));
    jobs.add(new Job("SE exit", End.child(7, 3, 0), End.parent(se), settings(1), null));
    jobs.add(new Job("SE entry", End.parent(se), End.child(10, 3, 0), settings(1), null));
    jobs.add(new Job("SW exit", End.child(10, 0, 0), End.parent(sw), settings(1), null));
    jobs.add(new Job("SW entry", End.parent(sw), End.child(5, 3, 1), settings(1), null));
  }

  static void tool(Item item) {
    var mc = Minecraft.getInstance();
    mc.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
    mc.getSingleplayerServer()
        .execute(
            () ->
                mc.getSingleplayerServer()
                    .getPlayerList()
                    .getPlayers()
                    .getFirst()
                    .setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item)));
  }

  static void view(double x, double y, double z, V3 at) {
    var mc = Minecraft.getInstance();
    var v = at.sub(new V3(x, y + mc.player.getEyeHeight(), z));
    float yaw = (float) Snapping.heading(new V3(0, 0, 0), v),
        pitch = (float) -Math.toDegrees(Math.atan2(v.y(), v.horizontal()));
    mc.player.getAbilities().flying = true;
    mc.player.setOnGround(false);
    mc.player.setDeltaMovement(Vec3.ZERO);
    mc.player.setPos(x, y, z);
    mc.player.xOld = x;
    mc.player.yOld = y;
    mc.player.zOld = z;
    mc.player.setYRot(yaw);
    mc.player.yRotO = yaw;
    mc.player.setXRot(pitch);
    mc.player.xRotO = pitch;
    mc.getSingleplayerServer()
        .execute(
            () -> {
              var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
              p.getAbilities().flying = true;
              p.onUpdateAbilities();
              p.setOnGround(false);
              p.setDeltaMovement(Vec3.ZERO);
              p.connection.teleport(x, y, z, yaw, pitch);
            });
  }

  static void aim(End end) {
    var mc = Minecraft.getInstance();
    var target = end.point();
    var eye = mc.player.getEyePosition();
    var delta = target.sub(new V3(eye.x, eye.y, eye.z));
    mc.player.setYRot((float) Snapping.heading(new V3(0, 0, 0), delta));
    mc.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y(), delta.horizontal())));
    mc.player.yRotO = mc.player.getYRot();
    mc.player.xRotO = mc.player.getXRot();
    var pos = new Vec3(target.x(), target.y(), target.z());
    mc.hitResult =
        end.parent != null
            ? new BlockHitResult(pos, Direction.UP, end.parent, false)
            : BlockHitResult.miss(pos, Direction.UP, BlockPos.containing(pos));
  }

  static void click(End end) {
    aim(end);
    // Do not inject a successful parent hit: exercise the Hammer's actual long-range ray.
    var at = end.point();
    Minecraft.getInstance().hitResult =
        BlockHitResult.miss(
            new Vec3(at.x(), at.y(), at.z()),
            Direction.UP,
            BlockPos.containing(at.x(), at.y(), at.z()));
    AnchorController.use();
  }

  static boolean ready() {
    return !RoadController.pending && !ClientRoads.rebuilding() && !RoadRenderer.updating();
  }

  static void persistSummary() throws Exception {
    var mc = Minecraft.getInstance();
    var tag = RoadNetwork.get(mc.getSingleplayerServer().overworld()).save(new CompoundTag(), null);
    Files.writeString(out().resolve("network.snbt"), tag.toString());
    Files.writeString(out().resolve("world-id.txt"), worldId);
    Files.writeString(
        out().resolve("world-path.txt"),
        mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString());
  }

  static RoadSpline fix2Road(V3 a, double ya, V3 b, double yb, int lanes) {
    return new RoadSpline(
        UUID.randomUUID(),
        UUID.randomUUID(),
        1,
        List.of(new RoadControlPoint(a, ya), new RoadControlPoint(b, yb)),
        settings(lanes),
        List.of());
  }

  static RoadJunction fix2Node(V3 at, RoadSpline a, double ta, RoadSpline b, double tb) {
    return new RoadJunction(
        UUID.randomUUID(),
        at,
        List.of(
            new RoadJunction.Attachment(a.id(), 0, ta), new RoadJunction.Attachment(b.id(), 0, tb)),
        "ANCHOR",
        Set.of(),
        "");
  }

  static boolean fix2GpuReady() throws ReflectiveOperationException {
    return fix2GpuReady(fix2Roads.subList(0, 3));
  }

  static boolean fix2GpuReady(List<RoadSpline> roads) throws ReflectiveOperationException {
    var field = RoadRenderer.class.getDeclaredField("CACHE");
    field.setAccessible(true);
    var cache = (Map<?, ?>) field.get(null);
    for (var road : roads) {
      if (!cache.containsKey(road.id())) return false;
      for (var patch : ClientRoads.GEOMETRY.forRoad(road.id()))
        if (!cache.containsKey(patch.id())) return false;
    }
    return true;
  }

  static void fix2View(double x, double y, double z, V3 target) {
    double offset = focus ? -400 : 0;
    view(x + offset, y, z + offset, target.add(offset, 0, offset));
  }

  static void seedFix2() {
    var mc = Minecraft.getInstance();
    double offset = focus ? -400 : 0;
    var lower =
        fix2Road(
            new V3(336.5 + offset, -60, 400.5 + offset),
            270,
            new V3(464.5 + offset, -60, 400.5 + offset),
            270,
            2);
    var upper =
        fix2Road(
            new V3(400.5 + offset, -52, 336.5 + offset),
            0,
            new V3(400.5 + offset, -52, 464.5 + offset),
            0,
            2);
    var ramp = fix2Road(lower.at(0, .375), 270, upper.at(0, .375), 0, 2);
    var main =
        fix2Road(
            new V3(512.5 + offset, -60, 368.5 + offset),
            0,
            new V3(512.5 + offset, -60, 432.5 + offset),
            0,
            2);
    var branch =
        fix2Road(
            new V3(512.5 + offset, -60, 400.5 + offset),
            270,
            new V3(520.5 + offset, -60, 400.5 + offset),
            270,
            1);
    var acuteMain =
        fix2Road(
            new V3(560.5 + offset, -60, 368.5 + offset),
            0,
            new V3(560.5 + offset, -60, 432.5 + offset),
            0,
            2);
    var acuteBranch =
        fix2Road(
            acuteMain.at(0, .5),
            45,
            acuteMain.at(0, .5).add(dev.jonny.createroads.math.Snapping.direction(45).mul(32)),
            45,
            2);
    fix2Roads.addAll(List.of(lower, upper, ramp, main, branch, acuteMain, acuteBranch));
    fix2Nodes.add(fix2Node(acuteBranch.at(0, 0), acuteMain, .5, acuteBranch, 0));
    fix2Nodes.add(fix2Node(ramp.at(0, 0), lower, .375, ramp, 0));
    fix2Nodes.add(fix2Node(ramp.at(0, 1), upper, .375, ramp, 1));
    fix2Nodes.add(fix2Node(branch.at(0, 0), main, .5, branch, 0));
    mc.getSingleplayerServer()
        .execute(
            () -> {
              var n = RoadNetwork.get(mc.getSingleplayerServer().overworld());
              fix2Roads.forEach(n::put);
              fix2Nodes.forEach(n::put);
              n.refreshGeometry();
              var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
              RoadServer.snapshot(p);
              fix2Seeded = true;
            });
  }

  static void shutdownProbe() {
    var thread =
        new Thread(
            () -> {
              try {
                Thread.sleep(15000);
                var text = new StringBuilder();
                Thread.getAllStackTraces()
                    .forEach(
                        (t, stack) -> {
                          text.append(t.getName()).append(" ").append(t.getState()).append('\n');
                          for (var line : stack) text.append("  ").append(line).append('\n');
                        });
                Files.writeString(out().resolve("save-thread-diagnostic.txt"), text);
              } catch (Exception ignored) {
              }
            },
            "Phase1-QA-shutdown-probe");
    thread.setDaemon(true);
    thread.start();
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!Boolean.getBoolean("create_roads.qa.phase1") || done) return;
    var mc = Minecraft.getInstance();
    ticks++;
    try {
      Files.createDirectories(out());
      if (photo != null) return;
      if (mc.player != null) {
        mc.player.getAbilities().flying = true;
        mc.player.setOnGround(false);
        mc.player.setDeltaMovement(Vec3.ZERO);
      }
      if ((System.nanoTime() - began) / 1e9 > 1200)
        throw new IllegalStateException(
            "Timeout stage " + stage + " job " + jobIndex + " status " + RoadController.status);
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
        mc.options.renderDistance().set(12);
        mc.options.simulationDistance().set(6);
        mc.options.guiScale().set(2);
        mc.options.framerateLimit().set(30);
        mc.resizeDisplay();
        if (reopen) {
          worldId = Files.readString(out().resolve("world-id.txt")).trim();
          next(200);
          mc.createWorldOpenFlows().openWorld(worldId, () -> mc.setScreen(new TitleScreen()));
          return;
        }
        setupJobs();
        worldId = "Create-Roads-Phase1-Interchange-" + System.currentTimeMillis();
        next(1);
        mc.createWorldOpenFlows()
            .createFreshLevel(
                worldId,
                new LevelSettings(
                    "Create Roads Phase 1 — Anchor Interchange",
                    GameType.CREATIVE,
                    false,
                    Difficulty.PEACEFUL,
                    true,
                    new GameRules(),
                    WorldDataConfiguration.DEFAULT),
                new WorldOptions(713L, false, false),
                registry ->
                    registry
                        .registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT)
                        .value()
                        .createWorldDimensions(),
                mc.screen);
        return;
      }
      if (focus
          && stage == 1
          && mc.player != null
          && mc.getSingleplayerServer() != null
          && ticks > 60) {
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                  p.setGameMode(GameType.CREATIVE);
                  p.getAbilities().flying = true;
                  p.onUpdateAbilities();
                  p.serverLevel().setDayTime(6000);
                });
        mc.options.hideGui = true;
        seedFix2();
        fix2View(432, -28, 438, new V3(400.5, -57, 400.5));
        next(110);
        return;
      }
      if (stage == 1 && mc.player != null && mc.getSingleplayerServer() != null && ticks > 60) {
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                  p.setGameMode(GameType.CREATIVE);
                  p.getAbilities().flying = true;
                  p.onUpdateAbilities();
                  p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CreateRoads.TOOL.get()));
                  p.serverLevel().setDayTime(6000);
                  p.serverLevel()
                      .getGameRules()
                      .getRule(GameRules.RULE_DAYLIGHT)
                      .set(false, p.server);
                  for (var e : parents.entrySet()) {
                    p.serverLevel()
                        .setBlockAndUpdate(
                            e.getKey(), CreateRoads.ROAD_ANCHOR.get().defaultBlockState());
                    ((RoadAnchorBlockEntity) p.serverLevel().getBlockEntity(e.getKey()))
                        .placed(p.getUUID(), e.getValue());
                  }
                  p.getInventory().setItem(1, new ItemStack(CreateRoads.ANCHOR_ITEM.get()));
                  p.getInventory().setItem(2, new ItemStack(CreateRoads.ROAD_WAND.get()));
                  p.getInventory().setItem(3, new ItemStack(CreateRoads.ROAD_AXE.get()));
                  RoadServer.snapshot(p);
                });
        view(222.5, -50, -9, new V3(222.5, -60, -11.5));
        next(5);
        return;
      }
      if (stage == 5 && ticks > 50 && mc.level.getBlockEntity(A) instanceof RoadAnchorBlockEntity) {
        photo = "00-anchor-placement-directions.png";
        next(6);
        return;
      }
      if (stage == 6) {
        view(236, -39, -23, new V3(220.5, -60, 12));
        next(2);
        return;
      }
      if (stage == 2 && ticks > 60 && mc.level.getBlockEntity(A) instanceof RoadAnchorBlockEntity) {
        click(End.parent(A));
        check(AnchorController.start != null, "First click must select a parent");
        next(3);
        return;
      }
      if (stage == 3 && ticks > 6) {
        click(End.parent(A));
        check(
            mc.screen == null && RoadController.status.contains("different anchors"),
            "Same-parent target must give a useful error");
        photo = "01-invalid-target-and-green-anchor.png";
        next(4);
        return;
      }
      if (stage == 4 && ticks > 6) {
        AnchorController.cancel();
        check(
            AnchorController.start == null && AnchorController.links.isEmpty(),
            "Cancel resets all connection state");
        next(10);
        return;
      }
      if (stage == 10) {
        if (jobIndex == jobs.size()) {
          next(50);
          return;
        }
        var job = jobs.get(jobIndex);
        AnchorController.cancel();
        AnchorController.copiedSettings = null;
        RoadController.settings = job.settings;
        tool(CreateRoads.TOOL.get());
        mc.setScreen(null);
        var mid = job.a.point().lerp(job.b.point(), .5);
        view(mid.x() + 28, Math.max(job.a.point().y(), job.b.point().y()) + 27, mid.z() - 30, mid);
        next(11);
        return;
      }
      if (stage == 11 && ticks > 25 && ready()) {
        var job = jobs.get(jobIndex);
        click(job.a);
        check(
            AnchorController.start != null,
            "Start click failed for " + job.name + ": " + RoadController.status);
        if (job.a.parent == null)
          check(AnchorController.branch != null, "A child start must retain a lane attachment");
        next(12);
        return;
      }
      if (stage == 12 && ticks > 6) {
        var job = jobs.get(jobIndex);
        click(job.b);
        check(
            mc.screen instanceof HammerScreen && AnchorController.draft != null,
            "Second click failed for " + job.name + ": " + RoadController.status);
        check(
            RoadController.valid,
            "A valid second click must reset stale red/invalid preview state");
        if (jobIndex == 1 || jobIndex == 2 || jobIndex == 4) {
          button("Shape");
          int turns = jobIndex == 1 ? 6 : 18;
          for (int i = 0; i < turns; i++) button("Start tangent yaw:");
          button("Presets");
        }
        var links =
            RoadCodec.connections(
                AnchorController.command(AnchorController.draft).getList("connections", 10));
        if (job.b.parent == null)
          check(
              links.stream().anyMatch(l -> l.point() == 1 && l.lane() == job.b.lane),
              "Parent→Child destination must attach at point 1");
        check(
            links.stream().noneMatch(l -> l.point() < 0 || l.point() > 1),
            "Connection point indices must be valid");
        pendingRoad = AnchorController.draft.id();
        beforeCount = ClientRoads.ROADS.size();
        next(13);
        return;
      }
      if (stage == 13 && ticks > 30) {
        var job = jobs.get(jobIndex);
        if (job.picture != null) {
          var mid = job.a.point().lerp(job.b.point(), .5);
          view(mc.player.getX(), mc.player.getY(), mc.player.getZ(), mid);
          button(">");
          photo = job.picture;
        }
        next(14);
        return;
      }
      if (stage == 14) {
        if (((HammerScreen) mc.screen).collapsed) button("<");
        button("Apply");
        check(mc.screen instanceof VegetationConfirmScreen, "Build must open its confirmation");
        next(15);
        return;
      }
      if (stage == 15 && ticks > 8) {
        button("Build Without Clearing");
        next(16);
        return;
      }
      if (stage == 16 && ticks > 10 && ready()) {
        check(
            ClientRoads.ROADS.containsKey(pendingRoad),
            "Server rejected " + jobs.get(jobIndex).name + ": " + RoadController.status);
        check(
            ClientRoads.ROADS.size() == beforeCount + 1,
            "Each connection adds exactly one segment");
        created.add(pendingRoad);
        Files.writeString(
            out().resolve("workflow.log"),
            jobs.get(jobIndex).name + " PASSED " + pendingRoad + "\n",
            StandardOpenOption.CREATE,
            StandardOpenOption.APPEND);
        if (jobIndex == 2) {
          var node =
              ClientRoads.JUNCTIONS.values().stream()
                  .filter(j -> j.position().distance(new V3(220.5, -60, .5)) < .01)
                  .findFirst()
                  .orElseThrow();
          check(node.attachments().size() == 3, "A must retain B, C and D as one node");
        }
        jobIndex++;
        if (jobIndex == 6) {
          next(30);
        } else next(10);
        return;
      }
      if (stage == 30 && ticks > 20) {
        var source = ClientRoads.ROADS.get(created.get(5));
        AnchorController.edit(source);
        button("Copy Road Settings");
        check(
            AnchorController.copiedSettings != null
                && AnchorController.copiedSettings.settings().lanes() == 4,
            "Copy Road Settings must capture the actual highway values");
        check(
            source.equals(ClientRoads.ROADS.get(source.id())),
            "Copying settings cannot mutate the source road");
        photo = "05-copy-road-settings.png";
        next(31);
        return;
      }
      if (stage == 31) {
        mc.screen.onClose();
        next(10);
        return;
      }
      if (stage == 50 && ticks > 50 && ready()) {
        check(
            ClientRoads.ROADS.size() == 19,
            "Expected five proof segments, six highway segments and eight ramp sections");
        var lower = ClientRoads.ROADS.get(created.get(6));
        var upper = ClientRoads.ROADS.get(created.get(9));
        check(
            Collections.disjoint(lower.junctions(), upper.junctions()),
            "Vertically crossing highway decks must not connect at their crossing");
        check(
            ClientRoads.JUNCTIONS.values().stream()
                    .flatMap(j -> j.attachments().stream())
                    .filter(a -> a.lane() >= 0)
                    .count()
                >= 8,
            "All four ramps need real lane attachments");
        check(
            ClientRoads.ROADS.values().stream().allMatch(r -> r.paint().stencils().isEmpty()),
            "Retired stickers must remain absent");
        tool(CreateRoads.ROAD_WAND.get());
        FourTools.selection.clear();
        FourTools.selection.add(lower.id());
        view(62, -22, -72, new V3(0, -57, 0));
        mc.setScreen(new WandScreen());
        photo = "08-wand-light-blue-selection.png";
        next(51);
        return;
      }
      if (stage == 51 && ticks > 12) {
        button("Clipboard");
        button("Duplicate selection preview");
        next(52);
        return;
      }
      if (stage == 52 && ticks > 15) {
        button("Apply");
        next(53);
        return;
      }
      if (stage == 53 && ticks > 10 && ready()) {
        check(ClientRoads.ROADS.size() == 20, "Existing Wand duplicate must still work");
        FourTools.history("UNDO");
        next(54);
        return;
      }
      if (stage == 54 && ticks > 10 && ready()) {
        check(ClientRoads.ROADS.size() == 19, "Wand undo must restore the demonstration");
        tool(CreateRoads.ROAD_AXE.get());
        view(292, -42, 19, new V3(280.5, -60, 40.5));
        next(55);
        return;
      }
      if (stage == 55 && ticks > 30) {
        aim(End.parent(G));
        var be = (RoadAnchorBlockEntity) mc.level.getBlockEntity(G);
        check(be != null, "Axe test parent must exist");
        FourTools.axeAnchor = be.point();
        FourTools.axeReference = be.referenceYaw();
        mc.setScreen(new AxeScreen(be.point()));
        button("Rotate right +15");
        photo = "09-axe-retained-rotation.png";
        next(56);
        return;
      }
      if (stage == 56) {
        button("Apply");
        next(57);
        return;
      }
      if (stage == 57 && ticks > 10 && ready()) {
        check(
            ((RoadAnchorBlockEntity) mc.level.getBlockEntity(G)).yaw() == 15,
            "Axe rotation must synchronize");
        FourTools.history("UNDO");
        next(58);
        return;
      }
      if (stage == 58 && ticks > 10 && ready()) {
        check(
            ((RoadAnchorBlockEntity) mc.level.getBlockEntity(G)).yaw() == 0,
            "Axe undo must synchronize");
        FourTools.clear();
        AnchorController.cancel();
        tool(net.minecraft.world.item.Items.AIR);
        view(100, 30, -110, new V3(0, -56, 0));
        mc.options.hideGui = true;
        next(60);
        return;
      }
      if (stage == 60 && ticks > 80) {
        photo = "10-interchange-overview.png";
        next(61);
        return;
      }
      if (stage == 61) {
        view(-68, -32, -72, new V3(-20, -55, -25));
        next(62);
        return;
      }
      if (stage == 62 && ticks > 50) {
        photo = "11-ramp-and-stacked-decks.png";
        next(63);
        return;
      }
      if (stage == 63) {
        view(245, -18, -55, new V3(220, -60, 25));
        next(64);
        return;
      }
      if (stage == 64 && ticks > 50) {
        photo = "12-shared-parent-junction-markings.png";
        next(90);
        return;
      }
      if (stage == 90) {
        check(
            RoadRenderer.completedPublications > 0,
            "Connected joins must exercise atomic GPU publication");
        check(
            PhaseOneClientQA.class.getResource("RoadEditorScreen.class") == null,
            "Legacy construction screen must be absent");
        mc.options.hideGui = false;
        tool(CreateRoads.TOOL.get());
        view(292, -42, 19, new V3(280.5, -60, 40.5));
        next(91);
        return;
      }
      if (stage == 91 && ticks > 30) {
        click(End.parent(G));
        check(AnchorController.start != null, "Deselect fixture must actually select a parent");
        RoadController.selected = created.getFirst();
        FourTools.selection.add(created.getFirst());
        mc.setScreen(new HammerScreen(null));
        photo = "17-deselect-button.png";
        next(92);
        return;
      }
      if (stage == 92) {
        button("Deselect [");
        check(
            mc.screen == null
                && AnchorController.start == null
                && RoadController.selected == null
                && RoadController.preview == null
                && FourTools.selection.isEmpty(),
            "Button must clear local selection and close editor");
        FourTools.selection.add(created.getFirst());
        mc.setScreen(new WandScreen());
        check(
            mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE, 0, 0),
            "Backspace must be handled inside the menu");
        check(
            mc.screen == null && FourTools.selection.isEmpty(),
            "Menu Backspace must use the same Deselect action");
        next(93);
        return;
      }
      if (stage == 93 && ticks > 10) {
        click(End.parent(G));
        check(AnchorController.start != null, "World-key fixture must select a parent");
        net.minecraft.client.KeyMapping.click(
            com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(
                org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE));
        next(94);
        return;
      }
      if (stage == 94 && ticks > 10) {
        check(
            AnchorController.start == null && RoadController.selected == null,
            "World Backspace must deselect");
        check(
            ClientRoads.ROADS.size() == 19 && !RoadController.pending,
            "Deselect must never submit a world edit");
        Files.writeString(
            out().resolve("fix1-validation.log"),
            "PASS: atomic connected GPU publications="
                + RoadRenderer.completedPublications
                + "; legacy construction class absent; real parent selected then button deselect;"
                + " Wand menu Backspace; world keybind Backspace; 19 roads unchanged.\n");
        tool(net.minecraft.world.item.Items.AIR);
        mc.options.hideGui = true;
        view(-62, -35, -15, new V3(-40, -59, -7));
        next(95);
        return;
      }
      if (stage == 95 && ticks > 45 && ready()) {
        photo = "18-child-parent-joined.png";
        next(96);
        return;
      }
      if (stage == 96) {
        view(-40, -30, -68, new V3(-7, -50, -42));
        next(97);
        return;
      }
      if (stage == 97 && ticks > 45 && ready()) {
        photo = "19-parent-child-joined.png";
        next(98);
        return;
      }
      if (stage == 98) {
        mc.options.hideGui = true;
        seedFix2();
        fix2View(432, -28, 438, new V3(400.5, -57, 400.5));
        next(110);
        return;
      }
      if (stage == 110
          && fix2Seeded
          && ticks > 60
          && ready()
          && fix2Roads.stream().allMatch(r -> ClientRoads.VISIBLE_ROADS.containsKey(r.id()))
          && fix2GpuReady()
          && mc.level.hasChunkAt(new BlockPos(focus ? 0 : 400, -60, focus ? 0 : 400))) {
        var low = ClientRoads.GEOMETRY.forRoad(fix2Roads.get(0).id());
        var high = ClientRoads.GEOMETRY.forRoad(fix2Roads.get(1).id());
        check(
            low.size() == 1 && high.size() == 1 && low.getFirst() != high.getFirst(),
            "Connected ramp must not combine the two native-client decks");
        check(
            Math.abs(low.getFirst().height(focus ? .5 : 400.5, focus ? .5 : 400.5) + 59.9375)
                < 1e-5,
            "Native lower deck stays flat at the crossing");
        check(
            Math.abs(high.getFirst().height(focus ? .5 : 400.5, focus ? .5 : 400.5) + 51.9375)
                < 1e-5,
            "Native upper deck stays flat at the crossing");
        photo = "20-fix2-separated-decks.png";
        next(111);
        return;
      }
      if (stage == 111) {
        fix2View(418, -50, 411, new V3(400.5, -56, 400.5));
        next(112);
        return;
      }
      if (stage == 112 && ticks > 45 && ready()) {
        photo = "21-fix2-underpass-clearance.png";
        next(113);
        return;
      }
      if (stage == 113) {
        fix2View(531, -38, 415, new V3(514.5, -60, 400.5));
        next(114);
        return;
      }
      if (stage == 114 && ticks > 45 && ready()) {
        photo = "22-fix2-open-branch-end.png";
        next(118);
        return;
      }
      if (stage == 118) {
        fix2View(580, -33, 430, new V3(550, -60, 410));
        next(119);
        return;
      }
      if (stage == 119 && ticks > 60 && ready() && fix2GpuReady(fix2Roads.subList(5, 7))) {
        photo = "23-fix3-white-merge-day.png";
        next(120);
        return;
      }
      if (stage == 120) {
        mc.getSingleplayerServer()
            .execute(() -> mc.getSingleplayerServer().overworld().setDayTime(18000));
        next(121);
        return;
      }
      if (stage == 121 && ticks > 60 && ready() && fix2GpuReady(fix2Roads.subList(5, 7))) {
        photo = "24-fix3-white-merge-night.png";
        next(122);
        return;
      }
      if (stage == 122) {
        mc.getSingleplayerServer()
            .execute(() -> mc.getSingleplayerServer().overworld().setDayTime(6000));
        next(115);
        return;
      }
      if (stage == 115 && focus) {
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  mc.getSingleplayerServer().saveEverything(false, true, true);
                  saved = true;
                });
        next(117);
        return;
      }
      if (stage == 117 && saved && ticks > 30) {
        Files.writeString(
            out().resolve("focus.status"),
            "PASSED: focused native captures; both crossing decks and ramp GPU buffers present"
                + " before capture; world flushed before shutdown.\n");
        done = true;
        mc.stop();
        return;
      }
      if (stage == 115) {
        Files.writeString(
            out().resolve("fix2-validation.log"),
            "PASS: actual synchronized client geometry; separate lower/upper ramp patches; flat"
                + " deck heights; five native captures including acute white-edge merge"
                + " day/night.\n");
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var n = RoadNetwork.get(mc.getSingleplayerServer().overworld());
                  fix2Nodes.forEach(j -> n.removeJunction(j.id()));
                  fix2Roads.forEach(r -> n.removeRoad(r.id()));
                  n.refreshGeometry();
                  RoadServer.snapshot(
                      mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst());
                  fix2Removed = true;
                });
        next(116);
        return;
      }
      if (stage == 116 && fix2Removed && ticks > 30 && ready() && ClientRoads.ROADS.size() == 19) {
        mc.options.hideGui = false;
        next(65);
        return;
      }
      if (stage == 65) {
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  try {
                    persistSummary();
                  } catch (Exception e) {
                    throw new RuntimeException(e);
                  }
                  var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                  p.teleportTo(p.server.getLevel(Level.NETHER), 0, 80, 0, 0, 0);
                });
        next(66);
        return;
      }
      if (stage == 66 && ticks > 50 && mc.level.dimension().equals(Level.NETHER)) {
        check(
            ClientRoads.ROADS.isEmpty(), "Overworld road snapshots must not leak into the Nether");
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                  p.teleportTo(p.server.overworld(), 135, 43, -155, 40, 30);
                });
        next(67);
        return;
      }
      if (stage == 67 && ticks > 50 && mc.level.dimension().equals(Level.OVERWORLD) && ready()) {
        check(ClientRoads.ROADS.size() == 19, "Returning must restore all road sections");
        Files.writeString(out().resolve("record.ready"), "Native interchange orbit\n");
        orbitBegan = System.nanoTime();
        next(68);
        return;
      }
      if (stage == 68) {
        double seconds = (System.nanoTime() - orbitBegan) / 1e9;
        double angle = .65 + seconds * .055;
        var position = new V3(Math.cos(angle) * 165, 35, Math.sin(angle) * 165);
        mc.player.setPos(position.x(), position.y(), position.z());
        var delta = new V3(0, -56, 0).sub(position.add(0, mc.player.getEyeHeight(), 0));
        mc.player.setYRot((float) Snapping.heading(new V3(0, 0, 0), delta));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y(), delta.horizontal())));
        if (seconds < 22) return;
        mc.options.hideGui = false;
        tool(CreateRoads.TOOL.get());
        view(75, -20, -90, new V3(0, -55, 0));
        next(69);
        return;
      }
      if (stage == 69 && ticks > 30) {
        shutdownProbe();
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  try {
                    persistSummary();
                    mc.getSingleplayerServer().saveEverything(false, true, true);
                    saved = true;
                  } catch (Exception e) {
                    throw new RuntimeException(e);
                  }
                });
        next(70);
        return;
      }
      if (stage == 70 && saved && ticks > 30) {
        Files.writeString(
            out().resolve("phase1.status"),
            "PASSED: actual Hammer parent A→B/C/D and continuation B→E/F; Child→Parent and"
                + " Parent→Child ramp sections; Copy Road Settings; invalid-target/cancel/retry;"
                + " real queued server commits; Wand duplicate/undo; Axe rotate/undo; normal join"
                + " and dimension round trip. Nineteen segments form the proof area and four-ramp"
                + " stacked highway demonstrator. Actual captures; vanilla rendering.\n");
        done = true;
        mc.stop();
        return;
      }
      if (stage == 200
          && mc.player != null
          && mc.getSingleplayerServer() != null
          && ticks > 80
          && ready()) {
        check(
            ClientRoads.ROADS.size() == 19,
            "Saved world must reopen with all nineteen road sections");
        for (var road : ClientRoads.ROADS.values())
          for (var cp : road.points()) {
            var pos = BlockPos.containing(cp.position().x(), cp.position().y(), cp.position().z());
            if (mc.level.getBlockEntity(pos) instanceof RoadAnchorBlockEntity marker)
              check(
                  marker.id().equals(cp.anchor()),
                  "Reopened physical parent ID must match its road references");
          }
        check(
            ClientRoads.ROADS.values().stream().allMatch(r -> r.paint().stencils().isEmpty()),
            "Reopening cannot restore retired stickers");
        tool(CreateRoads.TOOL.get());
        view(75, -20, -90, new V3(0, -55, 0));
        next(201);
        return;
      }
      if (stage == 201 && ticks > 35) {
        photo = "13-reopened-world.png";
        next(202);
        return;
      }
      if (stage == 202) {
        var screen =
            new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(
                mc.player, mc.player.connection.enabledFeatures(), false);
        mc.setScreen(screen);
        var method = screen.getClass().getDeclaredMethod("selectTab", CreativeModeTab.class);
        method.setAccessible(true);
        method.invoke(screen, CreateRoads.TAB.get());
        check(
            CreateRoads.TAB.get().getDisplayItems().stream()
                .noneMatch(s -> s.is(CreateRoads.RETIRED_ROLLER.get())),
            "Retired Roller must be absent from creative inventory");
        photo = "14-tools-without-paint-roller.png";
        next(203);
        return;
      }
      if (stage == 203) {
        mc.screen.onClose();
        var road =
            ClientRoads.ROADS.values().stream()
                .filter(r -> r.settings().lanes() == 4)
                .findFirst()
                .orElseThrow();
        AnchorController.edit(road);
        button("Copy Road Settings");
        mc.screen.onClose();
        RoadController.settings = settings(2);
        mc.setScreen(new HammerScreen(null));
        button("Use Copied Settings");
        button("Apply");
        check(
            RoadController.settings.lanes() == 4,
            "Applying a copied preset must update the actual construction settings");
        AnchorController.edit(road);
        button("Connections");
        check(
            mc.screen.children().stream()
                .filter(w -> w instanceof Button)
                .map(w -> ((Button) w).getMessage().getString())
                .noneMatch(t -> t.contains("Branch")),
            "No Branch Mode button may remain");
        photo = "15-hammer-connections-automatic.png";
        next(204);
        return;
      }
      if (stage == 204) {
        mc.screen.onClose();
        AnchorController.cancel();
        view(268, -30, 20, new V3(280.5, -60, 40.5));
        next(205);
        return;
      }
      if (stage == 205 && ticks > 30) {
        click(End.parent(G));
        check(
            AnchorController.start != null,
            "A distant unconnected physical parent must be selectable with the Hammer ray");
        next(206);
        return;
      }
      if (stage == 206 && ticks > 6) {
        click(End.parent(E));
        check(
            mc.screen instanceof HammerScreen && RoadController.valid,
            "A valid connection preview must be green after cancel/retry");
        check(
            AnchorController.draft.settings().lanes() == 4,
            "Copied construction settings must reach the new draft");
        view(278, -25, 25, new V3(250, -60, 60));
        button(">");
        photo = "16-green-live-connection-preview.png";
        next(207);
        return;
      }
      if (stage == 207) {
        mc.screen.onClose();
        check(
            ClientRoads.ROADS.size() == 19,
            "Canceling the new preview preserves the saved interchange");
        tool(net.minecraft.world.item.Items.AIR);
        mc.options.hideGui = true;
        view(75, -5, -90, new V3(0, -55, 0));
        next(208);
        return;
      }
      if (stage == 208 && ticks > 50) {
        photo = "10-interchange-overview.png";
        next(209);
        return;
      }
      if (stage == 209) {
        Files.writeString(
            out().resolve("reopen-record.ready"), "Native saved-world interchange flyover\n");
        orbitBegan = System.nanoTime();
        next(212);
        return;
      }
      if (stage == 212) {
        double seconds = (System.nanoTime() - orbitBegan) / 1e9;
        double angle = .65 + seconds * .055;
        var position = new V3(Math.cos(angle) * 115, 5, Math.sin(angle) * 115);
        mc.player.setPos(position.x(), position.y(), position.z());
        var delta = new V3(0, -55, 0).sub(position.add(0, mc.player.getEyeHeight(), 0));
        mc.player.setYRot((float) Snapping.heading(new V3(0, 0, 0), delta));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y(), delta.horizontal())));
        if (seconds < 22) return;
        mc.options.hideGui = false;
        tool(CreateRoads.TOOL.get());
        view(75, -20, -90, new V3(0, -55, 0));
        saved = false;
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  mc.getSingleplayerServer().saveEverything(false, true, true);
                  saved = true;
                });
        next(210);
        return;
      }
      if (stage == 210 && saved && ticks > 30) {
        Files.writeString(
            out().resolve("reopen.status"),
            "PASSED: actual Minecraft world reopened; 19 road sections, saved parent identities,"
                + " topology and retired sticker state preserved.\n");
        done = true;
        mc.stop();
      }
    } catch (Throwable error) {
      try {
        Files.writeString(
            out().resolve(reopen ? "reopen.status" : "phase1.status"),
            "FAILED stage " + stage + " job " + jobIndex + ": " + error + "\n");
      } catch (Exception ignored) {
      }
      CreateRoads.LOGGER.error("Phase 1 native QA failed", error);
      done = true;
      mc.stop();
    }
  }

  @SubscribeEvent
  public static void capture(RenderFrameEvent.Post event) {
    if (photo == null || !Boolean.getBoolean("create_roads.qa.phase1")) return;
    if (++photoFrames < 8) return;
    photoFrames = 0;
    try (var image = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
      var mc = Minecraft.getInstance();
      CreateRoads.LOGGER.info(
          "QA capture {} position {} yaw {} pitch {} flying {}",
          photo,
          mc.player.position(),
          mc.player.getYRot(),
          mc.player.getXRot(),
          mc.player.getAbilities().flying);
      image.writeToFile(out().resolve(photo));
      photo = null;
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }
}
