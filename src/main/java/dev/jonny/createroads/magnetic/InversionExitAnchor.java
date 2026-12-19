package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.PlotClaims;
import dev.jonny.createroads.anchor.RoadAnchorBlockEntity;
import dev.jonny.createroads.parking.ParkingAnchors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Block entity data owned by the inversion creation edit and its history. */
record InversionExitAnchor(MagneticTrack.Port port, BlockState previous, CompoundTag data) {
  private static final int UPDATE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

  static void requireSpace(ServerPlayer player, MagneticTrack.Port port) {
    requirePermission(player,port,false);
    var level = player.serverLevel();
    if (!level.getBlockState(port.anchor()).isAir() || level.getBlockEntity(port.anchor()) != null)
      throw new IllegalArgumentException("Anchor B is blocked at " + port.anchor().toShortString()
          + ". Clear that block or adjust the inversion.");
  }

  private static void requirePermission(ServerPlayer player, MagneticTrack.Port port, boolean breaking) {
    var level = player.serverLevel();
    var pos = port.anchor();
    if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos))
      throw new IllegalArgumentException("Anchor B must be in a loaded area within the world limits.");
    if (!level.mayInteract(player,pos) || !player.mayUseItemAt(pos,port.mount(),player.getMainHandItem()))
      throw new IllegalArgumentException("Anchor B is in a protected area.");
    var claims = PlotClaims.access(player);
    if (claims != null) claims.require(pos,breaking);
  }

  static InversionExitAnchor place(ServerPlayer player, MagneticTrack.Port port, InversionExitAnchor history) {
    requireSpace(player,port);
    var level = player.serverLevel();
    var pos = port.anchor();
    var previous = level.getBlockState(pos);
    if (history != null && !previous.equals(history.previous))
      throw new IllegalArgumentException("Anchor B's position changed after undo.");
    var state = CreateRoads.ROAD_ANCHOR.get().defaultBlockState()
        .setValue(MagneticAnchorBlock.MAGNETIC,true)
        .setValue(BlockStateProperties.FACING,port.mount());
    var snapshot = BlockSnapshot.create(level.dimension(),level,pos);
    if (!level.setBlock(pos,state,Block.UPDATE_KNOWN_SHAPE))
      throw new IllegalArgumentException("Could not place Anchor B.");
    try {
      if (!(level.getBlockEntity(pos) instanceof RoadAnchorBlockEntity anchor)
          || EventHooks.onBlockPlace(player,snapshot,port.mount()))
        throw new IllegalArgumentException("Permission to place Anchor B was denied.");
      if (level.getBlockEntity(pos) != anchor || !level.getBlockState(pos).equals(state))
        throw new IllegalArgumentException("Anchor B changed during placement.");
      if (history == null) anchor.placed(player.getUUID(),port.yaw());
      else {
        anchor.loadWithComponents(history.data.copy(),level.registryAccess());
        anchor.setChanged();
        ParkingAnchors.remember(anchor);
        level.sendBlockUpdated(pos,previous,state,Block.UPDATE_CLIENTS);
      }
      return new InversionExitAnchor(port,previous,anchor.saveWithoutMetadata(level.registryAccess()));
    } catch (RuntimeException failure) {
      if (level.getBlockState(pos).equals(state)) level.setBlock(pos,previous,UPDATE);
      throw failure;
    }
  }

  void checkRemoval(ServerPlayer player) {
    requirePermission(player,port,true);
    var level = player.serverLevel();
    var pos = port.anchor();
    if (!matches(player))
      throw new IllegalArgumentException("The generated Anchor B changed after construction.");
    if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level,pos,level.getBlockState(pos),player)).isCanceled())
      throw new IllegalArgumentException("Permission to remove Anchor B was denied.");
    if (!matches(player))
      throw new IllegalArgumentException("Anchor B changed during undo.");
  }

  private boolean matches(ServerPlayer player) {
    return player.serverLevel().getBlockEntity(port.anchor()) instanceof RoadAnchorBlockEntity marker
        && marker.id().equals(data.getUUID("anchorId"))
        && MagneticTrack.Port.of(marker).equals(port)
        && marker.owner().equals(data.getUUID("owner"));
  }

  void remove(ServerPlayer player) {
    if (matches(player)) player.serverLevel().setBlock(port.anchor(),previous,UPDATE);
  }
}
