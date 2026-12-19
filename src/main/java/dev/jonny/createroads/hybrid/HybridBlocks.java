package dev.jonny.createroads.hybrid;

import dev.jonny.createroads.CreateRoads;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.*;

/** Static chunk-baked blocks. No ticking entities or per-block color entities. */
public final class HybridBlocks {
  public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);
  public static final BooleanProperty CUSTOM = BooleanProperty.create("custom");
  public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
  public static final EnumProperty<Pattern> PATTERN = EnumProperty.create("pattern", Pattern.class);

  public enum Pattern implements StringRepresentable {
    SOLID,
    EDGE_LEFT,
    EDGE_RIGHT,
    DASHED,
    DOUBLE,
    ARROW,
    LEFT,
    RIGHT,
    STRAIGHT_LEFT,
    STRAIGHT_RIGHT,
    STOP,
    CROSSWALK,
    ZEBRA,
    PARKING,
    ARROW_HEAD,
    ARROW_NECK,
    ARROW_CORNER,
    ARROW_BRANCH_LEFT,
    ARROW_BRANCH_RIGHT,
    ARROW_FORK,
    ARROW_BRANCH_THREE;

    public String getSerializedName() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  public static final Map<String, DeferredBlock<Surface>> SURFACES = new LinkedHashMap<>();
  public static final Map<String, DeferredItem<BlockItem>> ITEMS = new LinkedHashMap<>();
  public static final DeferredBlock<Marking> MARKING;
  public static final DeferredItem<BlockItem> MARKING_ITEM;
  public static final DeferredItem<Item> PREFAB, MAP;

  static {
    for (String name : List.of("asphalt", "concrete", "shoulder", "sidewalk", "curb", "median")) {
      var block = CreateRoads.BLOCKS.register("modular_" + name, () -> new Surface(name));
      SURFACES.put(name, block);
      ITEMS.put(name, CreateRoads.ITEMS.registerSimpleBlockItem(block));
    }
    MARKING = CreateRoads.BLOCKS.register("road_marking", Marking::new);
    MARKING_ITEM = CreateRoads.ITEMS.registerSimpleBlockItem(MARKING);
    PREFAB =
        CreateRoads.ITEMS.register(
            "road_prefab_tool", () -> new Item(new Item.Properties().stacksTo(1)));
    MAP = CreateRoads.ITEMS.register("road_map", () -> new Item(new Item.Properties().stacksTo(1)));
    CreateRoads.TABS.register(
        "road_blocks",
        () ->
            net.minecraft.world.item.CreativeModeTab.builder()
                .title(net.minecraft.network.chat.Component.literal("Road Blocks"))
                .icon(() -> new ItemStack(ITEMS.get("asphalt").get()))
                .displayItems((p, out) -> ITEMS.values().forEach(i -> out.accept(i.get())))
                .build());
    CreateRoads.TABS.register(
        "road_markings",
        () ->
            net.minecraft.world.item.CreativeModeTab.builder()
                .title(net.minecraft.network.chat.Component.literal("Road Markings"))
                .icon(() -> new ItemStack(MARKING_ITEM.get()))
                .displayItems(
                    (p, out) -> {
                      out.accept(MARKING_ITEM.get());
                      for (var piece : Pattern.values())
                        if (piece.ordinal() >= Pattern.ARROW_HEAD.ordinal())
                          out.accept(pieceStack(piece));
                    })
                .build());
    CreateRoads.TABS.register(
        "road_infrastructure",
        () ->
            net.minecraft.world.item.CreativeModeTab.builder()
                .title(net.minecraft.network.chat.Component.literal("Road Infrastructure"))
                .icon(() -> new ItemStack(CreateRoads.ANCHOR_ITEM.get()))
                .displayItems(
                    (p, out) -> {
                      out.accept(CreateRoads.ANCHOR_ITEM.get());
                      out.accept(CreateRoads.PARKING_ITEM.get());
                    })
                .build());
  }

  public static ItemStack pieceStack(Pattern pattern) {
    if (pattern.ordinal() < Pattern.ARROW_HEAD.ordinal())
      throw new IllegalArgumentException("Not an arrow piece");
    var stack = new ItemStack(MARKING_ITEM.get());
    stack.set(
        net.minecraft.core.component.DataComponents.BLOCK_STATE,
        new net.minecraft.world.item.component.BlockItemStateProperties(
            Map.of("pattern", pattern.getSerializedName())));
    stack.set(
        net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
        new net.minecraft.world.item.component.CustomModelData(
            pattern.ordinal() - Pattern.ARROW_HEAD.ordinal() + 1));
    stack.set(
        net.minecraft.core.component.DataComponents.CUSTOM_NAME,
        net.minecraft.network.chat.Component.translatable(
            "item.create_roads." + pattern.getSerializedName()));
    return stack;
  }

  public static void init() {}

  public static Surface surface(String name) {
    return SURFACES.getOrDefault(name, SURFACES.get("asphalt")).get();
  }

  public static DyeColor defaultColor(String family) {
    return Set.of("concrete", "sidewalk", "curb", "median").contains(family)
        ? DyeColor.LIGHT_GRAY
        : DyeColor.GRAY;
  }

  public static final class Surface extends Block {
    public final String family;

    public Surface(String family) {
      super(Properties.of().strength(2, 6).sound(SoundType.STONE));
      this.family = family;
      registerDefaultState(
          stateDefinition.any().setValue(COLOR, defaultColor(family)).setValue(CUSTOM, false));
    }

    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
      b.add(COLOR, CUSTOM);
    }

    public BlockState convert(BlockState old) {
      return defaultBlockState()
          .setValue(COLOR, old.getValue(CUSTOM) ? old.getValue(COLOR) : defaultColor(family))
          .setValue(CUSTOM, old.getValue(CUSTOM));
    }
  }

  public static final class Marking extends Block {
    public Marking() {
      super(Properties.of().strength(.1f).noCollission().noOcclusion().sound(SoundType.WOOL));
      registerDefaultState(
          stateDefinition
              .any()
              .setValue(COLOR, DyeColor.WHITE)
              .setValue(FACING, Direction.NORTH)
              .setValue(PATTERN, Pattern.SOLID));
    }

    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
      b.add(COLOR, FACING, PATTERN);
    }

    public BlockState getStateForPlacement(BlockPlaceContext c) {
      return defaultBlockState().setValue(FACING, c.getHorizontalDirection());
    }

    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
      return box(0, 0, 0, 16, .25, 16);
    }

    public boolean canSurvive(BlockState s, net.minecraft.world.level.LevelReader l, BlockPos p) {
      return l.getBlockState(p.below()).isFaceSturdy(l, p.below(), Direction.UP);
    }

    protected BlockState updateShape(
        BlockState s,
        Direction d,
        BlockState other,
        net.minecraft.world.level.LevelAccessor l,
        BlockPos p,
        BlockPos q) {
      return canSurvive(s, l, p) ? s : Blocks.AIR.defaultBlockState();
    }
  }
}
