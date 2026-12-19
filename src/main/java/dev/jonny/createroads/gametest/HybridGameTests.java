package dev.jonny.createroads.gametest;

import dev.jonny.createroads.*;
import dev.jonny.createroads.hybrid.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("create_roads")
@PrefixGameTestTemplate(false)
public final class HybridGameTests {
  private static BlockPos site(GameTestHelper h) {
    var o = h.absolutePos(BlockPos.ZERO).offset(512, 32, 0);
    for (int x = -1; x <= 1; x++)
      for (int z = -1; z <= 1; z++) {
        int cx = (o.getX() >> 4) + x, cz = (o.getZ() >> 4) + z;
        h.getLevel().getChunk(cx, cz);
        h.getLevel().setChunkForced(cx, cz, true);
      }
    return o;
  }

  private static net.minecraft.server.level.ServerPlayer player(
      GameTestHelper h, BlockPos at, Item tool) {
    var p = CosmeticRoadGameTests.player(h);
    p.setPos(at.getX() + .5, at.getY() + 2, at.getZ() + .5);
    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(tool));
    return p;
  }

  private static CompoundTag request(String op, BlockPos o) {
    var t = new CompoundTag();
    t.putString("op", op);
    t.putLong("pos", o.asLong());
    return t;
  }

  private static CompoundTag place(BlockPos o) {
    var t = request("HYBRID_PLACE", o);
    t.put(
        "spec",
        new PrefabPlan.Spec(
                PrefabPlan.Kind.STRAIGHT,
                1,
                3,
                0,
                false,
                false,
                false,
                false,
                false,
                DyeColor.GRAY,
                DyeColor.WHITE)
            .save());
    return t;
  }

  @GameTest(batch = "hybrid_dye", template = "empty", timeoutTicks = 100)
  public static void modularMarkingsHaveIndependentColorsAndPersistInBlockStates(GameTestHelper h) {
    var o = site(h);
    var p = player(h, o, CreateRoads.PAINT_BRUSH.get());
    var base = HybridBlocks.surface("asphalt").defaultBlockState();
    h.getLevel().setBlockAndUpdate(o, base);
    var t = request("HYBRID_PAINT", o);
    t.putBoolean("secondary", true);
    t.putInt("color", DyeColor.RED.getId());
    t.putString("pattern", "LEFT");
    HybridServer.handle(p, t);
    var mark = h.getLevel().getBlockState(o.above());
    h.assertTrue(
        mark.getBlock() instanceof HybridBlocks.Marking,
        "Roller must create actual marking blocks");
    h.assertTrue(mark.getValue(HybridBlocks.COLOR) == DyeColor.RED, "Marking color applies");
    h.assertTrue(
        h.getLevel().getBlockState(o).getValue(HybridBlocks.COLOR) == DyeColor.GRAY,
        "Surface stays independent");
    var saved = NbtUtils.writeBlockState(mark);
    var restored =
        NbtUtils.readBlockState(
            h.getLevel().holderLookup(net.minecraft.core.registries.Registries.BLOCK), saved);
    h.assertTrue(restored.equals(mark), "Dye/pattern/heading survive blockstate serialization");
    h.assertTrue(
        h.getLevel().getBlockEntity(o) == null && h.getLevel().getBlockEntity(o.above()) == null,
        "Road tiles/paint have no block entities");
    h.succeed();
  }

  @GameTest(batch = "hybrid_defaults", template = "empty", timeoutTicks = 100)
  public static void familyDefaultsAndExplicitGrayAreDistinguished(GameTestHelper h) {
    var asphalt = HybridBlocks.surface("asphalt").defaultBlockState();
    var concrete = HybridBlocks.surface("concrete");
    h.assertTrue(
        concrete.convert(asphalt).getValue(HybridBlocks.COLOR) == DyeColor.LIGHT_GRAY,
        "Unselected asphalt uses the concrete default after conversion");
    h.assertTrue(
        concrete.convert(asphalt.setValue(HybridBlocks.CUSTOM, true)).getValue(HybridBlocks.COLOR)
            == DyeColor.GRAY,
        "Explicit gray stays gray");
    h.assertTrue(
        asphalt.getCollisionShape(h.getLevel(), h.absolutePos(BlockPos.ZERO)).bounds().getYsize()
            == 1,
        "Modular roads have real full-block collision");
    h.succeed();
  }

  @GameTest(batch = "hybrid_prefab_creative", template = "empty", timeoutTicks = 600)
  public static void prefabPlacesIndependentBlocksAndCreativeUndoCannotMintSurvivalItems(
      GameTestHelper h) {
    var o = site(h);
    var p = player(h, o, HybridBlocks.PREFAB.get());
    HybridServer.handle(p, place(o));
    h.startSequence()
        .thenWaitUntil(
            () -> h.assertTrue(!HybridServer.busy(p.getUUID()), "Waiting for queued placement"))
        .thenExecute(
            () -> {
              h.assertTrue(
                  h.getLevel().getBlockState(o).getBlock() instanceof HybridBlocks.Surface,
                  "Prefab uses actual blocks");
              h.assertTrue(h.getLevel().getBlockEntity(o) == null, "No giant model entity");
              p.setGameMode(GameType.SURVIVAL);
            })
        .thenIdle(6)
        .thenExecute(
            () -> {
              HybridServer.handle(p, request("HYBRID_UNDO", o));
              h.assertTrue(HybridServer.busy(p.getUUID()), "Undo request must enqueue work");
            })
        .thenWaitUntil(
            () -> h.assertTrue(!HybridServer.busy(p.getUUID()), "Waiting for bounded undo"))
        .thenExecute(
            () -> {
              for (var c : PrefabPlan.build(o, PrefabPlan.Spec.load(place(o).getCompound("spec"))))
                h.assertTrue(
                    h.getLevel().getBlockState(c.pos()).isAir(),
                    "Undo restores every original cell");
              h.assertTrue(
                  p.getInventory().countItem(HybridBlocks.ITEMS.get("asphalt").get()) == 0,
                  "Creative placements cannot mint survival materials");
            })
        .thenSucceed();
  }

  @GameTest(batch = "hybrid_prefab_survival", template = "empty", timeoutTicks = 600)
  public static void survivalPlacementConsumesBlocksAndUndoReturnsThem(GameTestHelper h) {
    var o = site(h);
    var p = player(h, o, HybridBlocks.PREFAB.get());
    p.setGameMode(GameType.SURVIVAL);
    for (String family : java.util.List.of("asphalt", "shoulder"))
      p.getInventory().add(new ItemStack(HybridBlocks.ITEMS.get(family).get(), 64));
    p.getInventory().add(new ItemStack(HybridBlocks.MARKING_ITEM.get(), 64));
    HybridServer.handle(p, place(o));
    h.startSequence()
        .thenWaitUntil(
            () ->
                h.assertTrue(
                    !HybridServer.busy(p.getUUID()), "Waiting for inventory-backed placement"))
        .thenExecute(
            () -> {
              h.assertTrue(
                  h.getLevel().getBlockState(o).getBlock() instanceof HybridBlocks.Surface,
                  "Survival placement succeeds with materials");
              h.assertTrue(
                  p.getInventory().countItem(HybridBlocks.ITEMS.get("asphalt").get()) < 64,
                  "Materials were consumed");
            })
        .thenIdle(6)
        .thenExecute(
            () -> {
              HybridServer.handle(p, request("HYBRID_UNDO", o));
              h.assertTrue(HybridServer.busy(p.getUUID()), "Undo request must enqueue work");
            })
        .thenWaitUntil(() -> h.assertTrue(!HybridServer.busy(p.getUUID()), "Waiting for refund"))
        .thenExecute(
            () ->
                h.assertTrue(
                    p.getInventory().countItem(HybridBlocks.ITEMS.get("asphalt").get()) == 64,
                    "Unchanged blocks are refunded exactly"))
        .thenSucceed();
  }

  @GameTest(batch = "hybrid_prefab_missing", template = "empty", timeoutTicks = 600)
  public static void survivalWithoutMaterialsLeavesTheWorldUntouched(GameTestHelper h) {
    var o = site(h);
    var p = player(h, o, HybridBlocks.PREFAB.get());
    p.setGameMode(GameType.SURVIVAL);
    HybridServer.handle(p, place(o));
    h.startSequence()
        .thenWaitUntil(
            () -> h.assertTrue(!HybridServer.busy(p.getUUID()), "Waiting for failed validation"))
        .thenExecute(
            () ->
                h.assertTrue(
                    h.getLevel().getBlockState(o).isAir(),
                    "Missing inventory must not produce free blocks"))
        .thenSucceed();
  }

  @GameTest(batch = "hybrid_prefab_blocked", template = "empty", timeoutTicks = 600)
  public static void blockedPrefabDoesNotEraseTerrain(GameTestHelper h) {
    var o = site(h);
    h.getLevel()
        .setBlockAndUpdate(
            o, net.minecraft.world.level.block.Blocks.DIAMOND_BLOCK.defaultBlockState());
    var p = player(h, o, HybridBlocks.PREFAB.get());
    HybridServer.handle(p, place(o));
    h.startSequence()
        .thenWaitUntil(
            () -> h.assertTrue(!HybridServer.busy(p.getUUID()), "Waiting for obstacle rejection"))
        .thenExecute(
            () ->
                h.assertTrue(
                    h.getLevel()
                        .getBlockState(o)
                        .is(net.minecraft.world.level.block.Blocks.DIAMOND_BLOCK),
                    "Terrain must be preserved"))
        .thenSucceed();
  }

  @GameTest(batch = "hybrid_prefab_protection", template = "empty", timeoutTicks = 600)
  public static void undoPreservesProtectedAndEditedCells(GameTestHelper h) {
    var o = site(h);
    var p = player(h, o, HybridBlocks.PREFAB.get());
    HybridServer.handle(p, place(o));
    java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.BreakEvent> listener =
        e -> {
          if (e.getPos().equals(o)) e.setCanceled(true);
        };
    h.startSequence()
        .thenWaitUntil(() -> h.assertTrue(!HybridServer.busy(p.getUUID()), "Wait for placement"))
        .thenExecute(
            () -> {
              h.assertTrue(
                  h.getLevel().getBlockState(o).getBlock() instanceof HybridBlocks.Surface,
                  "Placed road");
              h.getLevel()
                  .setBlockAndUpdate(
                      o.south(),
                      net.minecraft.world.level.block.Blocks.DIAMOND_BLOCK.defaultBlockState());
              net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(listener);
            })
        .thenIdle(6)
        .thenExecute(() -> HybridServer.handle(p, request("HYBRID_UNDO", o)))
        .thenWaitUntil(() -> h.assertTrue(!HybridServer.busy(p.getUUID()), "Wait for undo"))
        .thenExecute(
            () -> {
              net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(listener);
              h.assertTrue(
                  h.getLevel().getBlockState(o).getBlock() instanceof HybridBlocks.Surface,
                  "Claim-protected cell stays");
              h.assertTrue(
                  h.getLevel()
                      .getBlockState(o.south())
                      .is(net.minecraft.world.level.block.Blocks.DIAMOND_BLOCK),
                  "Subsequent edits stay");
              h.assertTrue(
                  h.getLevel().getBlockState(o.south(2)).isAir(),
                  "Unprotected unchanged cells are restored");
            })
        .thenSucceed();
  }

  @GameTest(batch = "hybrid_segmented_prefab", template = "empty", timeoutTicks = 100)
  public static void prefabArrowHeadsAndNecksAreAdjacentAndFaceTraffic(GameTestHelper h) {
    for (int rotation = 0; rotation < 4; rotation++)
      for (boolean oneWay : new boolean[] {false, true})
        for (boolean left : new boolean[] {false, true}) {
          var spec =
              new PrefabPlan.Spec(
                  PrefabPlan.Kind.STRAIGHT,
                  2,
                  24,
                  rotation,
                  false,
                  false,
                  false,
                  oneWay,
                  left,
                  DyeColor.GRAY,
                  DyeColor.WHITE);
          var cells = PrefabPlan.build(h.absolutePos(BlockPos.ZERO), spec);
          var states =
              new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
          for (var c : cells) states.put(c.pos(), c.state());
          int heads = 0, necks = 0;
          for (var c : cells)
            if (c.state().getBlock() instanceof HybridBlocks.Marking) {
              var pattern = c.state().getValue(HybridBlocks.PATTERN);
              var facing = c.state().getValue(HybridBlocks.FACING);
              if (pattern == HybridBlocks.Pattern.ARROW_HEAD) {
                heads++;
                var n = states.get(c.pos().relative(facing.getOpposite()));
                h.assertTrue(
                    n != null
                        && n.getValue(HybridBlocks.PATTERN) == HybridBlocks.Pattern.ARROW_NECK
                        && n.getValue(HybridBlocks.FACING) == facing,
                    "Head connects to neck in all prefab rotations and flow modes");
              }
              if (pattern == HybridBlocks.Pattern.ARROW_NECK) necks++;
              h.assertTrue(
                  pattern != HybridBlocks.Pattern.ARROW,
                  "New prefabs do not use squeezed one-block arrows");
            }
          h.assertTrue(heads == 4 && necks == 4, "Two complete arrows per lane");
        }
    h.succeed();
  }

  @GameTest(batch = "hybrid_segmented_items", template = "empty", timeoutTicks = 100)
  public static void creativeArrowPiecesPlaceTheirSavedPattern(GameTestHelper h) {
    var origin = site(h);
    var p = player(h, origin, HybridBlocks.MARKING_ITEM.get());
    p.setYRot(180);
    int index = 0;
    for (var pattern : HybridBlocks.Pattern.values())
      if (pattern.ordinal() >= HybridBlocks.Pattern.ARROW_HEAD.ordinal()) {
        var at = origin.east(index++ * 2);
        h.getLevel().setBlockAndUpdate(at, HybridBlocks.surface("asphalt").defaultBlockState());
        p.setItemInHand(
            net.minecraft.world.InteractionHand.MAIN_HAND, HybridBlocks.pieceStack(pattern));
        var hit =
            new net.minecraft.world.phys.BlockHitResult(
                new net.minecraft.world.phys.Vec3(at.getX() + .5, at.getY() + 1, at.getZ() + .5),
                Direction.UP,
                at,
                false);
        var context =
            new net.minecraft.world.item.context.UseOnContext(
                p, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        p.getMainHandItem().useOn(context);
        var placed = h.getLevel().getBlockState(at.above());
        h.assertTrue(
            placed.getBlock() instanceof HybridBlocks.Marking
                && placed.getValue(HybridBlocks.PATTERN) == pattern,
            "Piece stack places its own pattern");
        h.assertTrue(
            placed.getValue(HybridBlocks.FACING) == Direction.NORTH,
            "Piece follows placement heading");
      }
    h.succeed();
  }
}
