package dev.jonny.createroads.magnetic;

import com.mojang.serialization.MapCodec;
import dev.jonny.createroads.anchor.RoadAnchorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Block;

/** The normal construction marker with a mount direction on all six faces. */
public final class MagneticAnchorBlock extends RoadAnchorBlock {
  public static final net.minecraft.world.level.block.state.properties.BooleanProperty MAGNETIC =
      net.minecraft.world.level.block.state.properties.BooleanProperty.create("magnetic");

  public static boolean magnetic(BlockState state) {
    return state.is(dev.jonny.createroads.CreateRoads.MAGNETIC_ANCHOR.get())
        || state.hasProperty(MAGNETIC) && state.getValue(MAGNETIC);
  }

  public MagneticAnchorBlock(Properties properties) {
    super(properties);
    registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.FACING, Direction.UP).setValue(MAGNETIC,false));
  }

  @Override
  protected MapCodec<MagneticAnchorBlock> codec() {
    return simpleCodec(MagneticAnchorBlock::new);
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(BlockStateProperties.FACING,MAGNETIC);
  }

  @Override
  public BlockState getStateForPlacement(BlockPlaceContext context) {
    return defaultBlockState().setValue(BlockStateProperties.FACING, context.getClickedFace())
        .setValue(MAGNETIC,context.getClickedFace() != Direction.UP);
  }

  @Override
  protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    var shape = super.getShape(state, level, pos, context);
    if (shape.isEmpty()) return shape;
    return switch (state.getValue(BlockStateProperties.FACING)) {
      case UP -> shape;
      case DOWN -> box(1, 5, 1, 15, 16, 15);
      case EAST -> box(0, 1, 1, 11, 15, 15);
      case WEST -> box(5, 1, 1, 16, 15, 15);
      case SOUTH -> box(1, 1, 0, 15, 15, 11);
      case NORTH -> box(1, 1, 5, 15, 15, 16);
    };
  }

}
