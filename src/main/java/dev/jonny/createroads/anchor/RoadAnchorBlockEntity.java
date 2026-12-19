package dev.jonny.createroads.anchor;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.math.*;
import dev.jonny.createroads.road.RoadControlPoint;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

public final class RoadAnchorBlockEntity extends BlockEntity {
  private UUID id = UUID.randomUUID(), owner = new UUID(0, 0);
  private double yaw, referenceYaw;
  private int magneticPitch, magneticRoll;
  private boolean repairLegacyIdentity;

  public RoadAnchorBlockEntity(BlockPos p, BlockState s) {
    super(CreateRoads.ANCHOR_ENTITY.get(), p, s);
  }

  public UUID id() {
    return id;
  }

  public UUID owner() {
    return owner;
  }

  public double yaw() {
    return yaw;
  }

  public void placed(UUID owner, double yaw) {
    this.owner = owner;
    this.yaw = this.referenceYaw = Snapping.yaw(yaw, 15);
    setChanged();
    dev.jonny.createroads.parking.ParkingAnchors.remember(this);
    if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
  }

  public double referenceYaw() {
    return referenceYaw;
  }

  public void rotate(double value) {
    if (!Double.isFinite(value)) throw new IllegalArgumentException("Invalid anchor rotation.");
    yaw = Snapping.yaw(value, 15);
    setChanged();
    dev.jonny.createroads.parking.ParkingAnchors.remember(this);
    if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
  }

  public int magneticPitch() {
    return magneticPitch;
  }

  public int magneticRoll() {
    return magneticRoll;
  }

  public void adjustMagnetic(int pitch, int roll) {
    angles(yaw,magneticPitch + pitch,magneticRoll + roll);
  }

  public void angles(double yaw, int pitch, int roll) {
    this.yaw = Snapping.yaw(yaw,15);
    magneticPitch = Math.clamp(pitch,-90,90);
    magneticRoll = Math.clamp(roll,-720,720);
    dev.jonny.createroads.parking.ParkingAnchors.remember(this);
    setChanged();
    if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
  }

  public RoadControlPoint point() {
    return new RoadControlPoint(
        new V3(worldPosition.getX() + .5, worldPosition.getY(), worldPosition.getZ() + .5),
        yaw,
        Math.clamp(magneticRoll,-15,15),
        Math.tan(Math.toRadians(Math.clamp(magneticPitch,-60,60))),
        1,
        12,
        id);
  }

  @Override
  protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
    super.saveAdditional(t, r);
    t.putUUID("anchorId", id);
    t.putUUID("owner", owner);
    t.putDouble("yaw", yaw);
    t.putDouble("referenceYaw", referenceYaw);
    if (magneticPitch != 0) t.putInt("magneticPitch", magneticPitch);
    if (magneticRoll != 0) t.putInt("magneticRoll", magneticRoll);
  }

  @Override
  protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
    super.loadAdditional(t, r);
    if (t.hasUUID("anchorId")) id = t.getUUID("anchorId");
    else if (t.hasUUID("id")) id = t.getUUID("id"); // Older update tags lacked vanilla metadata.
    repairLegacyIdentity = !t.hasUUID("anchorId") && !t.hasUUID("id");
    if (t.hasUUID("owner")) owner = t.getUUID("owner");
    referenceYaw = t.contains("referenceYaw") ? t.getDouble("referenceYaw") : t.getDouble("yaw");
    yaw = Double.isFinite(t.getDouble("yaw")) ? Snapping.wrap(t.getDouble("yaw")) : 0;
    if (!Double.isFinite(referenceYaw)) referenceYaw = yaw;
    magneticPitch = Math.clamp(t.getInt("magneticPitch"), -90, 90);
    magneticRoll = Math.clamp(t.getInt("magneticRoll"), -720, 720);
  }

  @Override
  public void onLoad() {
    super.onLoad();
    repairLegacyIdentity();
    dev.jonny.createroads.parking.ParkingAnchors.remember(this);
  }

  /**
   * Full old chunk saves replaced UUID 'id' with the vanilla type string. Recover only unique owned
   * references.
   */
  public void repairLegacyIdentity() {
    if (!repairLegacyIdentity || !(level instanceof net.minecraft.server.level.ServerLevel server))
      return;
    repairLegacyIdentity = false;
    var candidate =
        dev.jonny.createroads.road.RoadNetwork.get(server)
            .parentIdentityAt(point().position(), owner);
    if (candidate.isPresent()) id = candidate.get();
    setChanged();
    level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
  }

  @Override
  public CompoundTag getUpdateTag(HolderLookup.Provider r) {
    return saveWithoutMetadata(r);
  }

  @Override
  public ClientboundBlockEntityDataPacket getUpdatePacket() {
    return ClientboundBlockEntityDataPacket.create(this);
  }
}
