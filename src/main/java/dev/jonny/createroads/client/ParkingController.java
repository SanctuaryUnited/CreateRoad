package dev.jonny.createroads.client;

import dev.jonny.createroads.*;
import dev.jonny.createroads.anchor.*;
import dev.jonny.createroads.parking.*;
import dev.jonny.createroads.road.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.BlockHitResult;

/** Parking frontage uses the Hammer, with ordinary road ports for subsequent entrances. */
public final class ParkingController {
  public static BlockPos firstPos;
  private static RoadControlPoint first;

  public static void clear() {
    first = null;
    firstPos = null;
  }

  public static boolean frontage(BlockPos pos) {
    var mc = Minecraft.getInstance();
    return mc.level != null && mc.level.getBlockState(pos).is(CreateRoads.PARKING_ANCHOR.get());
  }

  public static boolean use() {
    var mc = Minecraft.getInstance();
    net.minecraft.world.phys.HitResult candidate = mc.hitResult;
    if (!(candidate instanceof BlockHitResult hit) || !frontage(hit.getBlockPos())) {
      var eye = mc.player.getEyePosition();
      candidate =
          mc.level.clip(
              new net.minecraft.world.level.ClipContext(
                  eye,
                  eye.add(mc.player.getLookAngle().scale(96)),
                  net.minecraft.world.level.ClipContext.Block.OUTLINE,
                  net.minecraft.world.level.ClipContext.Fluid.NONE,
                  mc.player));
    }
    if (!(candidate instanceof BlockHitResult hit) || !frontage(hit.getBlockPos())) return false;
    var be = mc.level.getBlockEntity(hit.getBlockPos());
    if (!(be instanceof RoadAnchorBlockEntity a)) return true;
    for (var m : ClientRoads.MODULES.values())
      if (m.type().equals("parking")
          && m.parameters().containsValue(a.id().toString())
          && (!ParkingPlan.modern(m)
              || "root".equals(m.parameters().get("kind"))
                  && ParkingPlan.lotId(m).equals(m.roads().getFirst()))) {
        var road = ClientRoads.ROADS.get(m.roads().getFirst());
        if (road == null) return true;
        var spec = ParkingLot.spec(m);
        var direction =
            road.points()
                .getLast()
                .position()
                .sub(road.points().getFirst().position())
                .normalized();
        var back =
            new dev.jonny.createroads.math.V3(-direction.z(), 0, direction.x())
                .mul(spec.flipped() ? -1 : 1);
        var delta = back.mul(-spec.depth() / 2);
        var ap =
            ParkingPlan.modern(m)
                ? ParkingPlan.read(m, road.owner()).a().position()
                : road.points().getFirst().position().add(delta);
        var bp =
            ParkingPlan.modern(m)
                ? ParkingPlan.read(m, road.owner()).b().position()
                : road.points().getLast().position().add(delta);
        var pa =
            new RoadControlPoint(
                ap, 0, 0, 0, 1, 12, java.util.UUID.fromString(m.parameters().get("anchorA")));
        var pb =
            new RoadControlPoint(
                bp, 0, 0, 0, 1, 12, java.util.UUID.fromString(m.parameters().get("anchorB")));
        mc.setScreen(
            new ParkingScreen(
                BlockPos.containing(ap.x(), ap.y(), ap.z()),
                pa,
                BlockPos.containing(bp.x(), bp.y(), bp.z()),
                pb,
                road,
                m));
        clear();
        return true;
      }
    if (first == null) {
      first = a.point();
      firstPos = hit.getBlockPos();
      AnchorController.cancel();
      RoadController.status = "Parking front A selected. Click frontage B at the same elevation.";
      return true;
    }
    try {
      if (first.anchor().equals(a.id()))
        throw new IllegalArgumentException("Choose a different frontage B.");
      var screen = new ParkingScreen(firstPos, first, hit.getBlockPos(), a.point());
      mc.setScreen(screen);
      clear();
    } catch (IllegalArgumentException e) {
      RoadController.status = e.getMessage();
    }
    return true;
  }

  public static CompoundTag anchor(BlockPos pos, RoadControlPoint point) {
    var t = new CompoundTag();
    t.putLong("pos", pos.asLong());
    t.putUUID("id", point.anchor());
    return t;
  }
}
