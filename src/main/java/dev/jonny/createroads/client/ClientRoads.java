package dev.jonny.createroads.client;

import dev.jonny.createroads.collision.*;
import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

public final class ClientRoads {
  public static final Map<UUID, RoadSpline> ROADS = new LinkedHashMap<>();
  public static final Map<UUID, RoadJunction> JUNCTIONS = new HashMap<>();
  public static final RoadConnections.Index CONNECTIONS = new RoadConnections.Index();
  public static final RoadGeometryCache GEOMETRY = new RoadGeometryCache();
  public static final RoadCollisionIndex COLLISIONS = new RoadCollisionIndex();
  public static long generation;
  static long visibleRevision;

  public static long visibleRoadRevision() { return visibleRevision; }
  public static final Map<UUID, RoadSpline> VISIBLE_ROADS = new LinkedHashMap<>();
  private static GeometryState.Input visibleInput =
      GeometryState.input(List.of(), List.of(), List.of());
  private static final LatestGeometry<GeometryState.Ready> WORK =
      new LatestGeometry<>(GeometryWorkers.CLIENT);
  private static boolean dirty;

  public static boolean rebuilding() {
    return dirty || WORK.busy();
  }

  public static final Map<UUID, RoadModule> MODULES = new LinkedHashMap<>();
  public static final ModuleGeometryCache MODULE_GEOMETRY = new ModuleGeometryCache();

  private static long parkingGeneration = -1;
  private static Set<UUID> parkingRoads = Set.of();

  public static boolean parkingRoad(UUID id) {
    if (parkingGeneration != generation) {
      var ids = new HashSet<UUID>();
      for (var m : MODULES.values()) if (m.type().equals("parking")) ids.addAll(m.roads());
      parkingRoads = Set.copyOf(ids);
      parkingGeneration = generation;
    }
    return parkingRoads.contains(id);
  }

  public static void clear() {
    generation++;
    visibleRevision++;
    FourTools.clear();
    PavementRoller.clear();
    EditorPreview.clearPreview();
    WORK.clear();
    dirty = false;
    VISIBLE_ROADS.clear();
    visibleInput = GeometryState.input(List.of(), List.of(), List.of());
    ROADS.clear();
    MODULES.clear();
    MODULE_GEOMETRY.clear();
    CONNECTIONS.clear();
    JUNCTIONS.clear();
    COLLISIONS.clear();
    GEOMETRY.clear();
    CONNECTIONS.clear();
    RoadCollisionAccess.clearClient();
    RoadRenderer.clear();
  }

  public static void refreshGeometry() {
    if (dirty) {
      dirty = false;
      var input = GeometryState.input(ROADS.values(), JUNCTIONS.values(), MODULES.values());
      var base =
          new GeometryState.Base(
              visibleInput,
              GEOMETRY.copy(),
              MODULE_GEOMETRY.copy(),
              COLLISIONS.copy(),
              CONNECTIONS.copy());
      WORK.request(() -> GeometryState.build(base, input));
    }
    try {
      var ready = WORK.poll();
      if (ready == null) return;
      var previous = visibleInput;
      var oldGeometry = GEOMETRY.copy();
      RoadRenderer.geometryUpdate(ready, oldGeometry);
      GEOMETRY.replaceWith(ready.geometry());
      MODULE_GEOMETRY.replaceWith(ready.modules());
      COLLISIONS.replaceWith(ready.collisions());
      CONNECTIONS.replaceWith(ready.connections());
      visibleInput = ready.input();
      VISIBLE_ROADS.clear();
      VISIBLE_ROADS.putAll(ready.input().roads());
      visibleRevision++;
      Set<UUID> active = new HashSet<>(VISIBLE_ROADS.keySet());
      GEOMETRY.patches().forEach(p -> active.add(p.id()));
      MODULE_GEOMETRY
          .entries()
          .forEach(
              m -> {
                active.add(m.module().id());
                active.add(RoadAttachments.emissionId(m.module().id()));
              });
      for (UUID id : ready.affected()) {
        var before = previous.roads().get(id);
        var after = ready.input().roads().get(id);
        if (before != null || after != null) {
          if (after == null) {
            RoadRenderer.remove(id);
            RoadRenderer.remove(RoadRenderer.paintId(id));
          } else {
            RoadRenderer.invalidate(RoadRenderer.paintId(id));
            var a = oldGeometry.forRoad(id);
            var b = GEOMETRY.forRoad(id);
            boolean boundary = a.size() != b.size();
            if (!boundary)
              for (int i = 0; i < a.size(); i++)
                if (!a.get(i).sameBoundary(b.get(i))) {
                  boundary = true;
                  break;
                }
            if (boundary || !RoadMeshBuilder.sameSurface(before, after))
              RoadRenderer.invalidate(id);
          }
        } else if (active.contains(id)) {
          RoadRenderer.invalidate(id);
          RoadRenderer.invalidate(RoadAttachments.emissionId(id));
        } else {
          RoadRenderer.remove(id);
          RoadRenderer.remove(RoadAttachments.emissionId(id));
        }
      }
    } catch (RuntimeException failure) {
      dev.jonny.createroads.CreateRoads.LOGGER.error(
          "Client road geometry failed; retaining previous scene", failure);
      RoadController.status = "Road geometry failed; previous scene retained.";
    }
  }

  public static void receive(CompoundTag tag) {
    if (tag.getString("op").equals("vegetation")) {
      VegetationConfirmScreen.receive(tag);
      return;
    }

    var mc = Minecraft.getInstance();
    if (mc.level == null
        || !mc.level.dimension().location().toString().equals(tag.getString("dimension"))) return;
    switch (tag.getString("type")) {
      case "batch" -> {
        for (var value : tag.getList("changes", 10)) {
          CompoundTag part = ((CompoundTag) value).copy();
          if (part.getString("type").equals("batch")) continue;
          part.putString("dimension", tag.getString("dimension"));
          receive(part);
        }
      }
      case "jobProgress" -> RoadController.jobMessage(tag, false);
      case "jobResult" -> RoadController.jobMessage(tag, true);
      case "progress" -> RoadController.status = tag.getString("message");
      case "reset" -> {
        clear();
        RoadCollisionAccess.attach(mc.level, COLLISIONS);
      }
      case "road" -> {
        generation++;
        RoadSpline r = RoadCodec.road(tag.getCompound("road"));
        ROADS.put(r.id(), r);
        MODULE_GEOMETRY.invalidate();
        GEOMETRY.invalidate();
        dirty = true;
      }
      case "junction" -> {
        generation++;
        var j = RoadCodec.junction(tag.getCompound("junction"));
        JUNCTIONS.put(j.id(), j);
        GEOMETRY.invalidate();
        dirty = true;
      }
      case "remove" -> {
        generation++;
        UUID id = tag.getUUID("id");
        ROADS.remove(id);
        MODULE_GEOMETRY.invalidate();
        CONNECTIONS.remove(id);
        GEOMETRY.invalidate();
        dirty = true;
      }
      case "removeJunction" -> {
        generation++;
        JUNCTIONS.remove(tag.getUUID("id"));
        GEOMETRY.invalidate();
        dirty = true;
      }
      case "module" -> {
        generation++;
        var m = RoadCodec.module(tag.getCompound("module"));
        MODULES.put(m.id(), m);
        MODULE_GEOMETRY.invalidate();
        dirty = true;
      }
      case "removeModule" -> {
        generation++;
        MODULES.remove(tag.getUUID("id"));
        MODULE_GEOMETRY.invalidate();
        dirty = true;
      }
      case "result" -> RoadController.result(tag.getBoolean("ok"), tag.getString("message"));
      default -> {}
    }
  }
}
