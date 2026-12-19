package dev.jonny.createroads.parking;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadControlPoint;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.saveddata.SavedData;

/** Server-owned frontage ledger. Distant endpoints do not force-load chunks. */
public final class ParkingAnchors extends SavedData {
  public record Entry(UUID id, UUID owner, BlockPos pos) {
    public RoadControlPoint point() {
      return new RoadControlPoint(
          new V3(pos.getX() + .5, pos.getY(), pos.getZ() + .5), 0, 0, 0, 1, 12, id);
    }
  }

  private final Map<BlockPos, Entry> anchors = new HashMap<>();

  public static ParkingAnchors get(ServerLevel l) {
    return l.getDataStorage()
        .computeIfAbsent(
            new Factory<>(ParkingAnchors::new, ParkingAnchors::load),
            "create_roads_parking_anchors");
  }

  public static void remember(RoadAnchorBlockEntity be) {
    if (be.getLevel() instanceof ServerLevel l
        && be.getBlockState().is(CreateRoads.PARKING_ANCHOR.get())) {
      var d = get(l);
      var e = new Entry(be.id(), be.owner(), be.getBlockPos());
      if (!e.equals(d.anchors.put(e.pos(), e))) d.setDirty();
    }
  }

  public static void removed(ServerLevel l, BlockPos p) {
    if (get(l).anchors.remove(p) != null) get(l).setDirty();
  }

  public static Entry resolve(ServerPlayer p, CompoundTag t) {
    var l = p.serverLevel();
    var pos = BlockPos.of(t.getLong("pos"));
    if (l.hasChunkAt(pos)) {
      if (!l.getBlockState(pos).is(CreateRoads.PARKING_ANCHOR.get())
          || !(l.getBlockEntity(pos) instanceof RoadAnchorBlockEntity be))
        throw new IllegalArgumentException("Parking frontage anchor was removed.");
      remember(be);
    }
    var e = get(l).anchors.get(pos);
    if (e == null
        || !e.id().equals(t.getUUID("id"))
        || !e.owner().equals(p.getUUID()) && !p.hasPermissions(2))
      throw new IllegalArgumentException(
          "Parking anchor identity/ownership changed. Load old anchors once after upgrading.");
    return e;
  }

  public static ParkingAnchors load(CompoundTag t, HolderLookup.Provider r) {
    var d = new ParkingAnchors();
    for (var value : t.getList("anchors", 10)) {
      var a = (CompoundTag) value;
      var e = new Entry(a.getUUID("id"), a.getUUID("owner"), BlockPos.of(a.getLong("pos")));
      d.anchors.put(e.pos(), e);
    }
    return d;
  }

  @Override
  public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
    var list = new ListTag();
    for (var e : anchors.values()) {
      var a = new CompoundTag();
      a.putUUID("id", e.id());
      a.putUUID("owner", e.owner());
      a.putLong("pos", e.pos().asLong());
      list.add(a);
    }
    t.put("anchors", list);
    return t;
  }
}
