package com.sanctuary.roads.traffic;

import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.vehicle.RoadVehicle;
import com.sanctuary.roads.vehicle.VehicleModel;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.RoadNetwork;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class TrafficMarker extends BlockEntity {
    private static final int MAX_STOPS=24;
    private static final Map<ServerLevel,Set<BlockPos>> STATIONS=new WeakHashMap<>();
    private static final Map<ServerLevel,Set<BlockPos>> EXITS=new WeakHashMap<>();
    private static final List<VehicleModel> AMBIENT=Arrays.stream(VehicleModel.values())
        .filter(m->!m.trailer()&&!m.tractor()&&!m.cityBus()).toList();
    private static final int[] WAITS={40,100,200,400};
    private static final int[] TARGETS={1,8,16,32,64,128,256,512};
    private final ItemStackHandler buffer=new ItemStackHandler(9){
        @Override protected void onContentsChanged(int slot){setChanged();}
    };
    private final IItemHandler transferAccess=new IItemHandler(){
        public int getSlots(){return buffer.getSlots();}
        public ItemStack getStackInSlot(int slot){return buffer.getStackInSlot(slot);}
        public int getSlotLimit(int slot){return buffer.getSlotLimit(slot);}
        public boolean isItemValid(int slot,ItemStack stack){return kind()==TrafficBlock.Kind.LOADER;}
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){
            return isItemValid(slot,stack)?buffer.insertItem(slot,stack,simulate):stack;
        }
        public ItemStack extractItem(int slot,int amount,boolean simulate){
            return kind()==TrafficBlock.Kind.UNLOADER?buffer.extractItem(slot,amount,simulate):ItemStack.EMPTY;
        }
    };
    private final ItemStackHandler scheduleSlot=new ItemStackHandler(1){
        @Override public int getSlotLimit(int slot){return 1;}
        @Override public boolean isItemValid(int slot,ItemStack stack){return stack.is(TrafficBlock.SCHEDULE.get());}
        @Override protected void onContentsChanged(int slot){setChanged();}
    };
    private List<TrafficMenu.Entry> fleet=List.of();
    private boolean customFleet,randomPaint=true;
    private int interval=8,activeLimit,speed,primary=-1,secondary=-1;
    private BlockPos home;
    private VehicleModel model;
    private VehicleModel trailer;
    private List<BlockPos> stops=List.of();
    private String title="S1";
    private String stopName="";
    private boolean repeat=true,redstone,paused;
    private int wait=100,dispatchAt,loadTarget=64;

    TrafficMarker(BlockPos pos,BlockState state){super(TrafficBlock.ENTITY.get(),pos,state);}
    TrafficBlock.Kind kind(){return ((TrafficBlock)getBlockState().getBlock()).kind();}
    boolean spawner(){return ((TrafficBlock)getBlockState().getBlock()).spawner();}
    ItemStackHandler scheduleSlot(){return scheduleSlot;}
    List<TrafficMenu.Entry> fleet(){return fleet;}
    boolean randomPaint(){return randomPaint;}
    boolean paused(){return paused;}
    int interval(){return interval;}
    int activeLimit(){return activeLimit>0?activeLimit:kind()==TrafficBlock.Kind.SPAWN&&stops.isEmpty()?4:2;}
    int speed(){return speed>0?speed:kind()==TrafficBlock.Kind.SPAWN?17:13;}
    int paint(boolean first){return first?primary:secondary;}
    BlockPos home(){return home;}
    int fleetMask(){
        int mask=0;
        var entries=TrafficMenu.choices(kind());
        for(int i=0;i<entries.size();i++)
            if(customFleet?fleet.contains(entries.get(i)):kind()!=TrafficBlock.Kind.SPAWN||model==null
                    ||entries.get(i).vehicle()==model)mask|=1<<i;
        return mask;
    }
    void configureSpawner(int field,int value){
        switch(field){
            case TrafficMenu.FLEET -> {
                var choices=TrafficMenu.choices(kind());
                if(value<0||value>=choices.size())return;
                int mask=fleetMask()^(1<<value);
                var entries=new ArrayList<TrafficMenu.Entry>();
                for(int i=0;i<choices.size();i++)if((mask&(1<<i))!=0)entries.add(choices.get(i));
                fleet=List.copyOf(entries);
                customFleet=true;
            }
            case TrafficMenu.INTERVAL -> {interval=Math.clamp(interval+value,1,300);dispatchAt=0;}
            case TrafficMenu.LIMIT -> activeLimit=Math.clamp(activeLimit()+value,1,16);
            case TrafficMenu.SPEED -> speed=Math.clamp(speed()+value,1,120);
            case TrafficMenu.RANDOM -> randomPaint=!randomPaint;
            case TrafficMenu.PAUSE -> paused=!paused;
            case TrafficMenu.PRIMARY -> primary=Math.floorMod(primary+2,17)-1;
            case TrafficMenu.SECONDARY -> secondary=Math.floorMod(secondary+2,17)-1;
        }
        setChanged();
    }
    void home(BlockPos value){home=value;setChanged();}
    static List<TrafficMenu.Station> stations(ServerLevel level,BlockPos near){
        return STATIONS.getOrDefault(level,Set.of()).stream()
            .sorted(Comparator.comparingDouble(p->p.distSqr(near))).limit(96)
            .filter(level::hasChunkAt).map(level::getBlockEntity)
            .filter(TrafficMarker.class::isInstance).map(TrafficMarker.class::cast)
            .filter(TrafficMarker::scheduledStop).map(m->new TrafficMenu.Station(m.worldPosition,m.name())).toList();
    }
    void addStopToSchedule(ItemStack item,boolean clear){
        var schedule=VehicleSchedule.read(item);
        String dimension=level.dimension().location().toString();
        var steps=new ArrayList<>(dimension.equals(schedule.dimension())?schedule.steps():List.<VehicleSchedule.Step>of());
        if(clear)steps.clear();
        else if(steps.size()<VehicleSchedule.MAX_STEPS)steps.add(VehicleSchedule.Step.drive(worldPosition,name()));
        new VehicleSchedule(dimension,schedule.repeat(),steps).write(item);
    }
    boolean freight(){return kind()==TrafficBlock.Kind.LOADER||kind()==TrafficBlock.Kind.UNLOADER;}
    boolean scheduledStop(){return kind()==TrafficBlock.Kind.STOP||freight();}
    IItemHandler capability(){return freight()?transferAccess:null;}
    void dropInventory(){
        if(spawner()){
            var schedule=scheduleSlot.extractItem(0,1,false);
            if(!schedule.isEmpty())net.minecraft.world.Containers.dropItemStack(level,worldPosition.getX()+.5,
                worldPosition.getY()+.5,worldPosition.getZ()+.5,schedule);
        }
        for(int i=0;i<buffer.getSlots();i++){
            var stack=buffer.extractItem(i,buffer.getSlotLimit(i),false);
            if(!stack.isEmpty())net.minecraft.world.Containers.dropItemStack(level,worldPosition.getX()+.5,
                worldPosition.getY()+.5,worldPosition.getZ()+.5,stack);
        }
    }
    static V3 point(BlockPos pos){return new V3(pos.getX()+.5,pos.getY()+.17,pos.getZ()+.5);}
    public int dwell(){return wait;}
    public String name(){return stopName.isBlank()?"Stop "+worldPosition.getX()+", "+worldPosition.getZ():stopName;}
    boolean release(ServerLevel level,RoadVehicle car){
        if(redstone&&!level.hasNeighborSignal(worldPosition))return false;
        if(!freight())return true;
        var trailer=car.freightTrailer();
        if(trailer==null||!overBay(trailer))return false;
        return kind()==TrafficBlock.Kind.LOADER?trailer.cargoCount()>=loadTarget:trailer.cargoCount()==0;
    }
    boolean loadReached(RoadVehicle car){
        var trailer=car.freightTrailer();
        return trailer!=null&&trailer.cargoCount()>=loadTarget;
    }
    private boolean overBay(RoadVehicle trailer){
        double x=trailer.getX()-worldPosition.getX()-.5,z=trailer.getZ()-worldPosition.getZ()-.5;
        double y=trailer.getY()-worldPosition.getY();
        return x*x+z*z<=1.08&&y>=.45&&y<=2.05&&Math.abs(trailer.speed())<.045;
    }
    private void transfer(ServerLevel level){
        var center=point(worldPosition);
        var area=new AABB(center.x()-1.1,center.y(),center.z()-1.1,center.x()+1.1,center.y()+2,center.z()+1.1);
        for(var trailer:level.getEntitiesOfClass(RoadVehicle.class,area,
            v->v.model().trailer()&&overBay(v)&&v.isHitchedTrailer())){
            var cargo=trailer.cargoInventory();
            if(kind()==TrafficBlock.Kind.LOADER)move(buffer,cargo,Math.min(16,loadTarget-trailer.cargoCount()));
            else move(cargo,buffer,16);
            break;
        }
    }
    private static void move(ItemStackHandler from,ItemStackHandler to,int budget){
        for(int slot=0;slot<from.getSlots()&&budget>0;slot++){
            var sample=from.extractItem(slot,budget,true);
            if(sample.isEmpty())continue;
            int accepted=sample.getCount()-ItemHandlerHelper.insertItemStacked(to,sample,true).getCount();
            if(accepted<=0)continue;
            var remaining=ItemHandlerHelper.insertItemStacked(to,from.extractItem(slot,accepted,false),false);
            if(!remaining.isEmpty())from.insertItem(slot,remaining,false);
            budget-=accepted-remaining.getCount();
        }
    }
    static void registerExit(ServerLevel level,BlockPos pos){
        EXITS.computeIfAbsent(level,key->new LinkedHashSet<>()).add(pos.immutable());
    }
    static Collection<BlockPos> exits(ServerLevel level){return EXITS.getOrDefault(level,Set.of());}

    @Override public void onLoad(){
        super.onLoad();
        if(level instanceof ServerLevel server){
            if(kind()==TrafficBlock.Kind.DESPAWN)registerExit(server,worldPosition);
            if(scheduledStop())registerStation(server,worldPosition);
        }
    }
    static void registerStation(ServerLevel level,BlockPos pos){
        STATIONS.computeIfAbsent(level,key->new LinkedHashSet<>()).add(pos.immutable());
    }

    @Override public void setRemoved(){
        if(level instanceof ServerLevel server){
            var exits=EXITS.get(server);
            if(exits!=null)exits.remove(worldPosition);
            var stations=STATIONS.get(server);
            if(stations!=null)stations.remove(worldPosition);
        }
        super.setRemoved();
    }

    public void select(VehicleModel vehicle){model=vehicle;setChanged();}
    public void selectTrailer(VehicleModel type){
        if(type.trailer()){trailer=trailer==type?null:type;setChanged();}
    }
    String customName(){return stopName;}
    void rename(String label){stopName=clamp(label,36);setChanged();}
    void toggleRepeat(){repeat=!repeat;setChanged();}
    void toggleSignal(){redstone=!redstone;setChanged();}
    void adjust(){
        if(spawner())paused=!paused;
        if(kind()==TrafficBlock.Kind.STOP)wait=WAITS[Math.floorMod(Arrays.binarySearch(WAITS,wait)+1,WAITS.length)];
        if(kind()==TrafficBlock.Kind.LOADER)
            loadTarget=TARGETS[Math.floorMod(Arrays.binarySearch(TARGETS,loadTarget)+1,TARGETS.length)];
        setChanged();
    }
    Component status(){
        return switch(kind()){
            case DESPAWN -> Component.literal("Traffic exit · occupied vehicles wait");
            case STOP -> Component.literal(name()+" · "+wait/20+" s"+(redstone?" · redstone release":""));
            case LOADER -> Component.literal(name()+" · Load "+loadTarget+" items"+(redstone?" · redstone release":""));
            case UNLOADER -> Component.literal(name()+" · Unload until empty"+(redstone?" · redstone release":""));
            case SPAWN,BUS_SPAWN,TRUCK_SPAWN -> Component.literal((paused?"Paused · ":"Dispatching · ")+(model==null?"Mixed cars":model.id)
                +(trailer==null?"":" + "+trailer.id)+(stops.isEmpty()?" · Ambient":" · "+title+" · "+stops.size()+" stops"+(repeat?" · Loop":" · Once")));
        };
    }

    void useSchedule(ItemStack stack,Player player){
        if(kind()==TrafficBlock.Kind.DESPAWN)return;
        var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        String dimension=level.dimension().location().toString();
        var entries=dimension.equals(data.getString("RoadsScheduleDimension"))?decode(data.getLongArray("RoadsSchedule")):List.<BlockPos>of();
        if(spawner()){
            if(player.isShiftKeyDown()&&!stops.isEmpty()){repeat=!repeat;setChanged();}
            else configure(entries,stack.has(DataComponents.CUSTOM_NAME)?stack.getHoverName().getString():"S1",true);
            player.displayClientMessage(status(),true);
            return;
        }
        var stations=new ArrayList<>(entries);
        if(player.isShiftKeyDown())stations.clear();
        else if(stations.size()<MAX_STOPS)stations.add(worldPosition);
        CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->{
            tag.putString("RoadsScheduleDimension",dimension);
            tag.putLongArray("RoadsSchedule",stations.stream().mapToLong(BlockPos::asLong).toArray());
        });
        player.displayClientMessage(Component.literal(stations.isEmpty()?"Schedule cleared":stations.size()+" stops · "+name()),true);
    }

    public void configure(List<BlockPos> entries,String name,boolean repeat){
        stops=entries.stream().limit(MAX_STOPS).map(BlockPos::immutable).toList();
        title=clamp(name,12);
        this.repeat=repeat;
        setChanged();
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registry){
        super.saveAdditional(tag,registry);
        if(model!=null)tag.putString("Model",model.id);
        if(trailer!=null)tag.putString("Trailer",trailer.id);
        tag.putLongArray("Stops",stops.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putString("Route",title);
        tag.putString("Name",stopName);
        tag.putBoolean("Repeat",repeat);
        tag.putBoolean("Signal",redstone);
        tag.putBoolean("Paused",paused);
        tag.putInt("Wait",wait);
        if(spawner()){
            tag.put("ScheduleSlot",scheduleSlot.serializeNBT(registry));
            if(customFleet)tag.putInt("Fleet",fleetMask());
            tag.putBoolean("RandomPaint",randomPaint);
            tag.putInt("Interval",interval);
            tag.putInt("ActiveLimit",activeLimit);
            tag.putInt("Speed",speed);
            tag.putInt("FleetPrimary",primary);
            tag.putInt("FleetSecondary",secondary);
            if(home!=null)tag.putLong("Home",home.asLong());
        }
        if(freight()){
            tag.putInt("LoadTarget",loadTarget);
            tag.put("FreightBuffer",buffer.serializeNBT(registry));
        }
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registry){
        super.loadAdditional(tag,registry);
        model=tag.contains("Model")?VehicleModel.byId(tag.getString("Model")):null;
        trailer=tag.contains("Trailer")?VehicleModel.byId(tag.getString("Trailer")):null;
        if(model!=null&&model.trailer())model=null;
        if(trailer!=null&&!trailer.trailer())trailer=null;
        stops=decode(tag.getLongArray("Stops"));
        title=tag.contains("Route")?clamp(tag.getString("Route"),12):"S1";
        stopName=clamp(tag.getString("Name"),36);
        repeat=!tag.contains("Repeat")||tag.getBoolean("Repeat");
        redstone=tag.getBoolean("Signal");
        paused=tag.getBoolean("Paused");
        if(spawner()){
            if(tag.contains("ScheduleSlot"))scheduleSlot.deserializeNBT(registry,tag.getCompound("ScheduleSlot"));
            customFleet=tag.contains("Fleet");
            if(customFleet){
                var choices=TrafficMenu.choices(kind());
                var entries=new ArrayList<TrafficMenu.Entry>();
                for(int i=0;i<choices.size();i++)if((tag.getInt("Fleet")&(1<<i))!=0)entries.add(choices.get(i));
                fleet=List.copyOf(entries);
            }
            randomPaint=!tag.contains("RandomPaint")||tag.getBoolean("RandomPaint");
            interval=tag.contains("Interval")?Math.clamp(tag.getInt("Interval"),1,300):8;
            activeLimit=Math.clamp(tag.getInt("ActiveLimit"),0,16);
            speed=Math.clamp(tag.getInt("Speed"),0,120);
            primary=tag.contains("FleetPrimary")?Math.clamp(tag.getInt("FleetPrimary"),-1,15):-1;
            secondary=tag.contains("FleetSecondary")?Math.clamp(tag.getInt("FleetSecondary"),-1,15):-1;
            home=tag.contains("Home")?BlockPos.of(tag.getLong("Home")):null;
        }
        wait=tag.contains("Wait")?Math.clamp(tag.getInt("Wait"),40,400):100;
        if(freight()){
            loadTarget=tag.contains("LoadTarget")?Math.clamp(tag.getInt("LoadTarget"),1,512):64;
            if(tag.contains("FreightBuffer"))buffer.deserializeNBT(registry,tag.getCompound("FreightBuffer"));
        }
    }
    static List<BlockPos> decode(long[] entries){
        return Arrays.stream(entries).limit(MAX_STOPS).mapToObj(BlockPos::of).toList();
    }
    static String clamp(String value,int max){return value.substring(0,Math.min(max,value.length()));}

    static void tick(Level level,BlockPos pos,BlockState state,TrafficMarker marker){
        if(!(level instanceof ServerLevel server))return;
        if(marker.kind()==TrafficBlock.Kind.DESPAWN){
            registerExit(server,pos);
            return;
        }
        if(marker.freight()){
            if((level.getGameTime()+pos.asLong())%8==0)marker.transfer(server);
            return;
        }
        if(!marker.spawner()||marker.paused)return;
        if(marker.dispatchAt-->0)return;
        marker.dispatchAt=20*marker.interval-1;
        if(server.getNearestPlayer(pos.getX()+.5,pos.getY(),pos.getZ()+.5,96,false)==null)return;
        marker.dispatch(server);
    }

    public RoadVehicle dispatch(ServerLevel level){
        if(paused)return null;
        var center=point(worldPosition);
        var vicinity=new AABB(center.x()-72,center.y()-36,center.z()-72,center.x()+72,center.y()+36,center.z()+72);
        var managed=level.getEntitiesOfClass(RoadVehicle.class,vicinity,RoadVehicle::trafficDriven);
        if(managed.size()>=16)return null;
        int existing=0;
        for(var entity:level.getAllEntities())
            if(entity instanceof RoadVehicle car&&car.trafficFrom(worldPosition)&&++existing>=activeLimit())return null;
        var item=scheduleSlot.getStackInSlot(0);
        var program=item.isEmpty()?null:VehicleSchedule.read(item);
        if(program!=null&&!program.dimension().equals(level.dimension().location().toString()))return null;
        var visits=program==null?List.<VehicleSchedule.Visit>of():program.visits(home);
        if(program!=null&&visits.isEmpty()||kind()!=TrafficBlock.Kind.SPAWN&&program==null&&stops.isEmpty())return null;
        var destinations=program==null?stops:visits.stream().map(VehicleSchedule.Visit::position).toList();
        VehicleModel chosen;
        VehicleModel tow;
        if(customFleet||kind()!=TrafficBlock.Kind.SPAWN){
            var entries=customFleet?fleet:TrafficMenu.choices(kind()).stream().filter(e->e.trailer()==null).toList();
            if(entries.isEmpty())return null;
            var entry=entries.get(level.random.nextInt(entries.size()));
            chosen=entry.vehicle();
            tow=entry.trailer();
        }else{
            chosen=model==null?AMBIENT.get(level.random.nextInt(AMBIENT.size())):model;
            tow=chosen.tractor()?trailer:null;
        }
        double width=Math.max(chosen.width,tow==null?0:tow.width);
        double length=chosen.length+(tow==null?0:tow.length-2);
        var paths=new TrafficRoutes(RoadNetwork.get(level),level,width,length);
        var start=paths.locate(center,null);
        if(start==null||start.point().distance(center)>1.5)return null;
        if(!destinations.isEmpty()){
            var first=destinations.getFirst();
            boolean freight=level.hasChunkAt(first)&&level.getBlockEntity(first) instanceof TrafficMarker stop&&stop.freight();
            var goal=paths.locate(point(freight?first.above():first),null);
            if(paths.route(start,goal)==null){
                start=paths.opposite(start);
                if(paths.route(start,goal)==null)return null;
            }
        }
        var p=start.point();
        if (destinations.isEmpty() && dev.jonny.createroads.race.Races.closedAt(level,p)) return null;
        var car=VehicleRegistration.TEST_COUPE.get().create(level);
        if(car==null)return null;
        car.setModel(chosen);
        var heading=start.forward();
        var up=start.lane().track()==null?new V3(0,1,0):start.lane().track().at(start.distance()).up();
        car.moveTo(p.x()+up.x()*.078,p.y()+up.y()*.078,p.z()+up.z()*.078,start.yaw(),
            (float)-Math.toDegrees(Math.atan2(heading.y(),heading.horizontal())));
        if(!level.noCollision(car,car.getBoundingBox())
                ||!level.getEntitiesOfClass(RoadVehicle.class,car.getBoundingBox().inflate(.4)).isEmpty())return null;
        boolean random=kind()==TrafficBlock.Kind.SPAWN&&destinations.isEmpty()&&randomPaint;
        car.setPaint(true,random?level.random.nextInt(16):primary);
        car.setPaint(false,random?level.random.nextInt(16):secondary);
        String line=program!=null&&item.has(DataComponents.CUSTOM_NAME)?clamp(item.getHoverName().getString(),12):title;
        car.beginTraffic(worldPosition,destinations,line,program==null?repeat:program.repeat());
        car.trafficConfiguration(speed(),visits.stream().map(VehicleSchedule.Visit::step).toList(),
            visits.stream().map(VehicleSchedule.Visit::speed).toList());
        if(!level.addFreshEntity(car))return null;
        if(tow!=null&&!car.attachTrafficTrailer(tow)){
            car.discard();
            return null;
        }
        return car;
    }
}
