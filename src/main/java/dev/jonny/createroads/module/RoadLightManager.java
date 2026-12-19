package dev.jonny.createroads.module;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.magnetic.MagneticApproach;
import dev.jonny.createroads.magnetic.MagneticDeckMesh;
import dev.jonny.createroads.magnetic.MagneticNetwork;
import dev.jonny.createroads.road.RoadNetwork;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Bounded, server-owned vanilla light nodes. Never removes or replaces terrain, fluids or player
 * lights.
 */
@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class RoadLightManager {
  public static final int WRITES_PER_TICK = 32;
  private static final Map<ServerLevel, State> STATES = new WeakHashMap<>();

  private record ChunkReady(ServerLevel level, long chunk) {}

  private static final Queue<ChunkReady> CHUNKS = new ConcurrentLinkedQueue<>();

  private static final class State {
    long epoch = -1;
    long magneticEpoch = -1;
    boolean streetlightsOn;
    Set<UUID> streetlights = Set.of();
    final Set<Long> streetlightNodes = new HashSet<>();
    final Map<UUID, List<RoadLightMeshBuilder.Light>> plans = new HashMap<>();
    final Map<Long, Map<UUID, Integer>> references = new HashMap<>();
    final Map<Long, Set<Long>> byChunk = new HashMap<>();
    final Set<Long> pending = new LinkedHashSet<>();
  }

  public static final class Ownership extends SavedData {
    // Original air variant + last level. Only matching owned nodes may be removed.
    final Map<Long, Integer> nodes = new HashMap<>();

    static Ownership get(ServerLevel level) {
      return level
          .getDataStorage()
          .computeIfAbsent(
              new Factory<>(Ownership::new, Ownership::load), "create_roads_light_nodes");
    }

    static Ownership load(CompoundTag tag, HolderLookup.Provider provider) {
      var data = new Ownership();
      for (var value : tag.getList("nodes", 10)) {
        var n = (CompoundTag) value;
        data.nodes.put(n.getLong("pos"), n.getInt("state"));
      }
      return data;
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
      tag.putInt("schema", 1);
      var list = new ListTag();
      nodes.forEach(
          (pos, state) -> {
            var n = new CompoundTag();
            n.putLong("pos", pos);
            n.putInt("state", state);
            list.add(n);
          });
      tag.put("nodes", list);
      return tag;
    }
  }

  @SubscribeEvent
  public static void chunk(ChunkEvent.Load event) {
    if (event.getLevel() instanceof ServerLevel level)
      CHUNKS.add(new ChunkReady(level, event.getChunk().getPos().toLong()));
  }

  @SubscribeEvent
  public static void excavated(BlockEvent.BreakEvent event) {
    if (event.getLevel() instanceof ServerLevel level) {
      var state = STATES.get(level);
      if (state != null && state.references.containsKey(event.getPos().asLong()))
        state.pending.add(event.getPos().asLong());
    }
  }

  @SubscribeEvent
  public static void stopped(ServerStoppedEvent event) {
    STATES.clear();
    CHUNKS.clear();
  }

  @SubscribeEvent
  public static void tick(ServerTickEvent.Post event) {
    for (var level : event.getServer().getAllLevels()) reconcile(level);
    for (int i = 0; i < 8; i++) {
      var loaded = CHUNKS.poll();
      if (loaded == null) break;
      var state = STATES.get(loaded.level());
      if (state != null) state.pending.addAll(state.byChunk.getOrDefault(loaded.chunk(), Set.of()));
    }
  }

  private static long chunkKey(long pos) {
    return net.minecraft.world.level.ChunkPos.asLong(
        BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4);
  }

  public static void reconcile(ServerLevel level) {
    var state = STATES.computeIfAbsent(level, k -> new State());
    var net = RoadNetwork.get(level);
    var owned = Ownership.get(level);
    long magneticEpoch=MagneticNetwork.routingRevision(level);
    if (state.epoch != net.epoch() || state.magneticEpoch != magneticEpoch) {
      net.refreshGeometry();
      var next = new HashMap<UUID, List<RoadLightMeshBuilder.Light>>();
      var scheduled = new HashSet<UUID>();
      for (var entry : net.moduleGeometry.entries()) {
        if (!entry.module().lighting() && !entry.module().deckLights()) continue;
        UUID id = entry.module().id();
        next.put(id, entry.mesh().lights());
        if (entry.module().type().equals("street_light") && !entry.module().lightMode().equals("ALWAYS"))
          scheduled.add(id);
      }
      for(var track:MagneticNetwork.tracks(level)) {
        if(track.style.decorations().stream().noneMatch(m->m.type().equals("street_light")))continue;
        var approach=MagneticApproach.resolve(track,net.roads(),net.modules());
        UUID id = RoadModule.identity(track.id,"magnetic-light-nodes");
        scheduled.add(id);
        next.put(id,
            MagneticDeckMesh.streetLights(track,MagneticNetwork.exits(level,track),
                MagneticNetwork.junctionDecks(level,track),approach));
      }
      var changed = new HashSet<>(state.plans.keySet());
      changed.addAll(next.keySet());
      for (var id : changed) {
        var before = state.plans.get(id);
        var after = next.get(id);
        if (before == after) continue;
        if (before != null)
          for (var light : before) {
            long pos =
                BlockPos.containing(
                        light.position().x(), light.position().y(), light.position().z())
                    .asLong();
            var refs = state.references.get(pos);
            if (refs != null) {
              refs.remove(id);
              if (refs.isEmpty()) state.references.remove(pos);
            }
            state.pending.add(pos);
          }
        if (after != null)
          for (var light : after) {
            long pos =
                BlockPos.containing(
                        light.position().x(), light.position().y(), light.position().z())
                    .asLong();
            state
                .references
                .computeIfAbsent(pos, k -> new HashMap<>())
                .merge(id, light.level(), Math::max);
            state.pending.add(pos);
          }
      }
      state.plans.clear();
      state.plans.putAll(next);
      state.streetlights = Set.copyOf(scheduled);
      state.streetlightNodes.clear();
      state.references.forEach((pos, refs) -> {
        if (refs.keySet().stream().anyMatch(scheduled::contains)) state.streetlightNodes.add(pos);
      });
      state.epoch = net.epoch();
      state.magneticEpoch = magneticEpoch;
      if (state.byChunk.isEmpty()) state.pending.addAll(owned.nodes.keySet());
      state.byChunk.clear();
      for (long pos : state.references.keySet())
        state.byChunk.computeIfAbsent(chunkKey(pos), k -> new HashSet<>()).add(pos);
      for (long pos : owned.nodes.keySet())
        state.byChunk.computeIfAbsent(chunkKey(pos), k -> new HashSet<>()).add(pos);
    }
    boolean streetlightsOn = StreetlightSchedule.illuminated(level);
    if (state.streetlightsOn != streetlightsOn) {
      state.streetlightsOn = streetlightsOn;
      state.pending.addAll(state.streetlightNodes);
    }
    var iterator = state.pending.iterator();
    int writes = 0;
    while (iterator.hasNext() && writes++ < WRITES_PER_TICK) {
      long packed = iterator.next();
      iterator.remove();
      var pos = BlockPos.of(packed);
      if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) continue;
      int desired =
          state.references.getOrDefault(packed, Map.of()).entrySet().stream()
              .filter(ref -> streetlightsOn || !state.streetlights.contains(ref.getKey()))
              .mapToInt(Map.Entry::getValue)
              .max()
              .orElse(0);
      var block = level.getBlockState(pos);
      Integer ownership = owned.nodes.get(packed);
      if (ownership != null
          && (!block.is(Blocks.LIGHT) || block.getValue(LightBlock.LEVEL) != (ownership & 15))) {
        owned.nodes.remove(packed);
        owned.setDirty();
        ownership = null;
      }
      if (desired > 0) {
        if (ownership == null && !block.isAir()) continue;
        int air =
            ownership == null
                ? (block.is(Blocks.CAVE_AIR) ? 1 : block.is(Blocks.VOID_AIR) ? 2 : 0)
                : (ownership >> 4);
        if (!block.is(Blocks.LIGHT) || block.getValue(LightBlock.LEVEL) != desired)
          level.setBlock(
              pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, desired), 3);
        int stored = (air << 4) | desired;
        if (!Objects.equals(ownership, stored)) {
          owned.nodes.put(packed, stored);
          owned.setDirty();
        }
      } else if (ownership != null) {
        var air =
            (ownership >> 4) == 1
                ? Blocks.CAVE_AIR
                : (ownership >> 4) == 2 ? Blocks.VOID_AIR : Blocks.AIR;
        level.setBlock(pos, air.defaultBlockState(), 3);
        owned.nodes.remove(packed);
        owned.setDirty();
        var indexed = state.byChunk.get(chunkKey(packed));
        if (indexed != null && !state.references.containsKey(packed)) indexed.remove(packed);
      }
    }
  }
}
