package dev.jonny.createroads.road;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.collision.RoadCollisionIndex;
import dev.jonny.createroads.module.ModuleGeometryCache;
import dev.jonny.createroads.module.RoadModule;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class RoadNetwork extends SavedData {
  /** Save schema written by this build. Newer schemas are preserved read-only, never rewritten. */
  public static final int SCHEMA = 17;

  private Map<UUID, RoadSpline> roads = new LinkedHashMap<>();
  /** Raw entries this build could not load. They are written back unchanged instead of dropped. */
  private final List<CompoundTag> retainedRoads = new ArrayList<>(),
      retainedJunctions = new ArrayList<>(),
      retainedModules = new ArrayList<>();
  /** Untouched copy of a save from a newer schema; non-null makes this network read-only. */
  private CompoundTag futureSave;
  private int futureSchema;
  private Map<UUID, RoadJunction> junctions = new LinkedHashMap<>();
  private Map<UUID, RoadModule> modules = new LinkedHashMap<>();
  public final RoadGeometryCache geometry = new RoadGeometryCache();
  private final Set<UUID> dirtyRoads = new HashSet<>();
  public final RoadCollisionIndex collisions = new RoadCollisionIndex();
  public final RoadConnections.Index connections = new RoadConnections.Index();
  public final ModuleGeometryCache moduleGeometry = new ModuleGeometryCache();

  private long epoch;
  private long parentIndexEpoch = -1;
  private final Map<net.minecraft.core.BlockPos, List<RoadSpline>> parentIndex = new HashMap<>();

  public Optional<UUID> parentIdentityAt(dev.jonny.createroads.math.V3 position, UUID owner) {
    if (parentIndexEpoch != epoch) {
      parentIndex.clear();
      for (var road : roads.values())
        for (var point : road.points())
          if (point.anchored()) {
            var pos =
                net.minecraft.core.BlockPos.containing(
                    point.position().x(), point.position().y(), point.position().z());
            parentIndex.computeIfAbsent(pos, k -> new ArrayList<>()).add(road);
          }
      parentIndexEpoch = epoch;
    }
    var ids = new LinkedHashSet<UUID>();
    var pos = net.minecraft.core.BlockPos.containing(position.x(), position.y(), position.z());
    for (var road : parentIndex.getOrDefault(pos, List.of()))
      if (road.owner().equals(owner))
        for (var point : road.points())
          if (point.anchored() && point.position().distance(position) < .01)
            ids.add(point.anchor());
    return ids.size() == 1 ? Optional.of(ids.iterator().next()) : Optional.empty();
  }

  public long epoch() {
    return epoch;
  }

  public GeometryState.Input input() {
    return GeometryState.input(roads.values(), junctions.values(), modules.values());
  }

  public GeometryState.Base capture() {
    // Normal queued edits install prepared caches. Keep legacy direct API callers consistent too.
    refreshGeometry();
    return new GeometryState.Base(
        input(), geometry.copy(), moduleGeometry.copy(), collisions.copy(), connections.copy());
  }

  /** Non-null when this dimension's roads must not be edited by this build. */
  public String readOnlyReason() {
    return futureSave == null
        ? null
        : "This dimension's roads were saved by a newer Create: Roads (road schema "
            + futureSchema
            + "). Editing is disabled to protect that save; update the mod to edit roads here.";
  }

  public void install(GeometryState.Ready ready) {
    if (futureSave != null) throw new IllegalArgumentException(readOnlyReason());
    roads = new LinkedHashMap<>(ready.input().roads());
    junctions = new LinkedHashMap<>(ready.input().junctions());
    modules = new LinkedHashMap<>(ready.input().modules());
    geometry.replaceWith(ready.geometry());
    moduleGeometry.replaceWith(ready.modules());
    collisions.replaceWith(ready.collisions());
    connections.replaceWith(ready.connections());
    dirtyRoads.clear();
    epoch++;
    setDirty();
  }

  public Collection<RoadModule> modules() {
    return Collections.unmodifiableCollection(modules.values());
  }

  public void removeModule(UUID id) {
    modules.remove(id);
    moduleGeometry.invalidate();
    epoch++;
    setDirty();
  }

  public Collection<RoadSpline> roads() {
    return Collections.unmodifiableCollection(roads.values());
  }

  public Collection<RoadJunction> junctions() {
    return Collections.unmodifiableCollection(junctions.values());
  }

  public RoadSpline road(UUID id) {
    return roads.get(id);
  }

  public RoadJunction junction(UUID id) {
    return junctions.get(id);
  }

  public void put(RoadSpline road) {
    RoadSpline old = roads.put(road.id(), road);
    connections.put(road);
    if (old == null
        || !old.points().equals(road.points())
        || !old.settings().equals(road.settings())
        || !old.paint().equals(road.paint())
        || old.oneWayDirection() != road.oneWayDirection()) {
      dirtyRoads.add(road.id());
    }
    geometry.invalidate();
    moduleGeometry.invalidate();
    epoch++;
    setDirty();
  }

  public void put(RoadJunction junction) {
    junctions.put(junction.id(), junction);
    moduleGeometry.invalidate();
    geometry.invalidate();
    epoch++;
    setDirty();
  }

  public void removeRoad(UUID id) {
    roads.remove(id);
    moduleGeometry.invalidate();
    connections.remove(id);
    geometry.invalidate();
    dirtyRoads.add(id);
    collisions.remove(id);
    epoch++;
    setDirty();
  }

  public void removeJunction(UUID id) {
    junctions.remove(id);
    moduleGeometry.invalidate();
    geometry.invalidate();
    epoch++;
    setDirty();
  }

  public void refreshGeometry() {
    if (!geometry.isDirty() && dirtyRoads.isEmpty() && !moduleGeometry.isDirty()) return;
    Set<UUID> affected = new HashSet<>(geometry.refresh(roads, junctions.values()));
    affected.addAll(dirtyRoads);
    dirtyRoads.clear();
    for (UUID id : affected) {
      collisions.remove(id);
      RoadSpline road = roads.get(id);
      if (road != null) collisions.put(road, geometry.forRoad(id));
    }
    for (var patch : geometry.patches())
      if (affected.contains(patch.id()))
        collisions.put(
            patch.id(),
            dev.jonny.createroads.collision.RoadCollisionRaster.buildDeckQuads(patch.deck()));
    var changed = moduleGeometry.refresh(roads, modules.values(), geometry.patches());
    for (UUID id : changed) collisions.remove(id);
    for (var entry : moduleGeometry.entries())
      if (changed.contains(entry.module().id()))
        collisions.put(entry.module().id(), entry.mesh().collision(), entry.module().roadsideObstacle());
  }

  public void put(RoadModule module) {
    modules.put(module.id(), module);
    moduleGeometry.invalidate();
    epoch++;
    setDirty();
  }

  public static RoadNetwork get(ServerLevel level) {
    return level
        .getDataStorage()
        .computeIfAbsent(
            new SavedData.Factory<>(RoadNetwork::new, RoadNetwork::load), "create_roads_network");
  }

  public static RoadNetwork load(CompoundTag tag, HolderLookup.Provider registries) {
    RoadNetwork n = new RoadNetwork();
    int version = tag.getInt("schema");
    if (version != 1
        && version != 2
        && version != 3
        && version != 4
        && version != 5
        && version != 6
        && version != 7
        && version != 8
        && version != 9
        && version != 10
        && version != 11
        && version != 12
        && version != 13
        && version != 14
        && version != 15
        && version != 16 && version != SCHEMA) {
      if (version > SCHEMA) {
        // A newer build wrote this save. Loading it would drop fields this build does not know, and
        // the next save would make that loss permanent, so keep the original and refuse edits.
        CreateRoads.LOGGER.error(
            "Road schema {} is newer than this build supports ({}). Roads in this dimension are"
                + " loaded read-only and the original save data is kept unchanged.",
            version,
            SCHEMA);
        n.futureSave = tag.copy();
        n.futureSchema = version;
      } else CreateRoads.LOGGER.warn("Unsupported road schema {}", version);
    }
    for (Tag x : tag.getList("roads", Tag.TAG_COMPOUND))
      try {
        RoadSpline r = RoadCodec.road((CompoundTag) x);
        if (r.settings().valid() && r.points().size() >= 2) n.put(r);
        else {
          CreateRoads.LOGGER.error(
              "Road {} has settings or points this build rejects. It is kept in the save but not"
                  + " loaded.",
              r.id());
          n.retainedRoads.add(((CompoundTag) x).copy());
        }
      } catch (RuntimeException e) {
        CreateRoads.LOGGER.error("Malformed road entry kept in the save but not loaded", e);
        n.retainedRoads.add(((CompoundTag) x).copy());
      }
    for (Tag x : tag.getList("junctions", Tag.TAG_COMPOUND))
      try {
        n.put(RoadCodec.junction((CompoundTag) x));
      } catch (RuntimeException e) {
        CreateRoads.LOGGER.error("Malformed junction kept in the save but not loaded", e);
        n.retainedJunctions.add(((CompoundTag) x).copy());
      }
    for (Tag x : tag.getList("modules", Tag.TAG_COMPOUND))
      try {
        n.put(RoadCodec.module((CompoundTag) x));
      } catch (RuntimeException e) {
        CreateRoads.LOGGER.error("Malformed module kept in the save but not loaded", e);
        n.retainedModules.add(((CompoundTag) x).copy());
      }
    n.setDirty(false);
    if (!tag.getBoolean("laneStickersRetiredV1")) {
      // RoadCodec drops sticker payloads before constructing any road; all other fields survive.
      n.setDirty();
      CreateRoads.LOGGER.info(
          "Retired legacy lane stickers in this dimension; road geometry, lane markings and modules"
              + " preserved.");
    }
    if (version < 7) {
      for (var m : new ArrayList<>(n.modules.values()))
        if (m.type().equals("overpass")) {
          boolean alreadyCovered =
              n.modules.values().stream()
                  .anyMatch(
                      existing ->
                          existing.decorative()
                              && existing.roads().equals(m.roads())
                              && existing.from() <= m.from()
                              && existing.to() >= m.to()
                              && (existing.side().equals("BOTH")
                                  || existing.side().equals(m.side()))
                              && existing.decorationStyle().equals("SOLID"));
          if (alreadyCovered) continue;
          var parameters = new HashMap<String, String>();
          parameters.put("from", Double.toString(m.from()));
          parameters.put("to", Double.toString(m.to()));
          parameters.put("side", m.side());
          parameters.put("decorStyle", "SOLID");
          n.put(
              new RoadModule(
                  RoadModule.identity(m.id(), "legacy-edge"), "guardrail", m.roads(), parameters));
        }
      n.setDirty();
    }
    n.refreshGeometry();
    return n;
  }

  @Override
  public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
    if (futureSave != null) {
      for (String key : futureSave.getAllKeys()) tag.put(key, futureSave.get(key).copy());
      return tag;
    }
    tag.putInt("schema", SCHEMA);
    tag.putBoolean("laneStickersRetiredV1", true);
    ListTag rs = new ListTag(), js = new ListTag(), ms = new ListTag();
    roads.values().forEach(r -> rs.add(RoadCodec.road(r)));
    junctions.values().forEach(j -> js.add(RoadCodec.junction(j)));
    modules.values().forEach(m -> ms.add(RoadCodec.module(m)));
    retainedRoads.forEach(r -> rs.add(r.copy()));
    retainedJunctions.forEach(j -> js.add(j.copy()));
    retainedModules.forEach(m -> ms.add(m.copy()));
    tag.put("roads", rs);
    tag.put("junctions", js);
    tag.put("modules", ms);
    return tag;
  }
}
