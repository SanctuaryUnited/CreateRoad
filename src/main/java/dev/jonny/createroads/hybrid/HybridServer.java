package dev.jonny.createroads.hybrid;

import dev.jonny.createroads.*;
import dev.jonny.createroads.network.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class HybridServer {
  private record Change(BlockPos pos, BlockState before, BlockState after) {}

  private record Undo(ServerLevel level, List<Change> changes, UUID section, boolean consumed) {}

  private static final Map<UUID, Job> JOBS = new LinkedHashMap<>();
  private static final Map<UUID, Deque<Undo>> HISTORY = new HashMap<>();
  private static final Map<UUID, Long> LAST = new HashMap<>();
  private static final TicketType<UUID> TICKET =
      TicketType.create("create_roads_prefab", UUID::compareTo);

  private static class Job {
    final Set<net.minecraft.world.level.ChunkPos> tickets = new HashSet<>();

    void retain(BlockPos pos) {
      var chunk = new net.minecraft.world.level.ChunkPos(pos);
      if (level.hasChunkAt(pos) && tickets.add(chunk))
        level.getChunkSource().addRegionTicket(TICKET, chunk, 2, player.getUUID());
    }

    void release() {
      for (var chunk : tickets)
        level.getChunkSource().removeRegionTicket(TICKET, chunk, 2, player.getUUID());
      tickets.clear();
    }

    final ServerPlayer player;
    final ServerLevel level;
    final BlockPos origin;
    final PrefabPlan.Spec spec;
    final List<PrefabPlan.Cell> plan;
    final List<Change> changes = new ArrayList<>();
    final Map<Item, Integer> cost = new LinkedHashMap<>();
    int cursor, stage;
    boolean paid;
    String failure = "Cancelled";

    Job(ServerPlayer p, BlockPos o, PrefabPlan.Spec s) {
      player = p;
      level = p.serverLevel();
      origin = o;
      spec = s;
      plan = s == null ? List.of() : PrefabPlan.build(o, s);
      for (var cell : plan) retain(cell.pos());
    }
  }

  public static boolean handles(String op) {
    return op.startsWith("HYBRID_");
  }

  public static void handle(ServerPlayer p, CompoundTag t) {
    try {
      var op = t.getString("op");
      long now = p.serverLevel().getGameTime();
      if (now - LAST.getOrDefault(p.getUUID(), -100L) < 4) return;
      LAST.put(p.getUUID(), now);
      var held = p.getMainHandItem();
      var pos = BlockPos.of(t.getLong("pos"));
      if (!p.mayBuild()
          || p.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > 64 * 64)
        throw new IllegalArgumentException("Target is outside edit reach.");
      if (op.equals("HYBRID_ROUTE")) {
        if (!held.is(HybridBlocks.MAP.get()))
          throw new IllegalArgumentException("Hold the Road Map.");
        HybridNavigation.request(p, t);
        return;
      }
      if (op.equals("HYBRID_CANCEL")) {
        var j = JOBS.get(p.getUUID());
        // A rollback or undo is already running; restarting it would re-scan restored cells and
        // subtract them from the refund.
        if (j != null && j.stage != 2) abort(j, "Cancelled by player");
        return;
      }
      if (op.equals("HYBRID_UNDO")) {
        if (!held.is(HybridBlocks.PREFAB.get()))
          throw new IllegalArgumentException("Hold the Road Prefab Tool.");
        undo(p);
        return;
      }
      if (op.equals("HYBRID_PAINT")) {
        if (!held.is(CreateRoads.PAINT_BRUSH.get()))
          throw new IllegalArgumentException("Hold the Paint Roller.");
        paint(p, pos, t);
        return;
      }
      if (!held.is(HybridBlocks.PREFAB.get()))
        throw new IllegalArgumentException("Hold the Road Prefab Tool.");
      if (op.equals("HYBRID_ADAPT")) {
        HybridAdapter.connect(p, pos);
        return;
      }
      if (!op.equals("HYBRID_PLACE"))
        throw new IllegalArgumentException("Unknown hybrid operation.");
      if (JOBS.containsKey(p.getUUID()))
        throw new IllegalArgumentException("Your prefab operation is still running.");
      if (JOBS.size() >= 64) throw new IllegalArgumentException("Construction queue is full.");
      var spec = PrefabPlan.Spec.load(t.getCompound("spec"));
      JOBS.put(p.getUUID(), new Job(p, pos, spec));
      message(p, "Validating prefab in the background…");
    } catch (RuntimeException ex) {
      message(p, ex.getMessage() == null ? "Hybrid operation failed" : ex.getMessage());
    }
  }

  public static void message(ServerPlayer p, String s) {
    CreateRoads.LOGGER.debug("Hybrid operation for {}: {}", p.getUUID(), s);
    p.displayClientMessage(Component.literal(s), true);
  }

  private static boolean allowed(ServerPlayer p, ServerLevel l, BlockPos pos) {
    return l.hasChunkAt(pos)
        && !l.isOutsideBuildHeight(pos)
        && l.getWorldBorder().isWithinBounds(pos)
        && l.mayInteract(p, pos)
        && p.mayUseItemAt(pos, Direction.UP, p.getMainHandItem())
        && !EventHooks.onBlockPlace(p, BlockSnapshot.create(l.dimension(), l, pos), Direction.UP);
  }

  private static boolean removable(ServerPlayer player, ServerLevel level, BlockPos pos) {
    if (!allowed(player, level, pos)) return false;
    return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS
        .post(
            new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(
                level, pos, level.getBlockState(pos), player))
        .isCanceled();
  }

  private static Map<Item, Integer> cost(BlockState s) {
    var cost = new LinkedHashMap<Item, Integer>();
    cost.put(s.getBlock().asItem(), 1);
    DyeColor color = s.getValue(HybridBlocks.COLOR);
    if (s.getBlock() instanceof HybridBlocks.Surface surface
            && color != HybridBlocks.defaultColor(surface.family)
        || s.getBlock() instanceof HybridBlocks.Marking && color != DyeColor.WHITE)
      cost.put(DyeItem.byColor(color), 1);
    return cost;
  }

  private static void add(Map<Item, Integer> a, Map<Item, Integer> b, int sign) {
    b.forEach((k, v) -> a.merge(k, sign * v, Integer::sum));
  }

  private static boolean pay(ServerPlayer p, Map<Item, Integer> cost) {
    if (p.isCreative()) return true;
    for (var entry : cost.entrySet()) {
      int count = 0;
      for (int i = 0; i < p.getInventory().getContainerSize(); i++)
        if (p.getInventory().getItem(i).is(entry.getKey()))
          count += p.getInventory().getItem(i).getCount();
      if (count < entry.getValue()) return false;
    }
    for (var e : cost.entrySet()) {
      int left = e.getValue();
      for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
        var stack = p.getInventory().getItem(i);
        if (stack.is(e.getKey())) {
          int n = Math.min(left, stack.getCount());
          stack.shrink(n);
          left -= n;
        }
      }
    }
    p.getInventory().setChanged();
    return true;
  }

  private static void refund(
      ServerPlayer p, ServerLevel level, BlockPos pos, Map<Item, Integer> cost) {
    cost.forEach(
        (item, count) -> {
          while (count > 0) {
            int n = Math.min(count, item.getDefaultMaxStackSize());
            var stack = new ItemStack(item, n);
            if (p.isRemoved() || !p.getInventory().add(stack))
              net.minecraft.world.Containers.dropItemStack(
                  level, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5, stack);
            count -= n;
          }
        });
  }

  /** The cell at cursor + 1 threw while being restored: keep it and charge it as not refunded. */
  private static void skipFailedRollbackCell(Job j, RuntimeException ex) {
    int index = j.cursor + 1;
    if (index < 0 || index >= j.changes.size()) return;
    var c = j.changes.get(index);
    boolean restored = false;
    try {
      restored = j.level.getBlockState(c.pos).equals(c.before);
    } catch (RuntimeException ignored) {
      // Treat an unreadable cell as not restored.
    }
    if (!restored) add(j.cost, cost(c.after), -1);
    CreateRoads.LOGGER.warn("Skipped a prefab rollback cell at {} after an error", c.pos, ex);
  }

  private static void abort(Job j, String reason) {
    j.failure = reason;
    j.stage = 2;
    j.cursor = j.changes.size() - 1;
  }

  @SubscribeEvent
  public static void tick(ServerTickEvent.Post e) {
    var first = JOBS.isEmpty() ? null : JOBS.keySet().iterator().next();
    int budget = 256;
    for (var it = JOBS.values().iterator(); it.hasNext() && budget > 0; ) {
      var j = it.next();
      if (j.player.isRemoved() && j.stage != 2) abort(j, "Player left");
      int allowance = 64;
      while (budget > 0 && allowance-- > 0) {
        budget--;
        try {
          if (j.stage == 0) {
            if (j.cursor == j.plan.size()) {
              if (!pay(j.player, j.cost))
                throw new IllegalArgumentException("Missing road blocks, marking items or dyes.");
              j.paid = !j.player.isCreative();
              j.stage = 1;
              j.cursor = 0;
              continue;
            }
            var c = j.plan.get(j.cursor++);
            if (!allowed(j.player, j.level, c.pos()) || !j.level.getBlockState(c.pos()).isAir())
              throw new IllegalArgumentException(
                  "Blocked, unloaded or protected prefab position: " + c.pos().toShortString());
            add(j.cost, cost(c.state()), 1);
          } else if (j.stage == 1) {
            if (j.cursor == j.plan.size()) {
              var id = UUID.randomUUID();
              var data = HybridWorldData.get(j.level);
              data.sections.put(
                  id, new HybridWorldData.Section(id, j.player.getUUID(), j.origin, j.spec));
              data.setDirty();
              var history = HISTORY.computeIfAbsent(j.player.getUUID(), k -> new ArrayDeque<>());
              history.addLast(new Undo(j.level, List.copyOf(j.changes), id, j.paid));
              while (history.size() > 8) history.removeFirst();
              message(
                  j.player,
                  "Prefab complete: "
                      + j.plan.size()
                      + " independently editable blocks. Undo is available.");
              j.release();
              it.remove();
              break;
            }
            var c = j.plan.get(j.cursor++);
            if (!allowed(j.player, j.level, c.pos()) || !j.level.getBlockState(c.pos()).isAir())
              throw new IllegalArgumentException("World changed during placement");
            var before = j.level.getBlockState(c.pos());
            j.level.setBlock(c.pos(), c.state(), Block.UPDATE_CLIENTS);
            j.changes.add(new Change(c.pos(), before, c.state()));
          } else {
            if (j.cursor < 0) {
              if (j.paid) refund(j.player, j.level, j.origin, j.cost);
              message(j.player, j.failure + "; completed placements rolled back.");
              j.release();
              it.remove();
              break;
            }
            var c = j.changes.get(j.cursor--);
            if (j.level.hasChunkAt(c.pos)
                && j.level.getBlockState(c.pos).equals(c.after)
                && removable(j.player, j.level, c.pos))
              j.level.setBlock(c.pos, c.before, Block.UPDATE_CLIENTS);
            else {
              CreateRoads.LOGGER.debug(
                  "Preserved an edited, unloaded or protected prefab cell at {}", c.pos);
              add(j.cost, cost(c.after), -1);
            }
          }
        } catch (RuntimeException ex) {
          if (j.stage != 2) {
            abort(j, ex.getMessage() == null ? "Placement failed" : ex.getMessage());
          } else if (j.cursor < 0) {
            // The final refund/cleanup failed. Never retry it: a partial refund could repeat.
            CreateRoads.LOGGER.error("Prefab rollback refund failed for {}", j.player.getUUID(), ex);
            message(j.player, "Rollback finished, but the refund failed. Ask an operator to check the log.");
            j.release();
            it.remove();
            break;
          } else {
            skipFailedRollbackCell(j, ex);
          }
        }
      }
      if (JOBS.containsKey(j.player.getUUID()) && j.level.getGameTime() % 20 == 0)
        message(
            j.player,
            "Prefab "
                + (j.stage == 0 ? "validation" : j.stage == 1 ? "placement" : "rollback")
                + ": "
                + j.cursor
                + " / "
                + j.plan.size());
    }
    if (first != null && JOBS.containsKey(first)) {
      var value = JOBS.remove(first);
      JOBS.put(first, value);
    }
  }

  private static void undo(ServerPlayer p) {
    if (JOBS.containsKey(p.getUUID()))
      throw new IllegalArgumentException("Finish or cancel the running operation first.");
    var list = HISTORY.get(p.getUUID());
    if (list == null || list.isEmpty())
      throw new IllegalArgumentException("No prefab undo is available.");
    var u = list.peekLast();
    if (u.level != p.serverLevel())
      throw new IllegalArgumentException("Return to the prefab's dimension to undo.");
    list.removeLast();
    var job = new Job(p, p.blockPosition(), null);
    job.changes.addAll(u.changes);
    for (var c : u.changes) job.retain(c.pos);
    for (var c : u.changes) add(job.cost, cost(c.after), 1);
    job.paid = u.consumed;
    job.failure = "Undo finished";
    job.stage = 2;
    job.cursor = job.changes.size() - 1;
    JOBS.put(p.getUUID(), job);
    var d = HybridWorldData.get(u.level);
    d.sections.remove(u.section);
    d.setDirty();
    message(p, "Undo queued; subsequent edits and protected blocks will be preserved.");
  }

  private static BlockPos surfacePos(ServerLevel l, BlockPos p) {
    return l.getBlockState(p).getBlock() instanceof HybridBlocks.Marking ? p.below() : p;
  }

  private static void paint(ServerPlayer p, BlockPos raw, CompoundTag t) {
    var l = p.serverLevel();
    var pos = surfacePos(l, raw);
    var old = l.getBlockState(pos);
    if (!(old.getBlock() instanceof HybridBlocks.Surface))
      throw new IllegalArgumentException("Select a modular road block.");
    var color = DyeColor.byId(t.getInt("color"));
    boolean secondary = t.getBoolean("secondary");
    if (t.getBoolean("connected")) {
      var seen = new HashSet<BlockPos>();
      var queue = new ArrayDeque<BlockPos>();
      queue.add(pos);
      while (!queue.isEmpty() && seen.size() < 2048) {
        var at = queue.remove();
        if (!seen.add(at)) continue;
        var state = l.getBlockState(at);
        if (state.getBlock() != old.getBlock()) continue;
        applyPaint(p, at, t, color, secondary);
        for (var dir : Direction.Plane.HORIZONTAL)
          if (l.hasChunkAt(at.relative(dir))) queue.add(at.relative(dir));
      }
      message(p, "Painted connected family (bounded to 2048 inspected positions).");
    } else applyPaint(p, pos, t, color, secondary);
  }

  private static void applyPaint(
      ServerPlayer p, BlockPos pos, CompoundTag t, DyeColor color, boolean secondary) {
    var l = p.serverLevel();
    if (!allowed(p, l, pos)) return;
    if (secondary) {
      var at = pos.above();
      if (!allowed(p, l, at)) return;
      var before = l.getBlockState(at);
      if (t.getBoolean("removeMarking")) {
        if (before.getBlock() instanceof HybridBlocks.Marking && removable(p, l, at))
          l.destroyBlock(at, !p.isCreative(), p);
        return;
      }
      if (!before.isAir() && !(before.getBlock() instanceof HybridBlocks.Marking)) return;
      var pattern = HybridBlocks.Pattern.valueOf(t.getString("pattern"));
      var after =
          HybridBlocks.MARKING
              .get()
              .defaultBlockState()
              .setValue(HybridBlocks.COLOR, color)
              .setValue(HybridBlocks.PATTERN, pattern)
              .setValue(HybridBlocks.FACING, Direction.from2DDataValue(t.getInt("rotation") & 3));
      if (after.equals(before)) return;
      var cost = new LinkedHashMap<Item, Integer>();
      if (before.isAir()) cost.put(HybridBlocks.MARKING_ITEM.get(), 1);
      cost.put(DyeItem.byColor(color), 1);
      if (!pay(p, cost)) throw new IllegalArgumentException("Missing marking item or dye.");
      l.setBlock(at, after, Block.UPDATE_CLIENTS);
    } else {
      var before = l.getBlockState(pos);
      if (!(before.getBlock() instanceof HybridBlocks.Surface)) return;
      var after =
          t.contains("family")
              ? HybridBlocks.surface(t.getString("family")).convert(before)
              : before;
      if (t.getBoolean("setColor"))
        after = after.setValue(HybridBlocks.COLOR, color).setValue(HybridBlocks.CUSTOM, true);
      if (after.equals(before)) return;
      var cost = new LinkedHashMap<Item, Integer>();
      if (before.getBlock() != after.getBlock()) cost.put(after.getBlock().asItem(), 1);
      if (t.getBoolean("setColor")) cost.put(DyeItem.byColor(color), 1);
      if (!pay(p, cost)) throw new IllegalArgumentException("Missing material or dye.");
      l.setBlock(pos, after, Block.UPDATE_CLIENTS);
      if (before.getBlock() != after.getBlock() && !p.isCreative())
        refund(p, l, pos, Map.of(before.getBlock().asItem(), 1));
    }
  }

  @SubscribeEvent
  public static void dye(PlayerInteractEvent.RightClickBlock e) {
    if (e.getHand() != InteractionHand.MAIN_HAND
        || !(e.getItemStack().getItem() instanceof DyeItem dye)) return;
    var l = e.getLevel();
    var pos = e.getPos();
    var clicked = l.getBlockState(pos);
    if (!(clicked.getBlock() instanceof HybridBlocks.Surface
        || clicked.getBlock() instanceof HybridBlocks.Marking)) return;
    e.setCanceled(true);
    e.setCancellationResult(InteractionResult.sidedSuccess(l.isClientSide));
    if (e.getEntity() instanceof ServerPlayer p) {
      var tag = new CompoundTag();
      tag.putBoolean("setColor", true);
      tag.putBoolean("secondary", p.isShiftKeyDown());
      tag.putInt("color", dye.getDyeColor().getId());
      var mark = l.getBlockState(surfacePos(p.serverLevel(), pos).above());
      tag.putString(
          "pattern",
          mark.getBlock() instanceof HybridBlocks.Marking
              ? mark.getValue(HybridBlocks.PATTERN).name()
              : "SOLID");
      try {
        paint(p, pos, tag);
      } catch (RuntimeException ex) {
        message(p, ex.getMessage());
      }
    }
  }

  @SubscribeEvent
  public static void stopped(ServerStoppedEvent e) {
    for (var j : JOBS.values()) j.release();
    JOBS.clear();
    HISTORY.clear();
    LAST.clear();
  }

  public static boolean busy(UUID player) {
    return JOBS.containsKey(player);
  }
}
