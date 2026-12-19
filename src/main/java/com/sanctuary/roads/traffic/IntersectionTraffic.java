package com.sanctuary.roads.traffic;

import com.sanctuary.roads.vehicle.RoadVehicle;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.signals.SignalBlock.Aspect;
import dev.jonny.createroads.signals.Signals;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

/** Demand-based approach phases. Admitted rigs keep their reservation until their tail clears. */
final class IntersectionTraffic {
    private static final Map<ServerLevel,Map<UUID,Phase>> LEVELS=new WeakHashMap<>();
    private record Pass(TrafficRoutes.Movement movement) {}
    private static final class Phase {
        final Map<UUID,Pass> admitted=new HashMap<>();
        final Map<Integer,Long> demand=new LinkedHashMap<>();
        int approach=-1;
        long started,lastGranted;
    }

    static boolean permit(ServerLevel level,RoadVehicle car,TrafficRoutes.Movement move,boolean enter){
        long now=level.getGameTime();
        var junctions=LEVELS.computeIfAbsent(level,key->new HashMap<>());
        if(now%80==0)junctions.values().removeIf(p->p.admitted.isEmpty()&&now-p.lastGranted>120);
        var phase=junctions.computeIfAbsent(move.junction(),key->new Phase());
        phase.admitted.entrySet().removeIf(entry->cleared(level,entry.getKey(),entry.getValue().movement));
        if(phase.admitted.containsKey(car.getUUID()))return true;
        var aspect=Signals.movement(level,move.junction(),move.in().forward(),
            move.out().point(),move.out().forward(),car.trafficLength());
        if(aspect==Aspect.RED||aspect==Aspect.AMBER)return false;
        if(aspect==Aspect.GREEN){
            for(var pass:phase.admitted.values())if(conflict(pass.movement,move))return false;
            if(!receivingSpace(level,car,move))return false;
            if(enter){
                phase.admitted.put(car.getUUID(),new Pass(move));
                phase.lastGranted=now;
            }
            return true;
        }
        phase.demand.values().removeIf(time->now-time>35);
        phase.demand.put(move.approach(),now);
        boolean otherWaiting=phase.demand.keySet().stream().anyMatch(wanted->wanted!=phase.approach);
        boolean change=phase.approach<0||!phase.demand.containsKey(phase.approach)
            ||otherWaiting&&(now-phase.started>=75||now-phase.lastGranted>=18);
        if(change&&phase.admitted.isEmpty()){
            final int previous=phase.approach;
            phase.approach=phase.demand.keySet().stream().filter(a->a!=previous).findFirst().orElse(move.approach());
            phase.started=now;
            phase.lastGranted=now;
        }
        if(phase.approach!=move.approach()||change&&!phase.admitted.isEmpty())return false;
        for(var pass:phase.admitted.values())if(conflict(pass.movement,move))return false;
        if(!receivingSpace(level,car,move))return false;
        if(enter){
            phase.admitted.put(car.getUUID(),new Pass(move));
            phase.lastGranted=now;
        }
        return true;
    }

    private static boolean cleared(ServerLevel level,UUID id,TrafficRoutes.Movement move){
        if(!(level.getEntity(id) instanceof RoadVehicle car)||car.isRemoved())return true;
        var at=new V3(car.getX(),car.getY(),car.getZ());
        var end=move.out().point();
        double length=car.trafficLength()-car.model().length*.5;
        return at.sub(end).dot(move.out().forward())>length+.5||at.distance(end)>80;
    }

    private static boolean receivingSpace(ServerLevel level,RoadVehicle car,TrafficRoutes.Movement move){
        V3 at=move.out().point(), f=move.out().forward();
        double room=car.trafficLength()+2;
        AABB area=new AABB(at.x()-2,at.y()-.9,at.z()-2,at.x()+2,at.y()+3,at.z()+2)
            .expandTowards(f.x()*room,0,f.z()*room);
        for(var vehicle:level.getEntitiesOfClass(RoadVehicle.class,area,v->v!=car)){
            V3 delta=new V3(vehicle.getX(),vehicle.getY(),vehicle.getZ()).sub(at);
            double forward=delta.dot(f);
            if(forward>=-.5&&forward<room+vehicle.model().length*.5
                &&Math.abs(delta.x()*f.z()-delta.z()*f.x())<(car.model().width+vehicle.model().width)*.45)return false;
        }
        return true;
    }

    private static boolean conflict(TrafficRoutes.Movement a,TrafficRoutes.Movement b){
        if(a.in().lane().equals(b.in().lane())||a.out().lane().equals(b.out().lane()))return true;
        // A lane-order reversal or an intersecting turn chord must take turns on the same green.
        return side(a.in().point(),a.out().point(),b.in().point())*side(a.in().point(),a.out().point(),b.out().point())<0
            &&side(b.in().point(),b.out().point(),a.in().point())*side(b.in().point(),b.out().point(),a.out().point())<0;
    }
    private static double side(V3 a,V3 b,V3 c){
        return (b.x()-a.x())*(c.z()-a.z())-(b.z()-a.z())*(c.x()-a.x());
    }
}
