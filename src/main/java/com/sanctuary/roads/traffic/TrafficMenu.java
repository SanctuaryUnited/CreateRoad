package com.sanctuary.roads.traffic;

import com.sanctuary.roads.vehicle.VehicleModel;
import dev.jonny.createroads.CreateRoads;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TrafficMenu extends AbstractContainerMenu {
    public static final int FLEET=1, INTERVAL=2, LIMIT=3, SPEED=4, RANDOM=5, PAUSE=6, PRIMARY=7, SECONDARY=8,
        SET_HOME=9, ADD_STOP=10, ADD_SPEED=11, ADD_HOME=12, MOVE_UP=13, MOVE_DOWN=14, REMOVE=15,
        VALUE_UP=16, VALUE_DOWN=17, CONDITION=18, EITHER=19, LOOP=20, FAST_UP=21, FAST_DOWN=22;
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,CreateRoads.MOD_ID);
    public static final java.util.function.Supplier<MenuType<TrafficMenu>> TYPE=
        MENUS.register("traffic_config",()->IMenuTypeExtension.create(TrafficMenu::client));
    public static final java.util.function.Supplier<MenuType<StopNameMenu>> STOP_NAME =
        MENUS.register("stop_name", () -> IMenuTypeExtension.create(StopNameMenu::client));
    public static void register(IEventBus bus){MENUS.register(bus);}

    public record Entry(VehicleModel vehicle,VehicleModel trailer) {}
    public record Station(BlockPos pos,String name) {}
    private final Player owner;
    private final TrafficMarker marker;
    private final TrafficBlock.Kind kind;
    private final List<Station> stations;
    private final int heldSlot;
    private final String dimension;
    private final int[] synced=new int[8];

    static List<Entry> choices(TrafficBlock.Kind kind){
        if(kind==TrafficBlock.Kind.TRUCK_SPAWN){
            var result=new ArrayList<Entry>();
            for(var model:VehicleModel.values())if(model.tractor()){
                result.add(new Entry(model,null));
                for(var trailer:VehicleModel.values())if(trailer.trailer())result.add(new Entry(model,trailer));
            }
            return List.copyOf(result);
        }
        return Arrays.stream(VehicleModel.values())
            .filter(m->kind==TrafficBlock.Kind.BUS_SPAWN?m.cityBus():!m.cityBus()&&!m.tractor()&&!m.trailer())
            .map(m->new Entry(m,null)).toList();
    }
    public List<Entry> choices(){return choices(kind);}
    public List<Station> stations(){return stations;}
    public boolean standalone(){return kind==null;}
    public boolean ambient(){return kind==TrafficBlock.Kind.SPAWN;}
    public boolean enabled(int index){return (synced[0]&(1<<index))!=0;}
    public int interval(){return synced[1];}
    public int limit(){return synced[2];}
    public int speed(){return synced[3];}
    public boolean random(){return (synced[4]&1)!=0;}
    public boolean paused(){return (synced[4]&2)!=0;}
    public int primary(){return synced[5];}
    public int secondary(){return synced[6];}
    public int homeIndex(){return synced[7];}
    public ItemStack scheduleItem(){return slots.getFirst().getItem();}
    public VehicleSchedule schedule(){return VehicleSchedule.read(scheduleItem());}

    static void open(ServerPlayer player,TrafficMarker marker,Component title){
        var level=player.serverLevel();
        var kind=marker==null?null:marker.kind();
        var stations=TrafficMarker.stations(level,marker==null?player.blockPosition():marker.getBlockPos());
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new TrafficMenu(id,inv,marker,kind,stations),title),buf->{
            buf.writeVarInt(kind==null?0:kind.ordinal()+1);
            buf.writeVarInt(stations.size());
            for(var station:stations){buf.writeBlockPos(station.pos());buf.writeUtf(station.name(),60);}
        });
    }

    private static TrafficMenu client(int id,Inventory inventory,RegistryFriendlyByteBuf buffer){
        int type=buffer.readVarInt();
        var stations=new ArrayList<Station>();
        int count=buffer.readVarInt();
        for(int i=0;i<count;i++)stations.add(new Station(buffer.readBlockPos(),buffer.readUtf(60)));
        return new TrafficMenu(id,inventory,null,type==0?null:TrafficBlock.Kind.values()[type-1],stations);
    }

    private TrafficMenu(int id,Inventory inventory,TrafficMarker marker,TrafficBlock.Kind kind,List<Station> stations){
        super(TYPE.get(),id);
        this.marker=marker;
        this.kind=kind;
        this.owner=inventory.player;
        this.heldSlot=inventory.selected;
        this.dimension=owner.level().dimension().location().toString();
        this.stations=List.copyOf(stations);
        boolean editingHeld=standalone()&&!owner.level().isClientSide;
        ItemStackHandler handler=marker!=null?marker.scheduleSlot():new ItemStackHandler(1){
            @Override public ItemStack getStackInSlot(int slot){
                return editingHeld?inventory.getItem(heldSlot):super.getStackInSlot(slot);
            }
            @Override public void setStackInSlot(int slot,ItemStack stack){
                if(editingHeld)inventory.setItem(heldSlot,stack);
                else super.setStackInSlot(slot,stack);
            }
        };
        addSlot(new SlotItemHandler(handler,0,255,11){
            @Override public boolean mayPlace(ItemStack stack){return !standalone()&&stack.is(TrafficBlock.SCHEDULE.get());}
            @Override public boolean mayPickup(Player player){return !standalone();}
            @Override public int getMaxStackSize(){return 1;}
        });
        if(!standalone()){
            for(int row=0;row<3;row++)for(int col=0;col<9;col++)
                addSlot(new Slot(inventory,9+row*9+col,64+col*18,171+18*row));
            for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,64+col*18,229));
        }
        for(int i=0;i<synced.length;i++){
            final int field=i;
            addDataSlot(new DataSlot(){
                @Override public int get(){return marker==null?synced[field]:readField(field);}
                @Override public void set(int value){synced[field]=value;}
            });
        }
    }

    private int readField(int field){
        return switch(field){
            case 0 -> marker.fleetMask();
            case 1 -> marker.interval();
            case 2 -> marker.activeLimit();
            case 3 -> marker.speed();
            case 4 -> (marker.randomPaint()?1:0)|(marker.paused()?2:0);
            case 5 -> marker.paint(true);
            case 6 -> marker.paint(false);
            case 7 -> {
                for(int i=0;i<stations.size();i++)if(stations.get(i).pos().equals(marker.home()))yield i;
                yield -1;
            }
            default -> 0;
        };
    }

    @Override public boolean stillValid(Player player){
        if(player!=owner)return false;
        if(standalone())return player.getInventory().selected==heldSlot
            &&player.getInventory().getItem(heldSlot).is(TrafficBlock.SCHEDULE.get());
        return marker==null||!marker.isRemoved()&&player.level().getBlockEntity(marker.getBlockPos())==marker
            &&player.distanceToSqr(marker.getBlockPos().getCenter())<=64&&player.level().mayInteract(player,marker.getBlockPos());
    }

    @Override public ItemStack quickMoveStack(Player player,int id){
        if(standalone()||id<0||id>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(id);
        var stack=slot.getItem();
        if(stack.isEmpty())return ItemStack.EMPTY;
        var copy=stack.copy();
        if(id==0?!moveItemStackTo(stack,1,slots.size(),true):!moveItemStackTo(stack,0,1,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    boolean editStep(Player player, TrafficEditorPackets.EditStep edit) {
        if (player.level().isClientSide || !stillValid(player) || !scheduleItem().is(TrafficBlock.SCHEDULE.get()))
            return false;
        var original = schedule();
        if ((!original.dimension().isEmpty() && !original.dimension().equals(dimension))
                || original.revision() != edit.revision()) return false;

        var rows = new ArrayList<>(original.steps());
        int index = edit.index();
        if (index < 0 || index > rows.size() || index >= VehicleSchedule.MAX_STEPS) return false;
        if (edit.kind() < 0 || edit.kind() >= VehicleSchedule.Kind.values().length
                || edit.condition() < 0 || edit.condition() >= VehicleSchedule.Condition.values().length) return false;
        var kind = VehicleSchedule.Kind.values()[edit.kind()];
        VehicleSchedule.Step step;
        switch (kind) {
            case DRIVE -> {
                Station station;
                if (edit.station() >= 0 && edit.station() < stations.size()) {
                    station = stations.get(edit.station());
                    if (!player.level().hasChunkAt(station.pos())
                            || !(player.level().getBlockEntity(station.pos()) instanceof TrafficMarker stop)
                            || !stop.scheduledStop()) return false;
                    station = new Station(station.pos(), stop.name());
                } else if (edit.station() == -1 && index < rows.size()
                        && rows.get(index).kind() == VehicleSchedule.Kind.DRIVE) {
                    var previous = rows.get(index);
                    station = new Station(previous.stop(), previous.name());
                } else return false;
                step = new VehicleSchedule.Step(kind, station.pos(), station.name(), Math.clamp(edit.value(), 0, 300),
                    VehicleSchedule.Condition.values()[edit.condition()], edit.either());
            }
            case SPEED -> step = VehicleSchedule.Step.speed(Math.clamp(edit.value(), 1, 120));
            case HOME -> step = VehicleSchedule.Step.home();
            default -> throw new IllegalStateException("Unknown schedule instruction " + kind);
        }
        if (index == rows.size()) rows.add(step);
        else rows.set(index, step);
        writeSchedule(new VehicleSchedule(dimension, original.repeat(), rows));
        return true;
    }

    private void writeSchedule(VehicleSchedule schedule) {
        var revised = scheduleItem().copy();
        schedule.write(revised);
        slots.getFirst().set(revised);
        if (marker != null) marker.setChanged();
    }

    public static int command(int action,int value){return (action<<8)|(value+112);}
    @Override public boolean clickMenuButton(Player player,int id){
        if(player.level().isClientSide||!stillValid(player)||id<0)return false;
        int action=id>>>8, value=(id&255)-112;
        if(action>=FLEET&&action<=SECONDARY&&marker!=null){
            if((action==INTERVAL||action==LIMIT||action==SPEED)&&Math.abs(value)>10)return false;
            marker.configureSpawner(action,value);
            return true;
        }
        if(action==SET_HOME&&marker!=null&&value>=0&&value<stations.size()){
            marker.home(stations.get(value).pos());
            return true;
        }
        var stack=scheduleItem();
        if(!stack.is(TrafficBlock.SCHEDULE.get()))return false;
        var original=schedule();
        if(!original.dimension().isEmpty()&&!original.dimension().equals(dimension))return false;
        var rows=new ArrayList<>(original.steps());
        boolean loop=original.repeat();
        switch(action){
            case ADD_STOP,ADD_SPEED,ADD_HOME -> {
                if(rows.size()>=VehicleSchedule.MAX_STEPS)return false;
                if(action==ADD_STOP){
                    if(value<0||value>=stations.size())return false;
                    var station=stations.get(value);
                    rows.add(VehicleSchedule.Step.drive(station.pos(),station.name()));
                }else rows.add(action==ADD_SPEED?VehicleSchedule.Step.speed(25):VehicleSchedule.Step.home());
            }
            case LOOP -> loop=!loop;
            default -> {
                if(value<0||value>=rows.size())return false;
                var row=rows.get(value);
                switch(action){
                    case REMOVE -> rows.remove(value);
                    case MOVE_UP,MOVE_DOWN -> {
                        int next=value+(action==MOVE_UP?-1:1);
                        if(next<0||next>=rows.size())return false;
                        java.util.Collections.swap(rows,value,next);
                    }
                    case VALUE_UP,VALUE_DOWN,FAST_UP,FAST_DOWN,CONDITION,EITHER -> {
                        if(row.kind()==VehicleSchedule.Kind.HOME)return false;
                        boolean speed=row.kind()==VehicleSchedule.Kind.SPEED;
                        int delta=switch(action){case VALUE_UP->1;case VALUE_DOWN->-1;case FAST_UP->5;case FAST_DOWN->-5;default->0;};
                        var cond=row.condition();
                        if(action==CONDITION&&!speed)cond=VehicleSchedule.Condition.values()[(cond.ordinal()+1)%VehicleSchedule.Condition.values().length];
                        rows.set(value,new VehicleSchedule.Step(row.kind(),row.stop(),row.name(),
                            Math.clamp(row.value()+delta,speed?1:0,speed?120:300),cond,action==EITHER?!row.either():row.either()));
                    }
                    default -> {return false;}
                }
            }
        }
        writeSchedule(new VehicleSchedule(dimension,loop,rows));
        return true;
    }
}
