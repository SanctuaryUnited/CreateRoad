package dev.jonny.createroads.hybrid;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Separate additive data: never rewrites legacy spline records. */
public final class HybridWorldData extends SavedData {
  public record Section(UUID id, UUID owner, BlockPos origin, PrefabPlan.Spec spec) {}

  public final Map<UUID, Section> sections = new LinkedHashMap<>();
  public final Map<UUID, dev.jonny.createroads.math.V3> adapters = new LinkedHashMap<>();

  public static HybridWorldData get(ServerLevel l) {
    return l.getDataStorage()
        .computeIfAbsent(
            new Factory<>(HybridWorldData::new, HybridWorldData::load), "create_roads_hybrid");
  }

  public static HybridWorldData load(CompoundTag t, HolderLookup.Provider p) {
    var d = new HybridWorldData();
    for (var value : t.getList("sections", 10)) {
      var q = (CompoundTag) value;
      try {
        var s =
            new Section(
                q.getUUID("id"),
                q.getUUID("owner"),
                BlockPos.of(q.getLong("origin")),
                PrefabPlan.Spec.load(q.getCompound("spec")));
        d.sections.put(s.id, s);
      } catch (RuntimeException ex) {
        dev.jonny.createroads.CreateRoads.LOGGER.warn("Skipped malformed hybrid section", ex);
      }
    }
    for (var value : t.getList("adapters", 10)) {
      var q = (CompoundTag) value;
      d.adapters.put(
          q.getUUID("road"),
          new dev.jonny.createroads.math.V3(q.getDouble("x"), q.getDouble("y"), q.getDouble("z")));
    }
    return d;
  }

  public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
    t.putInt("version", 1);
    var list = new ListTag();
    for (var s : sections.values()) {
      var q = new CompoundTag();
      q.putUUID("id", s.id);
      q.putUUID("owner", s.owner);
      q.putLong("origin", s.origin.asLong());
      q.put("spec", s.spec.save());
      list.add(q);
    }
    t.put("sections", list);
    var adaptersTag = new ListTag();
    adapters.forEach(
        (id, v) -> {
          var q = new CompoundTag();
          q.putUUID("road", id);
          q.putDouble("x", v.x());
          q.putDouble("y", v.y());
          q.putDouble("z", v.z());
          adaptersTag.add(q);
        });
    t.put("adapters", adaptersTag);
    return t;
  }
}
