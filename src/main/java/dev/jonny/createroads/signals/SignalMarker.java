package dev.jonny.createroads.signals;

import dev.jonny.createroads.CreateRoads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class SignalMarker extends BlockEntity {
  private float previous, angle = 86;
  private boolean initialized;
  Signals.Link link;
  SignalMarker controller;
  boolean manualSweep;
  int armOverride;

  enum Bell {
    LOW("Low Bell",16,.50F), FAST("Fast Bell",8,.84F);
    final String label;
    final int interval;
    final float pitch;
    Bell(String label,int interval,float pitch) { this.label=label; this.interval=interval; this.pitch=pitch; }
  }

  enum Handedness { AUTO, LEFT, RIGHT }
  Bell bell=Bell.LOW;
  Handedness side=Handedness.AUTO;

  SignalBlock.Kind kind() { return ((SignalBlock)getBlockState().getBlock()).kind(); }

  void cycleBell(ServerPlayer player) {
    bell=bell==Bell.LOW?Bell.FAST:Bell.LOW;
    setChanged();
    previewBell(player);
  }

  void previewBell(ServerPlayer player) {
    player.displayClientMessage(Component.literal("Crossing bell: "+bell.label),true);
    player.serverLevel().playSound(null,worldPosition,SoundEvents.NOTE_BLOCK_BELL.value(),SoundSource.BLOCKS,.82F,bell.pitch);
  }

  void cycleSide(ServerPlayer player) {
    side=switch(side) { case AUTO -> Handedness.LEFT; case LEFT -> Handedness.RIGHT; case RIGHT -> Handedness.AUTO; };
    setChanged();
    player.displayClientMessage(Component.literal("Crossing traffic side: "+side),true);
  }

  @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registry) {
    super.saveAdditional(tag,registry);
    tag.putBoolean("fastBell",bell==Bell.FAST);
    tag.putString("trafficSide",side.name());
    tag.putInt("armOverride",armOverride);
    tag.putBoolean("manualSweep",manualSweep);
  }

  @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registry) {
    super.loadAdditional(tag,registry);
    bell=tag.getBoolean("fastBell")?Bell.FAST:Bell.LOW;
    side=switch(tag.getString("trafficSide")) {
      case "LEFT" -> Handedness.LEFT;
      case "RIGHT" -> Handedness.RIGHT;
      default -> Handedness.AUTO;
    };
    armOverride=tag.getInt("armOverride");
    if(armOverride<3 || armOverride>12)armOverride=0;
    manualSweep=tag.getBoolean("manualSweep");
  }

  public SignalMarker(BlockPos pos, BlockState state) {
    super(CreateRoads.SIGNAL_ENTITY.get(), pos, state);
  }

  static void tick(Level level, BlockPos pos, BlockState state, SignalMarker marker) {
    if (level instanceof ServerLevel server) {
      Signals.touch(server, marker);
      return;
    }
    float target = state.getValue(SignalBlock.ASPECT).down() ? 0 : 86;
    if (!marker.initialized) {
      marker.angle = target;
      marker.initialized = true;
    }
    marker.previous = marker.angle;
    marker.angle += Math.clamp(target - marker.angle, -5, 5);
  }

  public float armAngle(float partialTick) {
    return previous + (angle - previous) * partialTick;
  }
}
