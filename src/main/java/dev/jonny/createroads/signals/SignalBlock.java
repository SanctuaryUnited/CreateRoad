package dev.jonny.createroads.signals;

import com.mojang.serialization.MapCodec;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.anchor.PlotClaims;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public final class SignalBlock extends BaseEntityBlock {
  public enum Kind {
    HEAD, GATE, GATE_LIT, CROSSBUCK, CROSSING_BASE, CROSSING_POLE, CROSSING_EXTENDER,
    CROSSING_LIGHTS, CURB_LIGHTS, GANTRY_FOOTING, GANTRY_MAST, GANTRY_BRACKET, GANTRY_END,
    TRACK_PLAQUE, SIGNAL_LINK, TRAFFIC_BASE, TRAFFIC_POLE, TRAFFIC_ARM, TRAFFIC_HEAD, TRAFFIC_ARROW;

    public boolean gate() { return this==GATE || this==GATE_LIT; }
    public boolean rail() { return gate() || this==CROSSING_BASE || this==CROSSING_LIGHTS || this==CURB_LIGHTS; }
    public boolean railAssembly() {
      return switch (this) {
        case CROSSING_POLE, CROSSING_EXTENDER, CROSSBUCK, GANTRY_FOOTING,
            GANTRY_MAST, GANTRY_BRACKET, GANTRY_END, TRACK_PLAQUE, SIGNAL_LINK -> true;
        default -> rail();
      };
    }
    public boolean trafficAssembly() { return this==TRAFFIC_BASE || this==TRAFFIC_POLE || this==TRAFFIC_ARM
        || this==TRAFFIC_HEAD || this==TRAFFIC_ARROW; }
    public boolean active() { return rail() || this==HEAD || this==TRAFFIC_BASE || this==TRAFFIC_HEAD || this==TRAFFIC_ARROW; }
    public boolean controller() { return this==CROSSING_BASE || this==TRAFFIC_BASE; }
  }

  public enum Aspect implements StringRepresentable {
    DARK, RED, AMBER, GREEN, WARN_LEFT, WARN_RIGHT, DOWN_LEFT, DOWN_RIGHT;
    @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    boolean down() { return this == DOWN_LEFT || this == DOWN_RIGHT; }
  }

  public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
  public static final EnumProperty<Aspect> ASPECT = EnumProperty.create("aspect", Aspect.class);
  public static final BooleanProperty REVERSED = BooleanProperty.create("reversed");
  public static final IntegerProperty ARM = IntegerProperty.create("arm", 3, 12);
  private static final VoxelShape POST = Block.box(5, 0, 5, 11, 16, 11);
  private static final VoxelShape HEAD = Block.box(3, 0, 3, 13, 16, 13);

  private static final VoxelShape GANTRY = Shapes.or(Block.box(2, 0, 5, 7, 16, 11),
      Block.box(9, 0, 5, 14, 16, 11));
  private static final VoxelShape GANTRY_ROTATED = Shapes.or(Block.box(5, 0, 2, 11, 16, 7),
      Block.box(5, 0, 9, 11, 16, 14));

  private static final VoxelShape TRUSS = Shapes.or(Block.box(0,5.45,2.5,16,6.3,13.8),
      Block.box(0,6.3,2.5,16,7.1,3.5), Block.box(0,6.3,12.8,16,7.1,13.8),
      Block.box(0,14,2.5,16,15.1,3.5), Block.box(0,14,12.8,16,15.1,13.8));
  private static final VoxelShape TRUSS_ROTATED = Shapes.or(Block.box(2.5,5.45,0,13.8,6.3,16),
      Block.box(2.5,6.3,0,3.5,7.1,16), Block.box(12.8,6.3,0,13.8,7.1,16),
      Block.box(2.5,14,0,3.5,15.1,16), Block.box(12.8,14,0,13.8,15.1,16));

  private final Kind kind;
  private final MapCodec<SignalBlock> codec;

  public SignalBlock(Kind kind, Properties properties) {
    super(properties);
    this.kind = kind;
    codec = simpleCodec(props -> new SignalBlock(kind, props));
    registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
        .setValue(ASPECT, Aspect.DARK).setValue(REVERSED, false).setValue(ARM, 4));
  }

  public Kind kind() { return kind; }

  @Override protected MapCodec<SignalBlock> codec() { return codec; }
  @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

  @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(FACING, ASPECT, REVERSED, ARM);
  }

  @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
    return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
  }

  @Override protected BlockState rotate(BlockState state, Rotation rotation) {
    return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
  }

  @Override protected BlockState mirror(BlockState state, Mirror mirror) {
    return mirror == Mirror.NONE ? state
        : rotate(state, mirror.getRotation(state.getValue(FACING))).cycle(REVERSED);
  }

  @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return switch(kind) {
      case HEAD, TRAFFIC_HEAD, TRAFFIC_ARROW -> HEAD;
      case CROSSING_LIGHTS, CURB_LIGHTS -> state.getValue(FACING).getAxis()==Direction.Axis.Z
          ? Block.box(0,5,1,16,16,15) : Block.box(1,5,0,15,16,16);
      case GANTRY_FOOTING -> state.getValue(FACING).getAxis()==Direction.Axis.Z
          ? Shapes.or(Block.box(0,0,2,16,3,14), GANTRY)
          : Shapes.or(Block.box(2,0,0,14,3,16), GANTRY_ROTATED);
      case GANTRY_MAST, GANTRY_BRACKET -> state.getValue(FACING).getAxis()==Direction.Axis.Z
          ? GANTRY : GANTRY_ROTATED;
      case TRACK_PLAQUE -> POST;
      case SIGNAL_LINK -> Block.box(2,0,2,14,4,14);
      case CROSSING_EXTENDER, GANTRY_END -> state.getValue(FACING).getAxis()==Direction.Axis.Z
          ? TRUSS : TRUSS_ROTATED;
      case CROSSING_BASE, TRAFFIC_BASE -> Block.box(3,0,3,13,9,13);
      case TRAFFIC_ARM -> state.getValue(FACING).getAxis()==Direction.Axis.Z
          ? Block.box(0,10,6,16,14,10) : Block.box(6,10,0,10,14,16);
      default -> POST;
    };
  }

  @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return !kind.active() ? null : new SignalMarker(pos, state);
  }

  @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
      Level level, BlockState state, BlockEntityType<T> type) {
    return !kind.active() ? null
        : createTickerHelper(type, CreateRoads.SIGNAL_ENTITY.get(), SignalMarker::tick);
  }

  @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
      Player player, BlockHitResult hit) {
    if (!kind.active()) return InteractionResult.PASS;
    if (player instanceof ServerPlayer owner && level.getBlockEntity(pos) instanceof SignalMarker marker) {
      if (kind==Kind.CROSSING_BASE && player.isShiftKeyDown() && mayConfigure(owner,pos)) {
        marker.cycleBell(owner);
        return InteractionResult.CONSUME;
      }
      if (kind.gate() && player.isShiftKeyDown() && level.mayInteract(player, pos)) {
        try {
          var claims = PlotClaims.access(owner);
          if (claims != null) claims.require(pos, false);
          marker.manualSweep=true;
          marker.setChanged();
          level.setBlock(pos, state.cycle(REVERSED), Block.UPDATE_ALL);
        } catch (IllegalArgumentException denied) {
          owner.displayClientMessage(Component.literal(denied.getMessage()), true);
          return InteractionResult.CONSUME;
        }
      }
      owner.displayClientMessage(Component.literal(marker.link == null ? "Unlinked signal"
          : marker.link.rail() ? "Linked to railway crossing" : "Linked to road junction"), true);
    }
    return InteractionResult.sidedSuccess(level.isClientSide);
  }

  @Override protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack item,
      BlockState state,Level level,BlockPos pos,Player player,net.minecraft.world.InteractionHand hand,BlockHitResult hit) {
    if(!dev.jonny.createroads.module.DecorationEditing.wrench(item)
        || kind!=Kind.CROSSING_BASE && kind!=Kind.TRAFFIC_ARROW && !kind.gate())
      return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    if(player instanceof ServerPlayer owner && level.getBlockEntity(pos) instanceof SignalMarker marker
        && mayConfigure(owner,pos)) {
      if(kind==Kind.TRAFFIC_ARROW) {
        level.setBlock(pos,state.cycle(REVERSED),Block.UPDATE_CLIENTS);
      } else if(kind==Kind.CROSSING_BASE) {
        if(player.isShiftKeyDown()) marker.cycleSide(owner);
        else marker.previewBell(owner);
      } else if(player.isShiftKeyDown()) {
        marker.armOverride=marker.armOverride>=12?0:Math.max(3,marker.armOverride+1);
        marker.setChanged();
        if(marker.armOverride>0)level.setBlock(pos,state.setValue(ARM,marker.armOverride),Block.UPDATE_CLIENTS);
        owner.displayClientMessage(Component.literal(marker.armOverride==0?"Gate reach: Auto"
            :"Gate reach: "+marker.armOverride+" blocks"),true);
      } else {
        marker.manualSweep=false;
        marker.setChanged();
        owner.displayClientMessage(Component.literal("Gate sweep follows the crossing traffic side."),true);
      }
    }
    return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
  }

  private static boolean mayConfigure(ServerPlayer player,BlockPos pos) {
    if(!player.serverLevel().mayInteract(player,pos))return false;
    try {
      var claims=PlotClaims.access(player);
      if(claims!=null)claims.require(pos,false);
      return true;
    } catch(IllegalArgumentException denied) {
      player.displayClientMessage(Component.literal(denied.getMessage()),true);
      return false;
    }
  }

}
