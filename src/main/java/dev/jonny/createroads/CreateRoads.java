package dev.jonny.createroads;

import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.traffic.TrafficBlock;

import com.mojang.logging.LogUtils;
import dev.jonny.createroads.network.RoadPackets;
import dev.jonny.createroads.signals.SignalBlock;
import dev.jonny.createroads.signals.SignalMarker;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.*;
import org.slf4j.Logger;

@Mod(CreateRoads.MOD_ID)
public final class CreateRoads {
  public static final String MOD_ID = "create_roads";
  public static final Logger LOGGER = LogUtils.getLogger();
  public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
  public static final DeferredBlock<dev.jonny.createroads.anchor.RoadAnchorBlock> ROAD_ANCHOR =
      BLOCKS.register(
          "road_anchor",
          () ->
              new dev.jonny.createroads.magnetic.MagneticAnchorBlock(
                  net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                      .strength(1)
                      .noOcclusion()));
  public static final DeferredBlock<dev.jonny.createroads.magnetic.MagneticAnchorBlock>
      MAGNETIC_ANCHOR = BLOCKS.register("magnetic_anchor",
          () -> new dev.jonny.createroads.magnetic.MagneticAnchorBlock(
              net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                  .strength(1).noOcclusion()));
  public static final DeferredBlock<dev.jonny.createroads.anchor.RoadAnchorBlock> PARKING_ANCHOR =
      BLOCKS.register(
          "parking_lot_anchor",
          () ->
              new dev.jonny.createroads.anchor.RoadAnchorBlock(
                  net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                      .strength(1)
                      .noOcclusion()));
  public static final DeferredBlock<net.minecraft.world.level.block.Block> PARKING_SUBANCHOR =
      BLOCKS.registerSimpleBlock(
          "parking_aisle_subanchor",
          net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
              .noCollission()
              .noOcclusion());
  public static final DeferredBlock<net.minecraft.world.level.block.Block> ROAD_SUBANCHOR =
      BLOCKS.registerSimpleBlock(
          "road_subanchor",
          net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
              .noCollission()
              .noOcclusion());
  public static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>>
      BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
  public static final java.util.function.Supplier<
          net.minecraft.world.level.block.entity.BlockEntityType<
              dev.jonny.createroads.anchor.RoadAnchorBlockEntity>>
      ANCHOR_ENTITY =
          BLOCK_ENTITIES.register(
              "road_anchor",
              () ->
                  net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                          dev.jonny.createroads.anchor.RoadAnchorBlockEntity::new,
                          ROAD_ANCHOR.get(),
                          MAGNETIC_ANCHOR.get(),
                          PARKING_ANCHOR.get())
                      .build(null));
  public static final DeferredBlock<SignalBlock> TRAFFIC_LIGHT = signal("traffic_light", SignalBlock.Kind.HEAD);
  public static final DeferredBlock<SignalBlock> RAILWAY_GATE = signal("railway_gate", SignalBlock.Kind.GATE);
  public static final DeferredBlock<SignalBlock> RAILWAY_CROSSBUCK = signal("railway_crossbuck", SignalBlock.Kind.CROSSBUCK);
  public static final DeferredBlock<SignalBlock> CROSSING_GATE_UNLIT =
      signal("crossing_gate_unlit", SignalBlock.Kind.GATE);
  public static final DeferredBlock<SignalBlock> RAILWAY_GATE_LIT = signal("railway_gate_lit", SignalBlock.Kind.GATE_LIT);
  public static final DeferredBlock<SignalBlock> CROSSING_BASE = signal("crossing_pole_base", SignalBlock.Kind.CROSSING_BASE);
  public static final DeferredBlock<SignalBlock> CROSSING_POLE = signal("crossing_pole", SignalBlock.Kind.CROSSING_POLE);
  public static final DeferredBlock<SignalBlock> CROSSING_EXTENDER = signal("crossing_hood_extender", SignalBlock.Kind.CROSSING_EXTENDER);
  public static final DeferredBlock<SignalBlock> CROSSING_LIGHTS = signal("roof_crossing_lights", SignalBlock.Kind.CROSSING_LIGHTS);
  public static final DeferredBlock<SignalBlock> GANTRY_FOOTING =
      signal("crossing_gantry_footing", SignalBlock.Kind.GANTRY_FOOTING);
  public static final DeferredBlock<SignalBlock> GANTRY_MAST =
      signal("crossing_gantry_mast", SignalBlock.Kind.GANTRY_MAST);
  public static final DeferredBlock<SignalBlock> GANTRY_BRACKET =
      signal("crossing_gantry_bracket", SignalBlock.Kind.GANTRY_BRACKET);
  public static final DeferredBlock<SignalBlock> GANTRY_END =
      signal("crossing_gantry_end", SignalBlock.Kind.GANTRY_END);
  public static final DeferredBlock<SignalBlock> CURB_LIGHTS =
      signal("crossing_curb_lights", SignalBlock.Kind.CURB_LIGHTS);
  public static final DeferredBlock<SignalBlock> TRACK_PLAQUE =
      signal("crossing_two_track_plaque", SignalBlock.Kind.TRACK_PLAQUE);
  public static final DeferredBlock<SignalBlock> SIGNAL_LINK =
      signal("crossing_signal_link", SignalBlock.Kind.SIGNAL_LINK);
  public static final DeferredBlock<SignalBlock> TRAFFIC_BASE = signal("traffic_controller_base", SignalBlock.Kind.TRAFFIC_BASE);
  public static final DeferredBlock<SignalBlock> TRAFFIC_POLE = signal("traffic_signal_pole", SignalBlock.Kind.TRAFFIC_POLE);
  public static final DeferredBlock<SignalBlock> TRAFFIC_ARM = signal("traffic_mast_arm", SignalBlock.Kind.TRAFFIC_ARM);
  public static final DeferredBlock<SignalBlock> TRAFFIC_HEAD = signal("traffic_signal_head", SignalBlock.Kind.TRAFFIC_HEAD);
  public static final DeferredBlock<SignalBlock> TRAFFIC_ARROW = signal("traffic_turn_arrow", SignalBlock.Kind.TRAFFIC_ARROW);
  public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<SignalMarker>>
      SIGNAL_ENTITY = BLOCK_ENTITIES.register("road_signal",
          () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
              SignalMarker::new, TRAFFIC_LIGHT.get(), RAILWAY_GATE.get(), RAILWAY_GATE_LIT.get(), CROSSING_GATE_UNLIT.get(),
              CROSSING_BASE.get(), CROSSING_LIGHTS.get(), CURB_LIGHTS.get(), TRAFFIC_BASE.get(), TRAFFIC_HEAD.get(),
              TRAFFIC_ARROW.get()).build(null));

  private static DeferredBlock<SignalBlock> signal(String name, SignalBlock.Kind kind) {
    return BLOCKS.register(name, () -> new SignalBlock(kind, BlockBehaviour.Properties.of()
        .strength(1.5F).noOcclusion()
        .lightLevel(state -> kind.controller() || state.getValue(SignalBlock.ASPECT) == SignalBlock.Aspect.DARK ? 0 : 7)));
  }

  public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
  public static final DeferredItem<BlockItem> TRAFFIC_LIGHT_ITEM = ITEMS.registerSimpleBlockItem(TRAFFIC_LIGHT);
  public static final DeferredItem<BlockItem> RAILWAY_GATE_ITEM = ITEMS.registerSimpleBlockItem(RAILWAY_GATE);
  public static final DeferredItem<BlockItem> RAILWAY_CROSSBUCK_ITEM = ITEMS.registerSimpleBlockItem(RAILWAY_CROSSBUCK);
  public static final DeferredItem<BlockItem> CROSSING_GATE_UNLIT_ITEM = ITEMS.registerSimpleBlockItem(CROSSING_GATE_UNLIT);
  public static final DeferredItem<BlockItem> RAILWAY_GATE_LIT_ITEM = ITEMS.registerSimpleBlockItem(RAILWAY_GATE_LIT);
  public static final DeferredItem<BlockItem> CROSSING_BASE_ITEM = ITEMS.registerSimpleBlockItem(CROSSING_BASE);
  public static final DeferredItem<BlockItem> CROSSING_POLE_ITEM = ITEMS.registerSimpleBlockItem(CROSSING_POLE);
  public static final DeferredItem<BlockItem> CROSSING_EXTENDER_ITEM = ITEMS.registerSimpleBlockItem(CROSSING_EXTENDER);
  public static final DeferredItem<BlockItem> CROSSING_LIGHTS_ITEM = ITEMS.registerSimpleBlockItem(CROSSING_LIGHTS);
  public static final DeferredItem<BlockItem> GANTRY_FOOTING_ITEM = ITEMS.registerSimpleBlockItem(GANTRY_FOOTING);
  public static final DeferredItem<BlockItem> GANTRY_MAST_ITEM = ITEMS.registerSimpleBlockItem(GANTRY_MAST);
  public static final DeferredItem<BlockItem> GANTRY_BRACKET_ITEM = ITEMS.registerSimpleBlockItem(GANTRY_BRACKET);
  public static final DeferredItem<BlockItem> GANTRY_END_ITEM = ITEMS.registerSimpleBlockItem(GANTRY_END);
  public static final DeferredItem<BlockItem> CURB_LIGHTS_ITEM = ITEMS.registerSimpleBlockItem(CURB_LIGHTS);
  public static final DeferredItem<BlockItem> TRACK_PLAQUE_ITEM = ITEMS.registerSimpleBlockItem(TRACK_PLAQUE);
  public static final DeferredItem<BlockItem> SIGNAL_LINK_ITEM = ITEMS.registerSimpleBlockItem(SIGNAL_LINK);
  public static final DeferredItem<BlockItem> TRAFFIC_BASE_ITEM = ITEMS.registerSimpleBlockItem(TRAFFIC_BASE);
  public static final DeferredItem<BlockItem> TRAFFIC_POLE_ITEM = ITEMS.registerSimpleBlockItem(TRAFFIC_POLE);
  public static final DeferredItem<BlockItem> TRAFFIC_ARM_ITEM = ITEMS.registerSimpleBlockItem(TRAFFIC_ARM);
  public static final DeferredItem<BlockItem> TRAFFIC_HEAD_ITEM = ITEMS.registerSimpleBlockItem(TRAFFIC_HEAD);
  public static final DeferredItem<BlockItem> TRAFFIC_ARROW_ITEM = ITEMS.registerSimpleBlockItem(TRAFFIC_ARROW);
  public static final DeferredItem<BlockItem> ANCHOR_ITEM =
      ITEMS.registerSimpleBlockItem(ROAD_ANCHOR);
  public static final DeferredItem<BlockItem> MAGNETIC_ANCHOR_ITEM =
      ITEMS.registerSimpleBlockItem(MAGNETIC_ANCHOR);
  public static final DeferredItem<BlockItem> PARKING_ITEM =
      ITEMS.registerSimpleBlockItem(PARKING_ANCHOR);
  public static final DeferredItem<RoadSplineTool> TOOL =
      ITEMS.register(
          "road_spline_tool", () -> new RoadSplineTool(new Item.Properties().stacksTo(1)));
  // Inert registry tombstone avoids missing-item mappings in existing worlds.
  public static final DeferredItem<Item> RETIRED_ROLLER =
      ITEMS.register("paint_roller", () -> new Item(new Item.Properties().stacksTo(1)));
  public static final DeferredItem<RoadEditorItem> PAINT_BRUSH =
      ITEMS.register(
          "road_paint_roller", () -> new RoadEditorItem(new Item.Properties().stacksTo(1)));
  public static final DeferredItem<RoadEditorItem> ROAD_WAND =
      ITEMS.register("road_wand", () -> new RoadEditorItem(new Item.Properties().stacksTo(1)));
  public static final DeferredItem<RoadEditorItem> ROAD_AXE =
      ITEMS.register("road_axe", () -> new RoadEditorItem(new Item.Properties().stacksTo(1)));
  public static final DeferredRegister<CreativeModeTab> TABS =
      DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
  public static final java.util.function.Supplier<CreativeModeTab> TAB =
      TABS.register(
          "roads",
          () ->
              CreativeModeTab.builder()
                  .title(Component.literal("Construction Tools"))
                  .icon(() -> new ItemStack(TOOL.get()))
                  .displayItems(
                      (p, out) -> {
                        out.accept(TOOL.get());
                        out.accept(ANCHOR_ITEM.get());
                        out.accept(TRAFFIC_LIGHT_ITEM.get());
                        out.accept(RAILWAY_GATE_ITEM.get());
                        out.accept(RAILWAY_CROSSBUCK_ITEM.get());
                        out.accept(RAILWAY_GATE_LIT_ITEM.get());
                        out.accept(CROSSING_GATE_UNLIT_ITEM.get());
                        out.accept(CROSSING_BASE_ITEM.get());
                        out.accept(CROSSING_POLE_ITEM.get());
                        out.accept(CROSSING_EXTENDER_ITEM.get());
                        out.accept(CROSSING_LIGHTS_ITEM.get());
                        out.accept(GANTRY_FOOTING_ITEM.get());
                        out.accept(GANTRY_MAST_ITEM.get());
                        out.accept(GANTRY_BRACKET_ITEM.get());
                        out.accept(GANTRY_END_ITEM.get());
                        out.accept(CURB_LIGHTS_ITEM.get());
                        out.accept(TRACK_PLAQUE_ITEM.get());
                        out.accept(SIGNAL_LINK_ITEM.get());
                        out.accept(TRAFFIC_BASE_ITEM.get());
                        out.accept(TRAFFIC_POLE_ITEM.get());
                        out.accept(TRAFFIC_ARM_ITEM.get());
                        out.accept(TRAFFIC_HEAD_ITEM.get());
                        out.accept(TRAFFIC_ARROW_ITEM.get());
                        out.accept(dev.jonny.createroads.hybrid.HybridBlocks.PREFAB.get());
                        out.accept(dev.jonny.createroads.hybrid.HybridBlocks.MAP.get());
                        out.accept(ROAD_WAND.get());
                        out.accept(ROAD_AXE.get());
                        out.accept(PAINT_BRUSH.get());
                        out.accept(TrafficBlock.SCHEDULE.get());
                        TrafficBlock.ITEMS.forEach(item -> out.accept(item.get()));
                        VehicleRegistration.VEHICLE_ITEMS.values().forEach(item -> out.accept(item.get()));
                      })
                  .build());

  public CreateRoads(IEventBus bus) {
    dev.jonny.createroads.hybrid.HybridBlocks.init();
    VehicleRegistration.register(bus);
    TrafficBlock.init();
    com.sanctuary.roads.traffic.TrafficMenu.register(bus);
    BLOCKS.register(bus);
    BLOCK_ENTITIES.register(bus);
    ITEMS.register(bus);
    TABS.register(bus);
    bus.addListener(RoadPackets::register);
    bus.addListener(TrafficBlock::registerCapabilities);
  }
}
