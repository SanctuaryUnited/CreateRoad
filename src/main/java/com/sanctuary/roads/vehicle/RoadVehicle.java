package com.sanctuary.roads.vehicle;

import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.traffic.RoadTraffic;
import com.sanctuary.roads.core.DrivingPhysics;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.magnetic.MagneticMotion;
import dev.jonny.createroads.road.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-authoritative test coupe; base Entity intentionally has no vanilla controlling passenger. */
public class RoadVehicle extends Entity {
    private static final EntityDataAccessor<Float> BODY_OFFSET=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private float previousBodyOffset;
    private float clientBodyOffset=Float.NaN;

    public float bodyOffset(float partial){
        if(!level().isClientSide||Float.isNaN(clientBodyOffset))return entityData.get(BODY_OFFSET);
        return Mth.lerp(partial,previousBodyOffset,clientBodyOffset);
    }
    public float bodyPitch(float partial){return level().isClientSide?Mth.rotLerp(partial,xRotO,getXRot()):getXRot();}

    private static final EntityDataAccessor<Float> SPEED=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> STUNT_ROLL=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> STUNT_PITCH=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> TRACK_ROLL=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private float oldTrackRoll,clientTrackRoll;
    public float trackRoll(float partial){return level().isClientSide?Mth.rotLerp(partial,oldTrackRoll,clientTrackRoll):entityData.get(TRACK_ROLL);}
    private static final EntityDataAccessor<Integer> MAGNET=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    private float oldStuntRoll,clientStuntRoll,oldStuntPitch,clientStuntPitch;
    private int previousMagnet,magnetFlicker,boostTicks;
    private boolean onBoostPad;
    public int magneticMode(){return entityData.get(MAGNET);}
    public int magneticLights(){return magneticMode()!=0?magneticMode():(magnetFlicker==4||magnetFlicker==2?1:0);}
    public float stuntRoll(float partial){return level().isClientSide?Mth.rotLerp(partial,oldStuntRoll,clientStuntRoll):entityData.get(STUNT_ROLL);}
    public float stuntPitch(float partial){return level().isClientSide?Mth.rotLerp(partial,oldStuntPitch,clientStuntPitch):entityData.get(STUNT_PITCH);}
    private static final EntityDataAccessor<Float> STEER=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> LIGHTS=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BRAKING=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ROOF_UP=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> ROOF_TICKS=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIGHT_COLOR=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> STATION=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> ASSIST=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> IGNORE_ROADSIDE_DECOR=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> GUIDED=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> GEAR=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    private int shiftTicks;
    public int gear(){return entityData.get(GEAR);}
    private static final EntityDataAccessor<Float> RPM=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LOAD=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SLIDE=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> MODEL=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> PRIMARY=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SECONDARY=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DRIFT_ENABLED=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FOCUS_RALLY=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> BUS_SEATS=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> ARTICULATION=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> REAR_PITCH=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> REAR_ROLL=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.FLOAT);
    public static final double ARTICULATION_PIVOT=-3;
    private final Map<UUID,Integer> busSeats=new HashMap<>();
    private int requestedSeat=-1;
    private float previousArticulation,clientArticulation;
    private static final EntityDataAccessor<Boolean> TRAILER_INVERT=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> TRAILER_PRIMARY=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TRAILER_SECONDARY=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    final TrailerHitch hitch=new TrailerHitch(this);
    private static final EntityDataAccessor<Boolean> TRAFFIC=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> ROUTE_LINE=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ROUTE_NEXT=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ROUTE_TERMINUS=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.STRING);
    private static final EntityDataAccessor<ItemStack> CARGO_ITEM=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> CARGO_COUNT=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    private final ItemStackHandler cargo=new ItemStackHandler(9){
        @Override public boolean isItemValid(int slot,ItemStack stack){
            if(!model().trailer())return false;
            if(model()==VehicleModel.BOX_TRAILER)return true;
            if(!(stack.getItem() instanceof BlockItem)||!(stack.is(ItemTags.LOGS)||stack.is(ItemTags.PLANKS)))return false;
            for(int i=0;i<getSlots();i++){
                var existing=getStackInSlot(i);
                if(!existing.isEmpty()&&!existing.is(stack.getItem()))return false;
            }
            return true;
        }
        @Override protected void onContentsChanged(int slot){syncCargo();}
        @Override protected void onLoad(){syncCargo();}
    };

    public ItemStackHandler cargoInventory(){return cargo;}
    public int cargoCount(){return entityData.get(CARGO_COUNT);}
    public ItemStack visibleCargo(){return entityData.get(CARGO_ITEM);}
    private void syncCargo(){
        ItemStack first=ItemStack.EMPTY;
        int count=0;
        for(int i=0;i<cargo.getSlots();i++){
            var item=cargo.getStackInSlot(i);
            if(first.isEmpty()&&!item.isEmpty())first=item.copyWithCount(1);
            count+=item.getCount();
        }
        if(!ItemStack.matches(first,visibleCargo()))entityData.set(CARGO_ITEM,first);
        entityData.set(CARGO_COUNT,count);
    }
    public RoadVehicle freightTrailer(){return model().tractor()?hitch.partner():null;}
    public boolean linkedTow(){return model().tractor()&&hitch.linked();}
    public boolean isHitchedTrailer(){return model().trailer()&&hitch.partner()!=null;}
    public double freightTowOffset(){
        RoadVehicle trailer=freightTrailer();
        return trailer==null?0:trailer.model().hitchOffset()-model().hitchOffset();
    }
    private RoadTraffic traffic;
    private int hornCooldown;

    public boolean trafficDriven(){return entityData.get(TRAFFIC);}
    public boolean trafficFrom(BlockPos source){return traffic!=null&&traffic.from(source);}
    public String routeLine(){return entityData.get(ROUTE_LINE);}
    public String routeNext(){return entityData.get(ROUTE_NEXT);}
    public String routeTerminus(){return entityData.get(ROUTE_TERMINUS);}

    public void setDestination(String line,String next,String terminus){
        entityData.set(ROUTE_LINE,line);
        entityData.set(ROUTE_NEXT,next);
        entityData.set(ROUTE_TERMINUS,terminus);
    }

    public void beginTraffic(BlockPos source,java.util.List<BlockPos> stops,String line,boolean repeat){
        traffic=new RoadTraffic(source,stops,line,repeat);
        entityData.set(TRAFFIC,true);
        setHeadlights(true);
    }

    public void trafficConfiguration(int speed,java.util.List<com.sanctuary.roads.traffic.VehicleSchedule.Step> steps,
            java.util.List<Integer> speeds){
        if(traffic!=null)traffic.configure(speed,steps,speeds);
    }

    public boolean attachTrafficTrailer(VehicleModel model){
        if(!trafficDriven()||!this.model().tractor()||!model.trailer()||hitch.linked())return false;
        var trailer=VehicleRegistration.TEST_COUPE.get().create(level());
        if(trailer==null)return false;
        trailer.setModel(model);
        return hitch.connectSpawned(trailer);
    }

    public double trafficWidth(){
        var trailer=model().tractor()?hitch.partner():null;
        return Math.max(model().width,trailer==null?0:trailer.model().width);
    }

    public double trafficLength(){
        var trailer=model().tractor()?hitch.partner():null;
        return model().length+(trailer==null?0:trailer.model().length-2);
    }

    public void removeTrafficRig(){
        if(!trafficDriven()||!getPassengers().isEmpty()||Math.abs(speed())>.045)return;
        var trailer=model().tractor()?hitch.partner():null;
        if(hitch.linked()&&trailer==null||trailer!=null&&trailer.cargoCount()>0)return;
        hitch.disconnect();
        if(trailer!=null)trailer.discard();
        discard();
    }
    private VehicleModel model;

    public int trailerColor(boolean primary){
        return entityData.get(primary!=entityData.get(TRAILER_INVERT)?TRAILER_PRIMARY:TRAILER_SECONDARY);
    }

    private int truckColor(boolean primary){
        int dye=paint(primary);
        if(dye>=0)return 0xFFFFFF&DyeColor.byId(dye).getTextureDiffuseColor();
        if(model()==VehicleModel.TITAN)return primary?0xB81E29:0xEAE6D7;
        return primary?0x104EC9:0x151C28;
    }

    void parkIfTrailer(){
        if(!model().trailer())return;
        entityData.set(IGNORE_ROADSIDE_DECOR,false);
        setDeltaMovement(Vec3.ZERO);
        entityData.set(SPEED,0F);
        entityData.set(LIGHTS,false);
        entityData.set(BRAKING,false);
    }

    void updateTrailerSignals(RoadVehicle truck,float speed){
        entityData.set(SPEED,speed);
        entityData.set(LIGHTS,truck.headlights());
        entityData.set(BRAKING,truck.braking());
        entityData.set(TRAILER_PRIMARY,truck.truckColor(true));
        entityData.set(TRAILER_SECONDARY,truck.truckColor(false));
    }

    public void soundHorn(){
        if(model().tractor()&&hornCooldown==0){
            hornCooldown=14;
            level().playSound(null,blockPosition(),VehicleSounds.SEMI_HORN.get(),SoundSource.NEUTRAL,2.2F,1);
        }
    }

    public float articulation(float partial){
        return level().isClientSide?Mth.lerp(partial,previousArticulation,clientArticulation):entityData.get(ARTICULATION);
    }

    public float rearPitch(){return entityData.get(REAR_PITCH);}
    public float rearRoll(){return entityData.get(REAR_ROLL);}
    private Vec3 articulatedSeat(Vec3 seat){
        if(!model().articulated()||seat.z>=ARTICULATION_PIVOT)return seat;
        return seat.add(0,0,-ARTICULATION_PIVOT).zRot(rearRoll()).xRot(-rearPitch()).yRot(articulation(1)).add(0,0,ARTICULATION_PIVOT);
    }

    private int seatIndex(Entity passenger){
        return model().cityBus()?busSeats.getOrDefault(passenger.getUUID(),-1):getPassengers().indexOf(passenger);
    }

    private int availableSeat(){
        for(int i=trafficDriven()?1:0;i<model().seats();i++)if(!busSeats.containsValue(i))return i;
        return -1;
    }

    private void syncSeats(){
        var text=new StringBuilder();
        busSeats.forEach((uuid,seat)->text.append(uuid).append('=').append(seat).append(';'));
        entityData.set(BUS_SEATS,text.toString());
    }

    @Override protected void addPassenger(Entity passenger){
        super.addPassenger(passenger);
        if(model().cityBus()&&!level().isClientSide){
            int seat=requestedSeat>=0&&!busSeats.containsValue(requestedSeat)?requestedSeat:availableSeat();
            if(seat>=0){busSeats.put(passenger.getUUID(),seat);syncSeats();}
        }
    }

    @Override protected void removePassenger(Entity passenger){
        super.removePassenger(passenger);
        if(model().cityBus()&&!level().isClientSide&&busSeats.remove(passenger.getUUID())!=null)syncSeats();
    }
    public boolean hasFocusSetup(){return model()==VehicleModel.FOCUS;}
    public boolean focusRally(){return hasFocusSetup()&&entityData.get(FOCUS_RALLY);}
    public VehicleModel.Kind drivingClass(){return focusRally()?VehicleModel.Kind.RALLY:model().kind;}
    public DrivingPhysics.Handling handling(boolean dirt){return model().handling(dirt,drivingClass());}
    public String modelAsset(){return focusRally()?"ford_focus_rally":model().id;}
    public boolean canChangeFocusSetup(){return hasFocusSetup()&&Math.abs(speed())<.025&&onGround()&&!isInWater();}
    public void requestFocusSetup(boolean rally){
        if(canChangeFocusSetup())entityData.set(FOCUS_RALLY,rally);
    }
    public boolean allowsDrift(){return model().allowsDrift()&&!focusRally();}
    public VehicleModel model(){return model==null?VehicleModel.COUPE:model;}
    public void setModel(VehicleModel value){entityData.set(MODEL,value.id);}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==MODEL){model=VehicleModel.byId(entityData.get(MODEL));setBoundingBox(makeBoundingBox());}
        if(key==BUS_SEATS&&level().isClientSide){
            busSeats.clear();
            for(String entry:entityData.get(BUS_SEATS).split(";")){
                int equal=entry.indexOf('=');
                if(equal>=0)busSeats.put(UUID.fromString(entry.substring(0,equal)),Integer.parseInt(entry.substring(equal+1)));
            }
        }
    }
    public int paint(boolean primary){return entityData.get(primary?PRIMARY:SECONDARY);}
    public void setPaint(boolean primary,int value){
        if(model().hasPaint()&&value>=-1&&value<16)entityData.set(primary?PRIMARY:SECONDARY,value);
    }
    public void readCustomization(CompoundTag tag){
        entityData.set(FOCUS_RALLY,hasFocusSetup()&&tag.getBoolean("FocusRally"));
        setRightHandDrive(tag.getBoolean("RightHandDrive"));
        setPaint(true,tag.contains("PrimaryPaint")?tag.getInt("PrimaryPaint"):-1);
        setPaint(false,tag.contains("SecondaryPaint")?tag.getInt("SecondaryPaint"):-1);
        if(model().trailer()){
            entityData.set(TRAILER_INVERT,tag.getBoolean("InvertTrailerPaint"));
            entityData.set(TRAILER_PRIMARY,tag.contains("TrailerPrimary")?tag.getInt("TrailerPrimary"):-1);
            entityData.set(TRAILER_SECONDARY,tag.contains("TrailerSecondary")?tag.getInt("TrailerSecondary"):-1);
        }
    }
    private CompoundTag writeCustomization(CompoundTag tag){
        if(hasFocusSetup())tag.putBoolean("FocusRally",focusRally());
        tag.putBoolean("RightHandDrive",rightHandDrive());
        tag.putInt("PrimaryPaint",paint(true));tag.putInt("SecondaryPaint",paint(false));
        if(model().trailer()){
            tag.putBoolean("InvertTrailerPaint",entityData.get(TRAILER_INVERT));
            tag.putInt("TrailerPrimary",entityData.get(TRAILER_PRIMARY));
            tag.putInt("TrailerSecondary",entityData.get(TRAILER_SECONDARY));
        }
        return tag;
    }
    private static final EntityDataAccessor<Boolean> RIGHT_HAND_DRIVE=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> JUNCTION_ASSIST=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CRUISE=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    public boolean cruise(){return entityData.get(CRUISE);}
    public void setCruise(boolean enabled){
        entityData.set(CRUISE,enabled&&assist()&&brakeAssist()&&!isInWater()&&driver()!=null);
    }
    public boolean rightHandDrive(){return entityData.get(RIGHT_HAND_DRIVE);}
    public boolean mirrorCabin(){return !model().fixedCabin()&&rightHandDrive()!=model().hasPaint();}
    public void setRightHandDrive(boolean enabled){
        if(Math.abs(speed())<.025&&!model().fixedCabin())entityData.set(RIGHT_HAND_DRIVE,enabled);
    }
    public boolean junctionAssist(){return entityData.get(JUNCTION_ASSIST);}
    public void setJunctionAssist(boolean enabled){entityData.set(JUNCTION_ASSIST,enabled);}
    public void requestJunctionTurn(int direction){
        if(assist()&&junctionAssist()){
            laneAssist.requestTurn(direction);
            if(MagneticMotion.engage(this))MagneticMotion.requestTurn(this,direction);
        }
    }
    public boolean driftEnabled(){return allowsDrift()&&(model()==VehicleModel.COUPE||entityData.get(DRIFT_ENABLED));}
    public void setDriftEnabled(boolean value){if(allowsDrift())entityData.set(DRIFT_ENABLED,value);}
    public static final int ROOF_TRAVEL=32;
    private static final EntityDataAccessor<Boolean> BRAKE_ASSIST=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> AUTO_DRIFT=SynchedEntityData.defineId(RoadVehicle.class,EntityDataSerializers.INT);
    private final DrivingAssist drivingAssist=new DrivingAssist();
    public boolean brakeAssist(){return entityData.get(BRAKE_ASSIST);}
    public void setBrakeAssist(boolean value){entityData.set(BRAKE_ASSIST,value);}
    public int autoDrift(){return entityData.get(AUTO_DRIFT);}
    public void setAutoDrift(int value){if(value>=0&&value<=3)entityData.set(AUTO_DRIFT,value);}
    private final LaneAssist laneAssist=new LaneAssist();
    private int roofTicks=ROOF_TRAVEL;
    private float clientRoof=Float.NaN,previousRoof=Float.NaN;
    private boolean sprintHeld;
    private DrivingPhysics.Input input=DrivingPhysics.Input.ZERO;
    private long inputAt=-100,inputPacketAt=-100;
    private int lerpSteps;
    private double targetX,targetY,targetZ;
    private float targetYaw,targetPitch;
    public float wheelRotation,previousWheelRotation;
    public RoadVehicle(EntityType<? extends RoadVehicle> type,Level level){super(type,level);blocksBuilding=true;}
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){
        builder.define(RIGHT_HAND_DRIVE,false);builder.define(JUNCTION_ASSIST,true);builder.define(CRUISE,false);
        builder.define(MODEL,VehicleModel.COUPE.id);builder.define(PRIMARY,-1);builder.define(SECONDARY,-1);builder.define(DRIFT_ENABLED,false);
        builder.define(FOCUS_RALLY,false);
        builder.define(BUS_SEATS,"");
        builder.define(ARTICULATION,0F);
        builder.define(REAR_PITCH,0F);
        builder.define(REAR_ROLL,0F);
        builder.define(TRAILER_INVERT,false);
        builder.define(TRAILER_PRIMARY,-1);
        builder.define(TRAILER_SECONDARY,-1);
        builder.define(TRAFFIC,false);
        builder.define(ROUTE_LINE,"");
        builder.define(ROUTE_NEXT,"");
        builder.define(ROUTE_TERMINUS,"");
        builder.define(CARGO_ITEM,ItemStack.EMPTY);
        builder.define(CARGO_COUNT,0);
        builder.define(BODY_OFFSET,0F);
        builder.define(SPEED,0F);builder.define(STUNT_ROLL,0F);builder.define(STUNT_PITCH,0F);builder.define(MAGNET,0);builder.define(TRACK_ROLL,0F);builder.define(STEER,0F);builder.define(LIGHTS,false);builder.define(BRAKING,false);
        builder.define(ROOF_UP,true);builder.define(ROOF_TICKS,ROOF_TRAVEL);builder.define(LIGHT_COLOR,0);
        builder.define(STATION,"");builder.define(ASSIST,false);builder.define(GUIDED,false);builder.define(IGNORE_ROADSIDE_DECOR,false);
        builder.define(BRAKE_ASSIST,false);builder.define(AUTO_DRIFT,0);builder.define(RPM,0F);builder.define(GEAR,1);builder.define(LOAD,0F);builder.define(SLIDE,0F);
    }
    @Nullable public Player driver(){
        if(trafficDriven())return null;
        if(!model().cityBus())return getFirstPassenger() instanceof Player p?p:null;
        for(Entity rider:getPassengers())if(rider instanceof Player p&&seatIndex(p)==0)return p;
        return null;
    }
    public float speed(){return entityData.get(SPEED);}
    public float steering(){return entityData.get(STEER);}
    public boolean headlights(){return entityData.get(LIGHTS);}
    public boolean braking(){return entityData.get(BRAKING);}
    public boolean roofUp(){return entityData.get(ROOF_UP);}
    public boolean roofMoving(){int t=entityData.get(ROOF_TICKS);return t!=(roofUp()?ROOF_TRAVEL:0);}
    public float roofPosition(float partial){
        return Float.isNaN(clientRoof)?entityData.get(ROOF_TICKS)/(float)ROOF_TRAVEL:
            Mth.lerp(partial,previousRoof,clientRoof)/ROOF_TRAVEL;
    }
    public boolean requestRoof(boolean up){
        if(model().hasPaint()||level().isClientSide||getDeltaMovement().horizontalDistance()>.025||!onGround())return false;
        entityData.set(ROOF_UP,up);
        return true;
    }
    public int headlightColor(){return entityData.get(LIGHT_COLOR);}
    public void setHeadlightColor(int color){if(color>=0&&color<16)entityData.set(LIGHT_COLOR,color);}
    public void setHeadlights(boolean on){entityData.set(LIGHTS,on);}
    public String station(){return entityData.get(STATION);}
    public void setStation(String id){entityData.set(STATION,id);}
    public boolean assist(){return entityData.get(ASSIST);}
    public boolean guided(){return entityData.get(GUIDED);}
    private AABB routeSweep;
    private Vec3 lastClearRoutePosition;

    public boolean isOwnTowMember(Entity other){return hitch.sharesLink(other);}

    /** Applied only within this entity's server-owned assisted movement sweep. */
    public boolean phaseRouteBlocks(AABB query,AABB obstacle){
        return routeSweep!=null&&routeSweep.intersects(query)&&routeSweep.intersects(obstacle)
            &&obstacle.maxY>getY()+.12;
    }

    void withRouteSweep(AABB bounds,Runnable action){
        routeSweep=bounds;
        try{action.run();}finally{routeSweep=null;}
    }

    private boolean clearRoutePosition(){
        var box=getBoundingBox().deflate(.025).contract(0,.10,0).move(0,.10,0);
        return !level().getBlockCollisions(this,box).iterator().hasNext();
    }

    private void recoverRoutePosition(){
        if(lastClearRoutePosition==null)return;
        if(!clearRoutePosition()){
            var saved=lastClearRoutePosition;
            var box=getBoundingBox().move(saved.subtract(position()));
            if(level().hasChunkAt(BlockPos.containing(saved))&&level().noCollision(this,box)){
                setPos(saved.x,saved.y,saved.z);
                setDeltaMovement(Vec3.ZERO);
            }
        }
        lastClearRoutePosition=null;
    }

    public boolean ignoresRoadsideDecor(){
        if(model().trailer()&&!level().isClientSide){
            var truck=hitch.partner();
            return truck!=null&&truck.ignoresRoadsideDecor();
        }
        return entityData.get(IGNORE_ROADSIDE_DECOR);
    }
    public void setAssist(boolean enabled){
        entityData.set(ASSIST,enabled);
        if(!enabled)entityData.set(IGNORE_ROADSIDE_DECOR,false);
    }
    public float rpm(){return entityData.get(RPM);}
    public float motorLoad(){return entityData.get(LOAD);}
    public float slide(){return entityData.get(SLIDE);}
    public void acceptInput(float throttle,float steering,boolean brake,boolean lights){
        acceptInput(throttle,steering,brake,lights,false);
    }
    public void acceptInput(float throttle,float steering,boolean brake,boolean lights,boolean sprint){
        if(level().isClientSide)return;
        long now=level().getGameTime();
        if(inputPacketAt==now)return; // At most one accepted control update per vehicle per server tick.
        inputPacketAt=now;inputAt=now;
        input=new DrivingPhysics.Input(throttle,steering,brake);sprintHeld=sprint;entityData.set(LIGHTS,lights);
    }
    @Override public void tick(){
        super.tick();
        previousWheelRotation=wheelRotation;
        if(level().isClientSide){
            if(previousMagnet>0&&magneticMode()==0)magnetFlicker=5;
            else if(magnetFlicker>0)magnetFlicker--;
            previousMagnet=magneticMode();
            previousArticulation=clientArticulation;
            clientArticulation=Mth.lerp(.55F,clientArticulation,entityData.get(ARTICULATION));
            oldTrackRoll=clientTrackRoll;
            clientTrackRoll=Mth.rotLerp(.65F,clientTrackRoll,entityData.get(TRACK_ROLL));
            oldStuntRoll=clientStuntRoll;
            oldStuntPitch=clientStuntPitch;
            clientStuntRoll=Mth.rotLerp(.55F,clientStuntRoll,entityData.get(STUNT_ROLL));
            clientStuntPitch=Mth.rotLerp(.55F,clientStuntPitch,entityData.get(STUNT_PITCH));
            xRotO=getXRot();
            if(Float.isNaN(clientBodyOffset))clientBodyOffset=entityData.get(BODY_OFFSET);
            previousBodyOffset=clientBodyOffset;
            clientBodyOffset=Mth.lerp(.5F,clientBodyOffset,entityData.get(BODY_OFFSET));
            if(lerpSteps>0){
                double x=getX()+(targetX-getX())/lerpSteps,y=getY()+(targetY-getY())/lerpSteps,z=getZ()+(targetZ-getZ())/lerpSteps;
                setYRot(getYRot()+Mth.wrapDegrees(targetYaw-getYRot())/lerpSteps);
                setXRot(getXRot()+Mth.wrapDegrees(targetPitch-getXRot())/lerpSteps);
                setPos(x,y,z);lerpSteps--;
            }
            if(Float.isNaN(clientRoof))clientRoof=entityData.get(ROOF_TICKS);
            previousRoof=clientRoof;
            clientRoof+=Math.clamp(entityData.get(ROOF_TICKS)-clientRoof,-1.25F,1.25F);
            wheelRotation+=speed()*210/model().scale;
            if(Math.abs(wheelRotation)>36000){wheelRotation%=360;previousWheelRotation=wheelRotation;}
            return;
        }
        if (dev.jonny.createroads.race.Races.held(this)) {
            setDeltaMovement(Vec3.ZERO);
            entityData.set(SPEED,0F);
            return;
        }
        if(hornCooldown>0)hornCooldown--;
        if(model().trailer()&&hitch.linked()){
            if(hitch.partner()==null)parkIfTrailer();
            return;
        }
        RoadVehicle trailer=model().tractor()?hitch.partner():null;
        Vec3 beforeMove=position();
        float pitchBefore=getXRot(),offsetBefore=bodyOffset(1);
        if(roofMoving()){
            roofTicks+=roofUp()?1:-1;
            entityData.set(ROOF_TICKS,roofTicks);
        }
        ServerLevel server=(ServerLevel)level();
        var network=RoadNetwork.get(server);
        var guidance=traffic==null?null:traffic.drive(this,server,network);
        if(isRemoved())return;
        boolean active=guidance!=null||driver()!=null&&level().getGameTime()-inputAt<=10;
        DrivingPhysics.Input controls=guidance!=null?
            new DrivingPhysics.Input(guidance.limit()>Math.abs(speed())+.01?.82F:0,0,guidance.limit()<Math.abs(speed())-.015)
            :active?input:new DrivingPhysics.Input(0,0,true);
        var old=getDeltaMovement();
        boolean magnetic=!model().trailer()&&(guidance==null?MagneticMotion.engage(this):
            MagneticMotion.engage(this,guidance.magnetic()));
        double trackSpeed=magnetic?MagneticMotion.speed(this):0;
        double oldSpeed=magnetic?Math.abs(trackSpeed):old.horizontalDistance();
        var point=new V3(getX(),getY(),getZ());
        var lanePosition=guidance==null&&!magnetic&&active&&!dev.jonny.createroads.race.Races.racing(this)&&(assist()||brakeAssist())?
            laneAssist.locate(network,point,getYRot(),onGround()&&!isInWater()):null;
        if(cruise()&&(!active||controls.handbrake()||controls.throttle()!=0||controls.steering()!=0||
            !assist()||!brakeAssist()||isInWater()||magnetic))setCruise(false);
        double cruiseLimit=Double.POSITIVE_INFINITY;
        if(cruise()){
            double theta=Math.toRadians(getYRot());
            var heading=new V3(-Math.sin(theta),0,Math.cos(theta));
            cruiseLimit=laneAssist.cruiseLimit(network,lanePosition,junctionAssist(),model().length/2);
            double lookAhead=.5+oldSpeed*4;
            var look=getBoundingBox().deflate(.07).move(heading.x()*lookAhead,.22,heading.z()*lookAhead);
            if(!level().noCollision(this,look)||
                !level().getEntities(this,look,e->e.isPickable()&&!hasPassenger(e)&&!hitch.sharesLink(e)).isEmpty())cruiseLimit=0;
            controls=new DrivingPhysics.Input(oldSpeed<cruiseLimit?.65F:0,0,oldSpeed>cruiseLimit+.015);
        }
        boolean stationaryRev=active && controls.handbrake() && controls.throttle()>.1F && oldSpeed<.025 && onGround();
        boolean arcadeDrift=!magnetic && driftEnabled() && active && sprintHeld && Math.abs(controls.steering())>.15
            && oldSpeed>.11 && speed()>.02 && !controls.handbrake() && controls.throttle()>=0 && !isInWater();
        var advice=lanePosition!=null&&controls.throttle()>=0?drivingAssist.advise(network,lanePosition,oldSpeed,
            controls.throttle(),brakeAssist(),assist()&&!cruise()&&driftEnabled()?autoDrift():0,arcadeDrift,model().hasPaint()?model().length/2:2.25,cruise()):new DrivingAssist.Advice(false,0,Double.POSITIVE_INFINITY);
        if(advice.drift()&&!controls.handbrake()&&controls.throttle()>=0){
            arcadeDrift=true;controls=new DrivingPhysics.Input(controls.throttle(),advice.steer(),false);
        }
        if(Double.isFinite(advice.limit())&&oldSpeed>advice.limit()){
            arcadeDrift=false;controls=new DrivingPhysics.Input(0,controls.steering(),true);
        }
        if(lanePosition!=null&&assist()&&controls.throttle()>=0){
            double signalLimit=dev.jonny.createroads.signals.Signals.assistedLimit(server,this,
                lanePosition.road().id(),lanePosition.distance(),lanePosition.direction(),oldSpeed);
            if(oldSpeed>=signalLimit-.01||signalLimit<.025){
                arcadeDrift=false;
                stationaryRev=false;
                controls=new DrivingPhysics.Input(0,controls.steering(),true);
            }
        }
        var physicalControls=stationaryRev?new DrivingPhysics.Input(0,0,true):controls;
        if(roofMoving() && !stationaryRev)physicalControls=new DrivingPhysics.Input(0,0,true);
        var surface=magnetic?null:lanePosition!=null?lanePosition.road().settings().surface():RoadContact.surface(network,point);
        var handling=handling(!magnetic&&((surface!=null&&surface.loose())||surface==null&&offRoad()));
        boolean boostPad=magnetic&&dev.jonny.createroads.race.Races.allowsBoost(this)&&MagneticMotion.boost(this);
        boolean launch=boostPad&&!onBoostPad&&active&&controls.throttle()>0&&trackSpeed>.12;
        onBoostPad=boostPad;
        boostTicks=!magnetic?0:launch?60:Math.max(0,boostTicks-1);
        if(boostTicks>0)handling=new DrivingPhysics.Handling(handling.maxForward()*2,handling.maxReverse(),
            handling.acceleration(),handling.brake(),handling.grip(),handling.wheelbase());
        double heading=Math.toRadians(getYRot());
        double drivenSpeed=launch?trackSpeed*2:trackSpeed;
        var velocity=magnetic
            ?new DrivingPhysics.State(-Math.sin(heading)*drivenSpeed,Math.cos(heading)*drivenSpeed,getYRot())
            :new DrivingPhysics.State(old.x,old.z,getYRot());
        var driveControls=magnetic
            ?new DrivingPhysics.Input(physicalControls.throttle(),0,physicalControls.handbrake()):physicalControls;
        var next=DrivingPhysics.step(velocity,driveControls,handling,magnetic?1.35:surfaceGrip(surface),magnetic||onGround());
        if(magnetic){
            entityData.set(STUNT_ROLL,0F);
            entityData.set(STUNT_PITCH,0F);
        }else updateStunts(active,controls,oldSpeed);
        if(lanePosition!=null && assist() && physicalControls.throttle()>=0 && !isInWater()){
            next=laneAssist.guide(network,lanePosition,point,next,
                physicalControls.steering(),arcadeDrift,oldSpeed,junctionAssist());
        }else if(magnetic || !active || isInWater() || physicalControls.throttle()<0) laneAssist.clear();
        else laneAssist.disengage();
        if(arcadeDrift && !laneAssist.engaged()){
            double magnitude=Math.hypot(next.vx(),next.vz());
            if(magnitude>.001 && magnitude<oldSpeed)
                next=new DrivingPhysics.State(next.vx()*oldSpeed/magnitude,next.vz()*oldSpeed/magnitude,next.yaw());
        }
        if(guidance!=null&&!magnetic){
            var aim=guidance.heading();
            double magnitude=Math.min(guidance.limit(),Math.hypot(next.vx(),next.vz()));
            if(aim!=null&&aim.horizontal()>.02&&magnitude>.001){
                double yaw=Math.toDegrees(Math.atan2(-aim.x(),aim.z()));
                float turn=(float)Mth.wrapDegrees(yaw-next.yaw());
                double delta=Math.clamp(turn,-12,12);
                double bearing=Math.toRadians(next.yaw()+delta);
                next=new DrivingPhysics.State(-Math.sin(bearing)*magnitude,Math.cos(bearing)*magnitude,next.yaw()+delta);
                controls=new DrivingPhysics.Input(controls.throttle(),Math.clamp(turn/24,-1,1),controls.handbrake());
            }else next=new DrivingPhysics.State(0,0,next.yaw());
        }
        boolean routed=guidance!=null&&guidance.heading()!=null;
        boolean skipDecor=routed||assist()&&(laneAssist.engaged()||magnetic&&active&&physicalControls.throttle()>=0);
        entityData.set(GUIDED,skipDecor);
        if(!skipDecor&&!magnetic)recoverRoutePosition();
        entityData.set(IGNORE_ROADSIDE_DECOR,skipDecor);
        if(trailer!=null)trailer.entityData.set(IGNORE_ROADSIDE_DECOR,skipDecor);
        double speedLimit=Math.min(advice.limit(),cruiseLimit);
        if(Double.isFinite(speedLimit)){
            double magnitude=Math.hypot(next.vx(),next.vz());
            double allowed=Math.max(speedLimit,oldSpeed-.035);
            if(magnitude>allowed&&magnitude>.0001)next=new DrivingPhysics.State(next.vx()*allowed/magnitude,next.vz()*allowed/magnitude,next.yaw());
        }
        float yawBefore=getYRot();
        setYRot((float)Mth.wrapDegrees(next.yaw()));
        setBoundingBox(makeBoundingBox());
        double vy=Math.max(-1.5,old.y-model().gravity(drivingClass()));
        if(isInWater()) {next=new DrivingPhysics.State(next.vx()*.65,next.vz()*.65,next.yaw());vy=-.03;}
        setDeltaMovement(next.vx(),vy,next.vz());
        Vec3 wanted=hitch.limitBacking(getDeltaMovement());
        setDeltaMovement(wanted);
        AABB destination=getBoundingBox().move(wanted).inflate(.1);
        for(double x:new double[]{destination.minX,destination.maxX})for(double z:new double[]{destination.minZ,destination.maxZ})
            if(!level().hasChunkAt(BlockPos.containing(x,getY(),z))){setDeltaMovement(0,vy,0);wanted=getDeltaMovement();}
        double advance=wanted.x*-Math.sin(heading)+wanted.z*Math.cos(heading);
        if(magnetic&&guidance!=null)advance=Math.clamp(advance,0,guidance.limit());
        boolean mounted=magnetic&&MagneticMotion.drive(this,advance,physicalControls.steering(),
            guidance!=null,guidance==null?null:guidance.exit(),guidance==null?-1:guidance.lane(),skipDecor);
        entityData.set(MAGNET,mounted?(boostTicks>0?2:1):0);
        entityData.set(TRACK_ROLL,mounted?MagneticMotion.roll(this):0F);
        if(mounted)entityData.set(BODY_OFFSET,0F);
        else{
            Vec3 movement=magnetic?getDeltaMovement():wanted;
            if(skipDecor&&(routed||laneAssist.engaged())){
                if(clearRoutePosition())lastClearRoutePosition=position();
                withRouteSweep(getBoundingBox().expandTowards(movement.x,0,movement.z),
                    ()->move(MoverType.SELF,movement));
                if(clearRoutePosition())lastClearRoutePosition=position();
            }else move(MoverType.SELF,movement);
            if(horizontalCollision)setDeltaMovement(0,getDeltaMovement().y,0);
            if(verticalCollision)setDeltaMovement(getDeltaMovement().x(),0,getDeltaMovement().z);
        }
        if(onGround()&&!mounted&&model().tractor())updateBodyContact();
        boolean trailerBlocked=model().tractor()&&hitch.linked()&&!mounted&&(trailer==null||!hitch.tow(trailer,beforeMove,yawBefore,pitchBefore,offsetBefore));
        if(trailerBlocked){
            setYRot(yawBefore);
            setXRot(pitchBefore);
            entityData.set(BODY_OFFSET,offsetBefore);
            setPos(beforeMove.x,beforeMove.y,beforeMove.z);
            setDeltaMovement(Vec3.ZERO);
        }
        float signed=mounted?(float)MagneticMotion.speed(this):
            (float)(getDeltaMovement().x*-Math.sin(Math.toRadians(getYRot()))+getDeltaMovement().z*Math.cos(Math.toRadians(getYRot())));
        if(laneAssist.engaged())signed=(float)Math.copySign(getDeltaMovement().horizontalDistance(),signed);
        if(model().articulated()&&!mounted){
            entityData.set(REAR_PITCH,0F);
            entityData.set(REAR_ROLL,0F);
        }
        if(model().articulated()&&!mounted&&Math.abs(signed)>.002F){
            double hinge=entityData.get(ARTICULATION);
            double turn=Math.toRadians(Mth.wrapDegrees(getYRot()-yawBefore));
            // Follow the hinge displacement with the unsteered rear axle.
            double correction=turn*(1+3.3/3.7)-signed*Math.sin(hinge)/3.7;
            entityData.set(ARTICULATION,(float)Math.clamp(hinge+correction,-Math.PI/6,Math.PI/6));
        }
        float slideTarget=arcadeDrift&&!horizontalCollision?controls.steering()*Math.min(1F,Math.abs(signed)/.24F):0;
        entityData.set(SLIDE,slide()+(slideTarget-slide())*.27F);
        float roadSpeed=Math.abs(signed);
        float ratio=(float)(roadSpeed/handling(false).maxForward());
        int gear=gear();
        if(shiftTicks>0)shiftTicks--;
        boolean singleSpeed=model()==VehicleModel.ALPHA_GP||model()==VehicleModel.CYBER_CYCLE;
        if(singleSpeed||signed<-.015F||roadSpeed<.025F){
            gear=1;
        }else if(onGround()&&!arcadeDrift&&shiftTicks==0){
            int nextGear=AutomaticGearbox.nextGear(gear,ratio);
            if(nextGear!=gear){gear=nextGear;shiftTicks=6;}
        }
        entityData.set(GEAR,gear);
        float loadTarget=stationaryRev?.94F:active&&!physicalControls.handbrake()?Math.max(0,physicalControls.throttle()):0;
        float motorTarget=0;
        if(singleSpeed)motorTarget=active?Math.clamp(ratio*.88F+loadTarget*.12F,0,1):0;
        else if(stationaryRev)motorTarget=1;
        else if(active)motorTarget=AutomaticGearbox.rpm(gear,ratio,loadTarget);
        if(shiftTicks>0&&!stationaryRev)loadTarget*=.48F;
        entityData.set(RPM,rpm()+(motorTarget-rpm())*(motorTarget>rpm()?.19F:.31F));
        entityData.set(LOAD,motorLoad()+(loadTarget-motorLoad())*.22F);
        entityData.set(SPEED,signed);entityData.set(STEER,controls.steering());
        boolean wasBraking=braking();
        entityData.set(BRAKING,trailerBlocked||controls.handbrake()||controls.throttle()*signed<-.005);
        if(model().tractor()&&!wasBraking&&braking()&&oldSpeed>.055)
            level().playSound(null,blockPosition(),VehicleSounds.SEMI_BRAKE.get(),SoundSource.NEUTRAL,.75F,1);
        if(trailer!=null)trailer.updateTrailerSignals(this,trailerBlocked?0:trailer.speed());
        // Keep launch attitude between contacts. The vanilla collision hull stays axis aligned.
        if(onGround()&&!mounted&&!model().tractor())updateBodyContact();
        hasImpulse=true;
    }
    private void updateBodyContact(){
        var contact=RoadContact.sample(this);
        if(contact==null)return;
        setXRot(Mth.lerp(.65F,getXRot(),contact.pitch()));
        entityData.set(BODY_OFFSET,Mth.lerp(.65F,entityData.get(BODY_OFFSET),contact.offset()));
    }
    public void followMagneticArticulation(V3 rear,V3 rearUp,V3 forward,V3 up){
        var right=dev.jonny.createroads.magnetic.MagneticTrack.cross(up,forward);
        double yaw=Math.atan2(-rear.dot(right),rear.dot(forward));
        double pitch=-Math.asin(Math.clamp(rear.dot(up),-1,1));
        var rearRight=dev.jonny.createroads.magnetic.MagneticTrack.cross(up,rear).normalized();
        var levelUp=dev.jonny.createroads.magnetic.MagneticTrack.cross(rear,rearRight);
        double roll=Math.atan2(-rearUp.dot(rearRight),rearUp.dot(levelUp));
        entityData.set(ARTICULATION,(float)Math.clamp(yaw,-Math.PI/6,Math.PI/6));
        entityData.set(REAR_PITCH,(float)Math.clamp(pitch,-Math.PI/4,Math.PI/4));
        entityData.set(REAR_ROLL,(float)Math.clamp(roll,-Math.PI/3,Math.PI/3));
    }

    public void followMagneticTruck(RoadVehicle truck,Vec3 at,V3 axis,V3 up,float speed){
        double horizontal=axis.horizontal();
        float yaw=horizontal<1e-6?getYRot():(float)Math.toDegrees(Math.atan2(-axis.x(),axis.z()));
        float pitch=(float)-Math.toDegrees(Math.atan2(axis.y(),horizontal));
        if(Math.abs(Mth.wrapDegrees(yaw-getYRot()))>90){yaw+=180;pitch=180-pitch;}
        followTruck(at,yaw,pitch);
        double y=Math.toRadians(yaw),p=Math.toRadians(pitch);
        var right=new V3(Math.cos(y),0,Math.sin(y));
        var baseline=new V3(-Math.sin(y)*Math.sin(p),Math.cos(p),Math.cos(y)*Math.sin(p));
        entityData.set(TRACK_ROLL,(float)Math.toDegrees(Math.atan2(-up.dot(right),up.dot(baseline))));
        entityData.set(MAGNET,1);
        setOnGround(true);
        fallDistance=0;
        updateTrailerSignals(truck,speed);
    }

    void followTruck(Vec3 at,float yaw,float pitch){
        moveTo(at.x,at.y,at.z,yaw,pitch);
        entityData.set(MAGNET,0);
        entityData.set(TRACK_ROLL,0F);
        entityData.set(BODY_OFFSET,0F);
        setDeltaMovement(Vec3.ZERO);
    }
    private void updateStunts(boolean active,DrivingPhysics.Input controls,double speed){
        float roll=entityData.get(STUNT_ROLL),pitch=entityData.get(STUNT_PITCH);
        if(!onGround()&&active&&sprintHeld&&speed>.09&&model().kind!=VehicleModel.Kind.SERVICE){
            entityData.set(STUNT_ROLL,Mth.wrapDegrees(roll-20*controls.steering()));
            entityData.set(STUNT_PITCH,Mth.wrapDegrees(pitch-15*controls.throttle()));
            return;
        }
        float lean=0,wheelie=0;
        if(onGround()&&model().motorcycle()&&active){
            lean=controls.steering()*(float)Math.min(36,speed*26);
            if(sprintHeld&&controls.throttle()>0&&speed>.10&&!controls.handbrake())wheelie=-14;
        }
        entityData.set(STUNT_ROLL,Mth.rotLerp(.28F,roll,lean));
        entityData.set(STUNT_PITCH,Mth.rotLerp(.25F,pitch,wheelie));
    }

    private boolean offRoad(){
        var state=level().getBlockState(BlockPos.containing(getX(),getY()-.12,getZ()));
        return state.is(BlockTags.DIRT)||state.is(Blocks.GRAVEL)||state.is(Blocks.SAND)
            ||state.is(Blocks.MUD)||state.is(Blocks.MUDDY_MANGROVE_ROOTS)||state.is(Blocks.GRASS_BLOCK);
    }
    private double surfaceGrip(RoadSettings.Surface surface){
        if((surface!=null&&surface.loose()))return .68;
        if(surface!=null)return level().isRainingAt(blockPosition().above())?.80:1;
        var state=level().getBlockState(BlockPos.containing(getX(),getY()-.12,getZ()));
        if(state.is(Blocks.ICE)||state.is(Blocks.PACKED_ICE)||state.is(Blocks.BLUE_ICE))return .20;
        if(state.is(Blocks.MUD)||state.is(Blocks.MUDDY_MANGROVE_ROOTS))return .43;
        if(state.is(Blocks.GRAVEL)||state.is(Blocks.SAND))return .62;
        if(state.is(BlockTags.DIRT)||state.is(Blocks.SNOW)||state.is(Blocks.SNOW_BLOCK))return .72;
        return level().isRainingAt(blockPosition().above())?.80:1;
    }
    @Override public float maxUpStep(){return .6F;}
    @Override public boolean canBeCollidedWith(){return true;}
    @Override public boolean isPickable(){return true;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isControlledByLocalInstance(){return false;}
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(1.7,1,1.7);}
    @Override protected AABB makeBoundingBox(){
        // Conservative rotated rectangle, not an articulated or oriented-box physics solver.
        return hull(position(),getYRot());
    }
    AABB hull(Vec3 center,float yaw){
        double s=Math.abs(Math.sin(Math.toRadians(yaw))),c=Math.abs(Math.cos(Math.toRadians(yaw)));
        var spec=model();
        double x=(s*spec.length+c*spec.width)/2,z=(c*spec.length+s*spec.width)/2;
        return new AABB(center.x-x,center.y,center.z-z,center.x+x,center.y+spec.height,center.z+z);
    }
    @Override protected boolean canAddPassenger(Entity passenger){return getPassengers().size()<model().seats()-(trafficDriven()&&model().cityBus()?1:0) && passenger instanceof Player;}
    @Override public boolean canCollideWith(Entity other){
        if(hitch.sharesLink(other))return false;
        if(other instanceof RoadVehicle vehicle&&(TrailerHitch.dockingPair(this,vehicle)
            ||TrailerHitch.dockingPair(vehicle,this)))return false;
        return super.canCollideWith(other);
    }

    @Override public void remove(RemovalReason reason){
        if(!level().isClientSide&&reason.shouldDestroy()&&model().trailer()&&cargoCount()>0){
            for(int i=0;i<cargo.getSlots();i++){
                var stack=cargo.extractItem(i,cargo.getSlotLimit(i),false);
                if(!stack.isEmpty())spawnAtLocation(stack);
            }
        }
        if(!level().isClientSide&&hitch.linked()&&(reason.shouldDestroy()||reason==RemovalReason.CHANGED_DIMENSION))
            hitch.disconnect();
        super.remove(reason);
    }

    private InteractionResult interactTrailer(Player player,InteractionHand hand){
        boolean wrench=isWrench(player.getItemInHand(hand));
        if(!wrench&&!player.getItemInHand(hand).isEmpty())return InteractionResult.PASS;
        if(!level().isClientSide){
            if(!level().mayInteract(player,blockPosition()))return InteractionResult.FAIL;
            if(Math.abs(speed())>.035){
                player.displayClientMessage(Component.translatable("message.create_roads.hitch.stopped"),true);
            }else if(wrench){
                boolean invert=!entityData.get(TRAILER_INVERT);
                entityData.set(TRAILER_INVERT,invert);
                player.displayClientMessage(Component.translatable(invert?
                    "message.create_roads.hitch.paint_swapped":"message.create_roads.hitch.paint_matched"),true);
            }else if(player.isShiftKeyDown()&&hitch.linked()){
                player.displayClientMessage(Component.literal("Trailer cargo: "+cargoCount()+" items"),true);
            }else if(hitch.linked()){
                hitch.disconnect();
                player.displayClientMessage(Component.translatable("message.create_roads.hitch.detached"),true);
            }else{
                player.displayClientMessage(Component.translatable(hitch.connectNearest()?
                    "message.create_roads.hitch.attached":"message.create_roads.hitch.align"),true);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public boolean skipAttackInteraction(Entity attacker){
        if(!(attacker instanceof Player player)||!player.isShiftKeyDown()||!getPassengers().isEmpty())
            return super.skipAttackInteraction(attacker);
        if(hitch.linked()||trafficDriven())return true;
        if(!level().isClientSide){
            if(!player.isCreative())spawnAtLocation(getPickResult());
            discard();
        }
        return true;
    }

    @Override public InteractionResult interact(Player player,InteractionHand hand){
        if(model().trailer()&&hitch.linked()){
            var towing=hitch.partner();
            if(towing!=null&&towing.trafficDriven())return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if(model().trailer()&&(!player.isSecondaryUseActive()||hitch.linked()))return interactTrailer(player,hand);
        if(model().tractor()&&hitch.linked()&&player.isSecondaryUseActive()&&isWrench(player.getItemInHand(hand))){
            if(!level().isClientSide&&level().mayInteract(player,blockPosition())&&Math.abs(speed())<.035){
                hitch.disconnect();
                player.displayClientMessage(Component.translatable("message.create_roads.hitch.detached"),true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if(trafficDriven()&&player.isSecondaryUseActive())return InteractionResult.PASS;
        if(player.isSecondaryUseActive() && (player.getItemInHand(hand).isEmpty()||isWrench(player.getItemInHand(hand)))){
            if(!level().isClientSide && !hitch.linked() && getPassengers().isEmpty() && getDeltaMovement().horizontalDistance()<.015){
                if(!player.isCreative())spawnAtLocation(getPickResult());discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if(player.isSecondaryUseActive())return InteractionResult.PASS;
        if(!level().isClientSide && canAddPassenger(player)
            && (!model().cityBus()&&!trafficDriven()||Math.abs(speed())<.025)) player.startRiding(this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public InteractionResult interactAt(Player player,Vec3 hit,InteractionHand hand){
        if(!model().cityBus()||player.isSecondaryUseActive())return InteractionResult.PASS;
        if(Math.abs(speed())>=.025)return InteractionResult.PASS;
        if(!level().isClientSide&&canAddPassenger(player)){
            Vec3 local=new Vec3(bodyOrientation(1).conjugate().transform(hit.toVector3f()));
            double best=Double.POSITIVE_INFINITY;
            for(int i=trafficDriven()?1:0;i<model().seats();i++){
                if(busSeats.containsValue(i))continue;
                Vec3 at=articulatedSeat(model().seat(i));
                double dist=Math.pow(at.x-local.x,2)+Math.pow(at.z-local.z,2);
                if(dist<best){best=dist;requestedSeat=i;}
            }
            try{player.startRiding(this);}finally{requestedSeat=-1;}
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    public static boolean isWrench(ItemStack stack){
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("create")&&id.getPath().equals("wrench");
    }
    public org.joml.Quaternionf bodyOrientation(float partial){
        float radians=(float)(Math.PI/180);
        return new org.joml.Quaternionf()
            .rotateY(-Mth.rotLerp(partial,yRotO,getYRot())*radians)
            .rotateX((bodyPitch(partial)+stuntPitch(partial))*radians)
            .rotateY(-slide()*31*radians)
            .rotateZ((stuntRoll(partial)+trackRoll(partial))*radians);
    }

    // Vanilla's mounted player has a 12-pixel hip pivot and a .9375 render scale.
    private static final double RIDER_HIP_HEIGHT=.704;

    public Vec3 cockpitEye(Entity passenger){
        Vec3 seat=articulatedSeat(model().seat(Math.max(0,seatIndex(passenger))));
        double eye=passenger.getEyeHeight();
        if(model().motorcycle())eye-=RIDER_HIP_HEIGHT;
        return new Vec3(mirrorCabin()?-seat.x:seat.x,seat.y+eye+(focusRally()?.125:0),seat.z);
    }

    @Override protected void positionRider(Entity passenger,MoveFunction move){
        if(!hasPassenger(passenger))return;
        if(model().motorcycle()){
            Vec3 hips=new Vec3(bodyOrientation(1).transform(model().seat(0).toVector3f()));
            move.accept(passenger,getX()+hips.x,getY()+hips.y-RIDER_HIP_HEIGHT+bodyOffset(1),getZ()+hips.z);
            return;
        }
        Vec3 eye=new Vec3(bodyOrientation(1).transform(cockpitEye(passenger).toVector3f()));
        move.accept(passenger,getX()+eye.x,getY()+eye.y-passenger.getEyeHeight()+bodyOffset(1),getZ()+eye.z);
    }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger){
        if(model().cityBus()){
            // The imported city bus has curb-side doors ahead of the front axle and at mid-body.
            double[] doors=model().articulated()?new double[]{-5.15,3.20,8.27}:new double[]{4.77,-.30};
            Vec3 seat=articulatedSeat(model().seat(Math.max(0,seatIndex(passenger))));
            java.util.Arrays.sort(doors);
            if(Math.abs(seat.z-doors[doors.length-1])<Math.abs(seat.z-doors[0])){
                double far=doors[0];doors[0]=doors[doors.length-1];doors[doors.length-1]=far;
            }
            for(double door:doors)for(double dy:new double[]{0,1,2}){
                Vec3 offset=articulatedSeat(new Vec3(-model().width/2-.65,dy,door)).yRot((float)-Math.toRadians(getYRot()));
                Vec3 pos=position().add(offset);
                AABB box=passenger.getDimensions(Pose.STANDING).makeBoundingBox(pos);
                BlockPos floor=BlockPos.containing(pos).below();
                if(level().noCollision(passenger,box)&&!level().getBlockState(floor).getCollisionShape(level(),floor).isEmpty())
                    return pos;
            }
        }
        for(int sign:new int[]{1,-1})for(double dy:new double[]{0,1,2}){
            Vec3 offset=new Vec3(sign*(model().width/2+.65),dy,0).yRot((float)-Math.toRadians(getYRot()));
            Vec3 pos=position().add(offset);
            AABB box=passenger.getDimensions(Pose.STANDING).makeBoundingBox(pos);
            if(level().noCollision(passenger,box)&&!level().getBlockState(BlockPos.containing(pos).below()).getCollisionShape(level(),BlockPos.containing(pos).below()).isEmpty())
                return pos;
        }
        return position().add(0,2,0);
    }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps){
        targetX=x;targetY=y;targetZ=z;targetYaw=yaw;targetPitch=pitch;lerpSteps=Math.clamp(steps,1,5);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag){
        setModel(VehicleModel.byId(tag.getString("VehicleType")));readCustomization(tag);entityData.set(DRIFT_ENABLED,tag.getBoolean("DriftEnabled"));
        entityData.set(LIGHTS,tag.getBoolean("Headlights"));
        boolean up=!tag.contains("RoofUp")||tag.getBoolean("RoofUp");
        entityData.set(ROOF_UP,up);
        roofTicks=up?ROOF_TRAVEL:0;
        entityData.set(ROOF_TICKS,roofTicks);
        setHeadlightColor(Math.clamp(tag.getInt("HeadlightColor"),0,15));
        String station=tag.getString("Station");
        setStation(station.length()<=36?station:"");
        setJunctionAssist(!tag.contains("JunctionAssist")||tag.getBoolean("JunctionAssist"));
        setAssist(tag.getBoolean("LaneAssist"));setBrakeAssist(tag.contains("BrakingAssist")?tag.getBoolean("BrakingAssist"):model().hasPaint());setAutoDrift(Math.clamp(tag.getInt("AutoDrift"),0,3));
        if(model().tractor()||model().trailer())hitch.read(tag);
        if(model().trailer()&&tag.contains("TrailerCargo"))cargo.deserializeNBT(registryAccess(),tag.getCompound("TrailerCargo"));
        traffic=!model().trailer()&&tag.contains("RoadTraffic",net.minecraft.nbt.Tag.TAG_COMPOUND)
            ?RoadTraffic.restore(tag.getCompound("RoadTraffic")):null;
        entityData.set(TRAFFIC,traffic!=null);
        if(model().articulated())entityData.set(ARTICULATION,Math.clamp(tag.getFloat("Articulation"),-(float)Math.PI/6,(float)Math.PI/6));
        // Motion is saved by Entity; controls intentionally expire across reloads.
        input=DrivingPhysics.Input.ZERO;inputAt=-100;
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag){
        tag.putBoolean("JunctionAssist",junctionAssist());
        tag.putBoolean("BrakingAssist",brakeAssist());tag.putInt("AutoDrift",autoDrift());tag.putBoolean("RoofUp",roofUp());tag.putInt("HeadlightColor",headlightColor());
        if(model().tractor()||model().trailer())hitch.write(tag);
        if(model().trailer()&&cargoCount()>0)tag.put("TrailerCargo",cargo.serializeNBT(registryAccess()));
        if(traffic!=null)tag.put("RoadTraffic",traffic.save());
        if(model().articulated())tag.putFloat("Articulation",articulation(1));
        tag.putString("Station",station());tag.putBoolean("LaneAssist",assist());
        writeCustomization(tag);tag.putBoolean("DriftEnabled",entityData.get(DRIFT_ENABLED));
        tag.putInt("RoadsSchema",3);tag.putString("VehicleType",model().id);tag.putBoolean("Headlights",headlights());
    }
    @Override public ItemStack getPickResult(){var item=new ItemStack(VehicleRegistration.VEHICLE_ITEMS.get(model()).get());
        if(model().hasPaint()||rightHandDrive())item.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
            net.minecraft.world.item.component.CustomData.of(writeCustomization(new CompoundTag())));
        return item;}
}

