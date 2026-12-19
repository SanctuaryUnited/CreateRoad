package com.sanctuary.roads.client;

import com.mojang.logging.LogUtils;
import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.compat.CsuRadio;
import com.sanctuary.roads.network.VehicleOptions;
import com.sanctuary.roads.vehicle.RoadVehicle;
import com.sanctuary.roads.vehicle.VehicleSounds;
import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid=VehicleRegistration.ID,value=Dist.CLIENT)
public final class VehicleAudio {
    private static final Map<RoadVehicle,DrivingSound[]> ACTIVE = new IdentityHashMap<>();
    private static final Map<RoadVehicle,DrivingSound> MAGNETIC = new IdentityHashMap<>();
    private static Map<String,CsuRadio.Station> available=Map.of();
    private static List<CsuRadio.Station> choices=List.of();
    private static RoadVehicle occupant;
    private static Object level;
    private static CabinRadio radio;
    private static int ticks,queryAt,retryAt;
    private static boolean listingReady;

    private VehicleAudio() {}
    private record RadioApi(Method open,Method preferences,Field streamerMode,Field volume) {
        static RadioApi locate(){
            if(!ModList.get().isLoaded(CsuRadio.MOD))return null;
            try{
                var streams=Class.forName(CsuRadio.PACKAGE+"radio.client.SharedRadioStreams");
                var settings=Class.forName(CsuRadio.PACKAGE+"client.StationClientSettings");
                return new RadioApi(streams.getMethod("open",String.class),settings.getMethod("get"),
                    settings.getField("streamerMode"),settings.getField("radioVolume"));
            }catch(ReflectiveOperationException|LinkageError e){
                LogUtils.getLogger().warn("Create: Roads could not find CSU's shared radio playback",e);
                return null;
            }
        }
        float localVolume(){
            try{
                Object settings=preferences.invoke(null);
                return streamerMode.getBoolean(settings)?0:(float)volume.getDouble(settings);
            }catch(ReflectiveOperationException e){return 0;}
        }
        @SuppressWarnings("unchecked")
        CompletableFuture<AudioStream> stream(String url){
            try{return (CompletableFuture<AudioStream>)open.invoke(null,url);}
            catch(ReflectiveOperationException e){return CompletableFuture.failedFuture(e);}
        }
    }
    private static final class Playback { static final RadioApi API=RadioApi.locate(); }
    static boolean supported(){return Playback.API!=null;}
    static List<CsuRadio.Station> choices(){return choices;}
    static boolean listingReady(){return listingReady;}
    static void refreshCatalog(){queryAt=0;}
    static String radioStatus(RoadVehicle car){
        if(!supported())return "Requires CSU V18.4";
        if(car.station().isEmpty())return "Off";
        var chosen=available.get(car.station());
        if(chosen==null)return listingReady?"Station unavailable":"Loading station…";
        if(Playback.API.localVolume()==0)return chosen.name()+" (muted)";
        return chosen.name();
    }
    public static void receive(VehicleOptions.Catalog packet){
        var mc=Minecraft.getInstance();
        if(mc.player==null || !(mc.player.getVehicle() instanceof RoadVehicle car) || car.getId()!=packet.vehicle())return;
        if(packet.full()){
            choices=packet.stations();listingReady=true;
        }else if(car.driver()!=mc.player)choices=List.of();
        var result=new HashMap<String,CsuRadio.Station>();
        for(var station:packet.stations())result.put(station.id(),station);
        available=Map.copyOf(result);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        ticks++;
        if(level!=mc.level || mc.player==null){
            ACTIVE.values().forEach(sounds->Arrays.stream(sounds).forEach(DrivingSound::end));
            ACTIVE.clear();
            MAGNETIC.values().forEach(DrivingSound::end);MAGNETIC.clear();
            changeOccupant(null);level=mc.level;
        }
        if(mc.level==null || mc.player==null)return;
        var riding=mc.player.getVehicle() instanceof RoadVehicle car?car:null;
        if(riding!=occupant)changeOccupant(riding);
        if (!RoadClientSettings.enabled("vehicle_audio")) {
            ACTIVE.values().forEach(sounds -> Arrays.stream(sounds).forEach(DrivingSound::end));
            ACTIVE.clear();
            MAGNETIC.values().forEach(DrivingSound::end);
            MAGNETIC.clear();
        } else if(ticks%5==0){
            var near=mc.level.getEntitiesOfClass(RoadVehicle.class,mc.player.getBoundingBox().inflate(35),
                car->car.rpm()>.025F || car.magneticMode()>0 || car==riding).stream().sorted(Comparator.comparingDouble(mc.player::distanceToSqr)).limit(16).toList();
            ACTIVE.entrySet().removeIf(entry->{
                if(near.contains(entry.getKey()))return false;
                Arrays.stream(entry.getValue()).forEach(DrivingSound::end);return true;
            });
            MAGNETIC.entrySet().removeIf(entry->{
                if(near.contains(entry.getKey())&&(entry.getKey().magneticMode()>0||entry.getValue().isFading())&&!entry.getValue().isStopped())return false;
                entry.getValue().end();return true;
            });
            for(var car:near) {
                if(car.magneticMode()>0&&!MAGNETIC.containsKey(car)){
                    var hum=new DrivingSound(car,VehicleSounds.MAGNET.get(),3);
                    MAGNETIC.put(car,hum);
                    mc.getSoundManager().play(hum);
                }
                var sounds=ACTIVE.computeIfAbsent(car,c->chargerVolume(c)>0
                    ?new DrivingSound[]{new DrivingSound(c,engine(c),0),new DrivingSound(c,VehicleSounds.WHINE.get(),1),
                        new DrivingSound(c,VehicleSounds.TIRES.get(),2)}
                    :new DrivingSound[]{new DrivingSound(c,engine(c),0),new DrivingSound(c,VehicleSounds.TIRES.get(),2)});
                for(int i=0;i<sounds.length;i++)if(sounds[i].isStopped() ||
                    (!mc.getSoundManager().isActive(sounds[i])&&sounds[i].age>22)){
                    sounds[i].end();sounds[i]=new DrivingSound(car,sounds[i].event,sounds[i].layer);
                }
                for(var sound:sounds)if(sound.age==0){mc.getSoundManager().play(sound);sound.age++;}
            }
        }
        if(riding==null || !supported())return;
        boolean full=mc.screen instanceof CoupeScreen && riding.driver()==mc.player;
        if(ticks>=queryAt && (full || !riding.station().isEmpty())){
            PacketDistributor.sendToServer(new VehicleOptions.CatalogRequest(riding.getId(),full));
            queryAt=ticks+(full?20:40);
        }
        var station=available.get(riding.station());
        boolean audible=station!=null && Playback.API.localVolume()>0;
        if(radio!=null && (!audible || !radio.station.equals(station) || radio.isStopped())){
            boolean failed=radio.isStopped() && audible && radio.station.equals(station);
            radio.end();radio=null;
            if(failed)retryAt=ticks+120;
        }
        if(audible && radio==null && ticks>=retryAt){
            radio=new CabinRadio(riding,station);
            mc.getSoundManager().play(radio);
        }
    }
    private static void changeOccupant(RoadVehicle next){
        if(radio!=null){radio.end();radio=null;}
        occupant=next;available=Map.of();choices=List.of();listingReady=false;queryAt=0;retryAt=0;
    }
    private abstract static class CarSound extends AbstractTickableSoundInstance {
        final RoadVehicle car;
        CarSound(RoadVehicle car,SoundEvent event,SoundSource source){
            super(event,source,RandomSource.create());
            this.car=car;delay=0;follow();
        }
        final void follow(){x=car.getX();y=car.getY()+.72;z=car.getZ();}
        @Override public boolean canStartSilent(){return true;}
        void end(){stop();Minecraft.getInstance().getSoundManager().stop(this);}
    }
    private static SoundEvent engine(RoadVehicle car){
        if(car.model().tractor())return VehicleSounds.SEMI_DIESEL.get();
        if(car.model().electric())return VehicleSounds.ELECTRIC.get();
        return switch(car.model()){
            case HURACAN -> VehicleSounds.V10.get();
            case RXR_DEMON -> VehicleSounds.MOTOR.get();
            case REVUELTO -> VehicleSounds.V12.get();
            case URUS, CORVETTE_C8 -> VehicleSounds.V8.get();
            default -> VehicleSounds.MOTOR.get();
        };
    }

    private static float chargerVolume(RoadVehicle car){
        return switch(car.model()){
            case TRAILCAT -> .58F;
            case BRONCO,BRONCO_RALLY -> .38F;
            default -> 0F;
        };
    }
    private static final class DrivingSound extends CarSound {
        final SoundEvent event;
        final int layer;
        boolean isFading(){return volume>.02F;}
        int age;
        DrivingSound(RoadVehicle car,SoundEvent event,int layer){
            super(car,event,SoundSource.NEUTRAL);this.event=event;this.layer=layer;looping=true;volume=.001F;
        }
        @Override public void tick(){
            age++;follow();
            if(car.isRemoved()||Minecraft.getInstance().level!=car.level()){stop();return;}
            float rpm=car.rpm(), load=car.motorLoad(), slide=Math.abs(car.slide());
            float target=switch(layer){
                case 0-> rpm<.01F?0:(car.model().electric()?.06F:.16F)+rpm*.28F+load*.13F;
                case 1-> chargerVolume(car)*load*(.21F+rpm);
                case 3->car.magneticMode()==2?.93F:car.magneticMode()==1?.61F:0;
                default-> slide*Math.min(1,Math.abs(car.speed())*3)*.75F;
            };
            volume+=(Math.max(.001F,target)-volume)*.32F;
            float note=switch(layer){
                case 0->.56F+rpm*1.31F;
                case 1->.63F+rpm*1.25F;
                case 3->car.magneticMode()==2?1.28F:.89F+Math.min(.25F,Math.abs(car.speed())*.12F);
                default->.83F+slide*.48F+Math.min(.15F,Math.abs(car.speed())*.25F);
            };
            pitch+=(note-pitch)*.42F;
        }
    }

    private static final class CabinRadio extends CarSound {
        final CsuRadio.Station station;
        volatile AudioStream decoder;
        volatile boolean canceled,failed;
        int age;
        CabinRadio(RoadVehicle car,CsuRadio.Station station){
            super(car,VehicleSounds.RADIO.get(),SoundSource.BLOCKS);
            this.station=station;looping=false;attenuation=Attenuation.NONE;volume=Playback.API.localVolume()*.65F;
        }
        @Override public void tick(){
            var mc=Minecraft.getInstance();
            follow();age++;
            if(failed || car.isRemoved() || mc.player==null || mc.player.getVehicle()!=car ||
               (age>80 && !mc.getSoundManager().isActive(this))){end();return;}
            volume=Playback.API.localVolume()*.65F;
        }
        @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers,Sound sound,boolean loop){
            return Playback.API.stream(station.url()).thenApply(stream->{
                decoder=stream;
                if(canceled){
                    close(stream);
                    throw new java.util.concurrent.CancellationException();
                }
                return stream;
            }).whenComplete((stream,error)->{if(error!=null&&!canceled)failed=true;});
        }
        @Override void end(){
            canceled=true;super.end();
            if(decoder!=null)close(decoder);
        }
        private static void close(AudioStream stream){
            try{stream.close();}catch(java.io.IOException ignored){}
        }
    }
}
