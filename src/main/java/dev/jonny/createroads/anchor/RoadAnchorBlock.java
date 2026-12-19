package dev.jonny.createroads.anchor;

import com.mojang.serialization.MapCodec;
import dev.jonny.createroads.CreateRoads;
import net.minecraft.core.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.shapes.*;

/** Non-ticking construction marker. Roads live independently in world saved data. */
public class RoadAnchorBlock extends BaseEntityBlock {
  public RoadAnchorBlock(Properties p) {
    super(p);
  }

  @Override
  protected MapCodec<? extends BaseEntityBlock> codec() {
    return simpleCodec(RoadAnchorBlock::new);
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos p, BlockState s) {
    return new RoadAnchorBlockEntity(p, s);
  }

  @Override
  protected RenderShape getRenderShape(BlockState s) {
    return RenderShape.INVISIBLE;
  }

  @Override
  protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
    if (c instanceof EntityCollisionContext ec
        && ec.getEntity() instanceof net.minecraft.world.entity.player.Player player) {
      for (var stack : java.util.List.of(player.getMainHandItem(), player.getOffhandItem()))
        if (stack.is(CreateRoads.TOOL.get())
            || stack.is(CreateRoads.ANCHOR_ITEM.get())
            || stack.is(CreateRoads.MAGNETIC_ANCHOR_ITEM.get())
            || stack.is(CreateRoads.PARKING_ITEM.get())
            || stack.is(CreateRoads.ROAD_WAND.get())
            || stack.is(CreateRoads.ROAD_AXE.get())
            || dev.jonny.createroads.module.DecorationEditing.wrench(stack)) return Block.box(1, 0, 1, 15, 11, 15);
    }
    return Shapes.empty();
  }

  @Override
  protected VoxelShape getCollisionShape(
      BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
    return Shapes.empty();
  }

  @Override
  protected void onRemove(
      BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
    if (!state.is(next.getBlock())
        && level instanceof net.minecraft.server.level.ServerLevel server) {
      dev.jonny.createroads.parking.ParkingAnchors.removed(server, pos);
      boolean authorized = AnchorBreaks.removed(server, pos);
      if (authorized
          && (state.is(CreateRoads.ROAD_ANCHOR.get()) || state.is(CreateRoads.MAGNETIC_ANCHOR.get())))
        dev.jonny.createroads.magnetic.MagneticNetwork.get(server).removeAt(server, pos);
    }
    super.onRemove(state, level, pos, next, moved);
  }

  @Override
  public void setPlacedBy(Level l, BlockPos p, BlockState s, LivingEntity e, ItemStack stack) {
    if (e != null && l.getBlockEntity(p) instanceof RoadAnchorBlockEntity a)
      a.placed(e.getUUID(), e.getYRot());
  }
}
