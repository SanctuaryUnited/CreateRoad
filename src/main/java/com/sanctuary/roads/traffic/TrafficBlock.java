package com.sanctuary.roads.traffic;

import com.mojang.serialization.MapCodec;
import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.vehicle.VehicleModel;
import dev.jonny.createroads.CreateRoads;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class TrafficBlock extends BaseEntityBlock {
    public enum Kind { SPAWN, STOP, DESPAWN, LOADER, UNLOADER, BUS_SPAWN, TRUCK_SPAWN }
    private static final VoxelShape PLATE = box(2,0,2,14,2,14);
    public static final net.neoforged.neoforge.registries.DeferredBlock<TrafficBlock> SPAWN =
        CreateRoads.BLOCKS.register("vehicle_spawn", () -> new TrafficBlock(Kind.SPAWN,markerProperties()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<TrafficBlock> STOP =
        CreateRoads.BLOCKS.register("vehicle_stop", () -> new TrafficBlock(Kind.STOP,markerProperties()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<TrafficBlock> DESPAWN =
        CreateRoads.BLOCKS.register("vehicle_despawn", () -> new TrafficBlock(Kind.DESPAWN,markerProperties()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<TrafficBlock> LOADER =
        CreateRoads.BLOCKS.register("trailer_loader", () -> new TrafficBlock(Kind.LOADER,freightProperties()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<TrafficBlock> UNLOADER =
        CreateRoads.BLOCKS.register("trailer_unloader", () -> new TrafficBlock(Kind.UNLOADER,freightProperties()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<TrafficBlock> BUS_SPAWN =
        CreateRoads.BLOCKS.register("bus_spawner", () -> new TrafficBlock(Kind.BUS_SPAWN,markerProperties()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<TrafficBlock> TRUCK_SPAWN =
        CreateRoads.BLOCKS.register("truck_spawner", () -> new TrafficBlock(Kind.TRUCK_SPAWN,markerProperties()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> SCHEDULE =
        CreateRoads.ITEMS.register("vehicle_schedule", () -> new ScheduleItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));
    public static final List<net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem>> ITEMS =
        List.of(CreateRoads.ITEMS.registerSimpleBlockItem(SPAWN),CreateRoads.ITEMS.registerSimpleBlockItem(STOP),
            CreateRoads.ITEMS.registerSimpleBlockItem(DESPAWN),CreateRoads.ITEMS.registerSimpleBlockItem(LOADER),
            CreateRoads.ITEMS.registerSimpleBlockItem(UNLOADER),
            CreateRoads.ITEMS.registerSimpleBlockItem(BUS_SPAWN),CreateRoads.ITEMS.registerSimpleBlockItem(TRUCK_SPAWN));
    static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>,BlockEntityType<TrafficMarker>> ENTITY =
        CreateRoads.BLOCK_ENTITIES.register("traffic_marker", () ->
            BlockEntityType.Builder.of(TrafficMarker::new,SPAWN.get(),STOP.get(),DESPAWN.get(),LOADER.get(),UNLOADER.get(),BUS_SPAWN.get(),TRUCK_SPAWN.get()).build(null));

    private final Kind kind;
    private final MapCodec<TrafficBlock> codec;

    private static BlockBehaviour.Properties markerProperties(){
        return BlockBehaviour.Properties.of().strength(.8F).noCollission().noOcclusion();
    }

    private static BlockBehaviour.Properties freightProperties(){
        return BlockBehaviour.Properties.of().strength(1.3F);
    }

    private TrafficBlock(Kind kind,Properties properties){
        super(properties);
        this.kind=kind;
        this.codec=simpleCodec(p->new TrafficBlock(kind,p));
    }

    Kind kind(){return kind;}
    boolean spawner(){return kind==Kind.SPAWN||kind==Kind.BUS_SPAWN||kind==Kind.TRUCK_SPAWN;}
    boolean freight(){return kind==Kind.LOADER||kind==Kind.UNLOADER;}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return codec;}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){
        return freight()?net.minecraft.world.phys.shapes.Shapes.block():PLATE;
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new TrafficMarker(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
        return level instanceof ServerLevel?createTickerHelper(type,ENTITY.get(),TrafficMarker::tick):null;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,
            Player player,BlockHitResult hit){
        if(level instanceof ServerLevel server&&server.getBlockEntity(pos) instanceof TrafficMarker marker){
            if(spawner()&&server.mayInteract(player,pos)&&player instanceof net.minecraft.server.level.ServerPlayer user
                    &&!player.isShiftKeyDown()){
                TrafficMenu.open(user,marker,getName());
                return InteractionResult.CONSUME;
            }
            if(player.isShiftKeyDown()&&server.mayInteract(player,pos))marker.adjust();
            player.displayClientMessage(marker.status(),true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
            Player player,InteractionHand hand,BlockHitResult hit){
        boolean supported=stack.is(SCHEDULE.get())||stack.is(Items.WRITABLE_BOOK)||stack.is(Items.NAME_TAG)||stack.is(Items.REDSTONE_TORCH)
            ||spawner()&&stack.is(Items.PAPER)
            ||spawner()&&VehicleRegistration.VEHICLE_ITEMS.values().stream().anyMatch(item->stack.is(item.get()));
        if(!supported)return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(level instanceof ServerLevel server&&server.getBlockEntity(pos) instanceof TrafficMarker marker
                &&server.mayInteract(player,pos)){
            if(stack.is(SCHEDULE.get())){
                if(spawner()&&player instanceof net.minecraft.server.level.ServerPlayer user)TrafficMenu.open(user,marker,getName());
                else if(marker.scheduledStop())marker.addStopToSchedule(stack,player.isShiftKeyDown());
            }
            else if(stack.is(Items.WRITABLE_BOOK))marker.useSchedule(stack,player);
            else if((kind==Kind.STOP||freight())&&stack.is(Items.NAME_TAG)&&stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME))
                marker.rename(stack.getHoverName().getString());
            else if((kind==Kind.STOP||freight())&&stack.is(Items.REDSTONE_TORCH))marker.toggleSignal();
            else if(spawner()&&stack.is(Items.PAPER))marker.toggleRepeat();
            else if(spawner()){
                for(var entry:VehicleRegistration.VEHICLE_ITEMS.entrySet())
                    if(stack.is(entry.getValue().get())){
                        if(entry.getKey().trailer())marker.selectTrailer(entry.getKey());
                        else marker.select(entry.getKey());
                    }
            }
            if(!stack.is(Items.WRITABLE_BOOK))player.displayClientMessage(marker.status(),true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state,
            @org.jetbrains.annotations.Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (kind == Kind.STOP && placer instanceof ServerPlayer player
                && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)
                && level.mayInteract(player, pos) && level.getBlockEntity(pos) instanceof TrafficMarker marker) {
            StopNameMenu.open(player, marker);
        }
    }

    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState previous,boolean moved){
        super.onPlace(state,level,pos,previous,moved);
        if(level instanceof ServerLevel server){
            if(kind==Kind.DESPAWN)TrafficMarker.registerExit(server,pos);
            if(kind==Kind.STOP||freight())TrafficMarker.registerStation(server,pos);
        }
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moved){
        if((freight()||spawner())&&state.getBlock()!=replacement.getBlock()&&level instanceof ServerLevel
            &&level.getBlockEntity(pos) instanceof TrafficMarker marker)marker.dropInventory();
        super.onRemove(state,level,pos,replacement,moved);
    }

    public static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event){
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
            ENTITY.get(),(marker,side)->marker.capability());
    }
    public static void init(){}
}
