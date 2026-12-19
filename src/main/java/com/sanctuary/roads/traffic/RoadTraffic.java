package com.sanctuary.roads.traffic;

import com.sanctuary.roads.vehicle.RoadVehicle;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.magnetic.MagneticMotion;
import dev.jonny.createroads.magnetic.MagneticNetwork;
import com.sanctuary.roads.core.DrivingPhysics;
import dev.jonny.createroads.road.RoadNetwork;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

/** A server-owned driver's schedule and current route. A save stores the stop, not derived geometry. */
public final class RoadTraffic {
    public record Control(V3 heading,double limit,UUID magnetic,UUID exit,int lane) {
        static final Control WAIT=new Control(null,0,null,null,-1);
    }

    private static final int AMBIENT_TICKS=20*90;
    private final BlockPos source;
    private final List<BlockPos> stops;
    private final String line;
    private final boolean repeat;
    private TrafficRoutes.Route route;
    private BlockPos exit;
    private int index, age, waiting, retry, sample;
    private double[] arc;
    private boolean ended,plannedFreight,parked;
    private int cap, stuck;
    private List<VehicleSchedule.Step> instructions=List.of();
    private List<Integer> speeds=List.of();
    private V3 progressAnchor;
    private boolean attemptedMovement, plannedRecovery;
    private static final int STUCK_TICKS=20*Math.clamp(Integer.getInteger("create_roads.trafficStuckSeconds",60),15,600);
    private long epoch=-1, magneticRevision=-1;
    private String lastLine="",lastNext="",lastTerminus="";

    public RoadTraffic(BlockPos source,List<BlockPos> stops,String line,boolean repeat){
        this.source=source.immutable();
        this.stops=List.copyOf(stops);
        this.line=line;
        this.repeat=repeat;
    }
    public boolean from(BlockPos marker){return source.equals(marker);}

    public void configure(int mph,List<VehicleSchedule.Step> instructions,List<Integer> speeds){
        this.cap=Math.clamp(mph,0,120);
        this.instructions=List.copyOf(instructions);
        this.speeds=List.copyOf(speeds);
    }

    private VehicleSchedule.Step instruction(){return index<instructions.size()?instructions.get(index):null;}
    private boolean release(ServerLevel level,RoadVehicle car,TrafficMarker marker){
        var step=instruction();
        if(step==null||step.condition()==VehicleSchedule.Condition.STATION_DEFAULT)return waiting<=1&&marker.release(level,car);
        boolean timer=waiting<=1;
        boolean condition=switch(step.condition()){
            case REDSTONE -> level.hasNeighborSignal(marker.getBlockPos());
            case LOADED -> marker.loadReached(car);
            case EMPTY -> car.freightTrailer()!=null&&car.freightTrailer().cargoCount()==0;
            default -> timer;
        };
        if(step.condition()==VehicleSchedule.Condition.TIMER)return timer;
        if(step.value()==0)return condition;
        return step.either()?timer||condition:timer&&condition;
    }

    private Control driveAttempt(RoadVehicle car, V3 aim,double limit,boolean intentional){
        attemptedMovement=!intentional&&limit>.025&&aim!=null;
        var grip=MagneticMotion.trackId(car);
        var lane=route.first();
        UUID exit=null;
        for(var link:route.links()){
            var source=link.source().track();
            var target=link.target().track();
            if(source!=null&&source.id.equals(grip)&&target!=null&&!target.id.equals(grip)
                && arc[link.sample()]-arc[sample]<=12 && arc[sample]-arc[link.sample()]<=18)
                exit=target.id;
            if(link.sample()<=sample+2)lane=link.target();
            if(arc[link.sample()]-arc[sample]>12)break;
        }
        var planned=lane.track();
        int index=planned!=null?lane.index():-1;
        return new Control(aim,limit,planned==null?null:planned.id,exit,index);
    }

    private void watchProgress(RoadVehicle car){
        V3 position=new V3(car.getX(),car.getY(),car.getZ());
        if(progressAnchor==null||position.distance(progressAnchor)>.75){
            progressAnchor=position;stuck=0;plannedRecovery=false;
        }else if(attemptedMovement&&stuck<STUCK_TICKS)stuck++;
        attemptedMovement=false;
        if(stuck>=STUCK_TICKS/2&&!plannedRecovery){
            plannedRecovery=true;
            route=null;retry=0;
        }
        if(stuck>=STUCK_TICKS)car.removeTrafficRig();
    }

    public Control drive(RoadVehicle car, ServerLevel level, RoadNetwork network){
        if(age<Integer.MAX_VALUE)age++;
        watchProgress(car);
        if(car.isRemoved()||parked)return Control.WAIT;
        if(epoch!=network.epoch()||magneticRevision!=MagneticNetwork.routingRevision(level)){
            route=null;exit=null;epoch=network.epoch();magneticRevision=MagneticNetwork.routingRevision(level);retry=0;
        }
        BlockPos stop=!ended&&index<stops.size()?stops.get(index):null;
        var stopMarker=stop==null?null:stop(level,stop);
        boolean freight=stopMarker!=null&&stopMarker.freight();
        if(freight&&!plannedFreight&&route!=null){route=null;retry=0;}
        if(waiting>0&&stop!=null){
            TrafficMarker marker=stopMarker;
            if(marker==null){
                publish(car,"STOP UNAVAILABLE",terminus(level));
                return Control.WAIT;
            }
            publish(car,"Now at "+marker.name(),terminus(level));
            if(release(level,car,marker)){
                waiting=0;
                boolean home=instruction()!=null&&instruction().kind()==VehicleSchedule.Kind.HOME;
                index++;
                if(index>=stops.size()){
                    if(repeat)index=0;
                    else {ended=true;parked=home;}
                }
                route=null;
                exit=null;
                retry=0;
            }else if(waiting>1)waiting--;
            return Control.WAIT;
        }
        boolean retiring=ended||stops.isEmpty()&&age>=AMBIENT_TICKS;
        if(stop!=null)publish(car,"Next stop: "+station(level,stop),terminus(level));
        else if(ended)publish(car,"Out of service","Out of service");
        if(route==null){
            if(retry-->0){
                if(stops.isEmpty()&&MagneticMotion.trackId(car)==null)attemptedMovement=true;
                return Control.WAIT;
            }
            retry=24+car.getId()%12;
            plan(car,level,network,stop,retiring);
            if(route==null){
                // A missing/unreachable destination is route failure, not a scheduled wait.
                if(stops.isEmpty()&&MagneticMotion.trackId(car)==null)attemptedMovement=true;
                return Control.WAIT;
            }
        } else if(retiring&&exit==null&&retry--<=0){
            retry=39;
            var previous=route;
            var previousArc=arc;
            var previousSample=sample;
            plan(car,level,network,null,true);
            if(exit==null){route=previous;arc=previousArc;sample=previousSample;}
        }
        var points=route.points();
        V3 at=new V3(car.getX(),car.getY(),car.getZ());
        V3 goal=points.getLast();
        double toGoal=at.distance(goal);
        if(toGoal<.43&&Math.abs(at.y()-goal.y())<1){
            if(stop!=null){
                TrafficMarker marker=stopMarker;
                if(Math.abs(car.speed())<.045&&marker!=null){
                    var step=instruction();
                    waiting=step==null||step.condition()==VehicleSchedule.Condition.STATION_DEFAULT
                        ?Math.max(1,marker.dwell()):Math.max(1,step.value()*20);
                }
                if(marker==null){route=null;retry=35;}
                return Control.WAIT;
            }
            if(exit!=null){
                if(Math.abs(car.speed())<.045&&car.getPassengers().isEmpty()
                    &&marker(level,exit,TrafficBlock.Kind.DESPAWN)!=null){
                    car.removeTrafficRig();
                }else if(marker(level,exit,TrafficBlock.Kind.DESPAWN)==null){
                    route=null;exit=null;
                }
                return Control.WAIT;
            }
            route=null;retry=0;
            return Control.WAIT;
        }

        // Find the closest point on the next few route segments. Progress never jumps to an overpass.
        int nearest=sample;
        double progress=arc[sample],gap=Double.POSITIVE_INFINITY;
        for(int i=sample;i<Math.min(points.size()-1,sample+9);i++){
            var p=points.get(i);
            var delta=points.get(i+1).sub(p);
            double t=Math.clamp(at.sub(p).dot(delta)/Math.max(.001,delta.dot(delta)),0,1);
            double error=at.distance(p.add(delta.mul(t)));
            if(error<gap){gap=error;nearest=i;progress=arc[i]+delta.length()*t;}
        }
        sample=nearest;
        if(gap>5&&points.size()>1){route=null;retry=0;return Control.WAIT;}
        int look=Math.min(sample+1, points.size()-1);
        double lookAhead=1.4+Math.abs(car.speed())*4+(car.model().articulated()||car.model().tractor()?1.0:0);
        while(look<points.size()-1&&arc[look]<progress+lookAhead)look++;
        V3 aim=points.get(look).sub(at);
        double ahead=Math.max(toGoal,arc[arc.length-1]-progress);
        int mph=Math.min(cap>0?cap:(car.model().tractor()||car.model().cityBus()?13:17),index<speeds.size()?speeds.get(index):120);
        double max=Math.min(DrivingPhysics.fromMph(mph),car.model().tractor()||car.model().cityBus()?.74:.90);
        boolean brakingForTarget=stop!=null||exit!=null;
        double limit=brakingForTarget?Math.min(max,Math.sqrt(Math.max(0,ahead-.22)*.055)):max;
        boolean intentional=false;
        if(aim.length()>.1){
            var heading=MagneticMotion.travelHeading(car);
            double angle=heading==null?Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw(aim)-car.getYRot()))
                :Math.toDegrees(Math.acos(Math.clamp(heading.dot(aim.normalized()),-1,1)));
            limit*=Math.clamp(1-angle/140,.36,1);
            double queue=queueLimit(car,level,aim);
            intentional=queue<.035;
            limit=Math.min(limit,queue);
        }
        if (stops.isEmpty() && dev.jonny.createroads.race.Races.closedAt(level, points.get(look))
            && !dev.jonny.createroads.race.Races.closedAt(level, at)) {
            return driveAttempt(car,aim,0,true);
        }
        double signalLimit=dev.jonny.createroads.signals.Signals.routeLimit(level,car,points,sample,progress,arc);
        limit=Math.min(limit,signalLimit);
        intentional|=signalLimit<.035;
        for(var move:route.movements()){
            if(sample>=move.endIndex())continue;
            double gapAhead=arc[move.startIndex()]-progress-car.model().length*.5-.20;
            if(gapAhead>14)break;
            if(!IntersectionTraffic.permit(level,car,move,gapAhead<1.05)){
                limit=Math.min(limit,Math.sqrt(Math.max(0,gapAhead)*.052));
                intentional|=gapAhead<.45;
            }
            break;
        }
        for(var merge:route.merges()){
            if(sample>=merge.endIndex())continue;
            double gapAhead=arc[merge.startIndex()]-progress;
            if(gapAhead<3.5&&sample<=merge.startIndex()+1&&!mergeClear(car,level,merge)){
                limit=Math.min(limit,Math.sqrt(Math.max(0,gapAhead)*.052));
                intentional|=gapAhead<.4;
            }
            break;
        }
        return driveAttempt(car,aim,limit,intentional);
    }

    private void plan(RoadVehicle car,ServerLevel level,RoadNetwork network,BlockPos stop,boolean retiring){
        var nav=new TrafficRoutes(network,level,car.trafficWidth(),car.trafficLength());
        var look=car.getLookAngle();
        var heading=MagneticMotion.travelHeading(car);
        var here=nav.locate(new V3(car.getX(),car.getY(),car.getZ()),
            heading==null?new V3(look.x,0,look.z).normalized():heading,MagneticMotion.trackId(car));
        if(here==null)return;
        if(stop!=null){
            var target=stop(level,stop);
            plannedFreight=target!=null&&target.freight();
            var spot=nav.locate(TrafficMarker.point(plannedFreight?stop.above():stop),null);
            if(plannedFreight&&spot!=null){
                double offset=car.freightTowOffset();
                if(offset<=0||spot.lane().remaining(spot.distance())<offset+.12)return;
                spot=new TrafficRoutes.Spot(spot.lane(),spot.distance()+offset*spot.lane().direction());
            }
            accept(nav.route(here,spot));
            if(route==null)publish(car,"Route unavailable: "+station(level,stop),terminus(level));
        }
        else if(retiring){
            var exits=TrafficMarker.exits(level).stream()
                .filter(p->marker(level,p,TrafficBlock.Kind.DESPAWN)!=null)
                .sorted(Comparator.comparingDouble(p->p.distToCenterSqr(car.getX(),car.getY(),car.getZ())))
                .limit(12).toList();
            for(var candidate:exits){
                var routed=nav.route(here,nav.locate(TrafficMarker.point(candidate),null));
                if(routed!=null){exit=candidate;accept(routed);return;}
            }
            if(!ended)accept(nav.wander(here,new Random(level.random.nextLong())));
        }else accept(nav.wander(here,new Random(level.random.nextLong())));
    }

    private void accept(TrafficRoutes.Route next){
        if(next==null||next.points().isEmpty())return;
        route=next;
        sample=0;
        arc=new double[next.points().size()];
        for(int i=1;i<arc.length;i++)arc[i]=arc[i-1]+next.points().get(i-1).distance(next.points().get(i));
    }

    private static boolean mergeClear(RoadVehicle car,ServerLevel level,TrafficRoutes.Merge merge){
        var out=merge.out();
        var at=out.point();
        var f=out.forward();
        Vec3 end=new Vec3(at.x(),at.y(),at.z());
        double behind=car.trafficLength()+8;
        AABB area=new AABB(end,end).inflate(3,1.4,3).expandTowards(-f.x()*behind,0,-f.z()*behind);
        var ownTrailer=car.freightTrailer();
        for(var other:level.getEntitiesOfClass(RoadVehicle.class,area,v->v!=car&&v!=ownTrailer)){
            var delta=new V3(other.getX(),other.getY(),other.getZ()).sub(at);
            double ahead=delta.dot(f);
            if(ahead<-behind-other.model().length*.5||ahead>2+other.model().length*.5)continue;
            if(Math.abs(delta.x()*f.z()-delta.z()*f.x())<(car.model().width+other.model().width)*.45)return false;
        }
        return true;
    }

    private static double queueLimit(RoadVehicle car,ServerLevel level,V3 aim){
        Vec3 direction=new Vec3(aim.x(),aim.y(),aim.z()).normalize();
        double look=car.model().length*.5+2+Math.abs(car.speed())*8;
        var ahead=car.getBoundingBox().expandTowards(direction.scale(look)).inflate(.25);
        double limit=Double.POSITIVE_INFINITY;
        for(var other:level.getEntitiesOfClass(RoadVehicle.class,ahead,e->e!=car&&e!=car.freightTrailer())){
            Vec3 delta=other.position().subtract(car.position());
            double forward=delta.dot(direction);
            if(forward<.12)continue;
            if(delta.subtract(direction.scale(forward)).length()>(car.model().width+other.model().width)*.43)continue;
            double gap=forward-car.model().length*.5-other.model().length*.5-1.05;
            limit=Math.min(limit,Math.sqrt(Math.max(0,gap)*.06));
        }
        return limit;
    }

    private static float yaw(V3 direction){return (float)Math.toDegrees(Math.atan2(-direction.x(),direction.z()));}
    private static TrafficMarker marker(ServerLevel level,BlockPos pos,TrafficBlock.Kind kind){
        return level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof TrafficMarker marker&&marker.kind()==kind?marker:null;
    }
    private static TrafficMarker stop(ServerLevel level,BlockPos pos){
        return level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof TrafficMarker marker&&marker.scheduledStop()?marker:null;
    }
    private static String station(ServerLevel level,BlockPos pos){
        var marker=stop(level,pos);
        return marker!=null?marker.name():"Stop "+pos.getX()+", "+pos.getZ();
    }
    private String terminus(ServerLevel level){return stops.isEmpty()?"":station(level,stops.getLast());}
    private void publish(RoadVehicle car,String next,String terminus){
        if(!line.equals(lastLine)||!next.equals(lastNext)||!terminus.equals(lastTerminus)){
            car.setDestination(line,next,terminus);
            lastLine=line;lastNext=next;lastTerminus=terminus;
        }
    }

    public CompoundTag save(){
        var tag=new CompoundTag();
        tag.putLong("Source",source.asLong());
        tag.putLongArray("Stops",stops.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putString("Line",line);
        tag.putBoolean("Loop",repeat);
        tag.putInt("Index",index);
        tag.putInt("Age",age);
        tag.putInt("Waiting",waiting);
        tag.putBoolean("Ended",ended);
        tag.putBoolean("Parked",parked);
        tag.putInt("SpeedCap",cap);
        tag.putIntArray("LegSpeeds",speeds.stream().mapToInt(Integer::intValue).toArray());
        if(!instructions.isEmpty())tag.put("LegRules",new VehicleSchedule("",false,instructions).save());
        return tag;
    }
    public static RoadTraffic restore(CompoundTag tag){
        var stops=TrafficMarker.decode(tag.getLongArray("Stops"));
        var traffic=new RoadTraffic(BlockPos.of(tag.getLong("Source")),stops,TrafficMarker.clamp(tag.getString("Line"),12),tag.getBoolean("Loop"));
        traffic.index=Math.clamp(tag.getInt("Index"),0,stops.size());
        traffic.age=Math.max(0,tag.getInt("Age"));
        traffic.waiting=Math.clamp(tag.getInt("Waiting"),0,6000);
        traffic.ended=tag.getBoolean("Ended");
        traffic.parked=tag.getBoolean("Parked");
        traffic.configure(tag.contains("SpeedCap")?tag.getInt("SpeedCap"):0,
            VehicleSchedule.read(tag.getCompound("LegRules")).steps(),
            Arrays.stream(tag.getIntArray("LegSpeeds")).limit(VehicleSchedule.MAX_STEPS).map(n->Math.clamp(n,1,120)).boxed().toList());
        return traffic;
    }
}
