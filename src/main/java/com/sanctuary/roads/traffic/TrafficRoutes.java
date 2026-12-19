package com.sanctuary.roads.traffic;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.JunctionPaintBuilder;
import dev.jonny.createroads.road.RoadMeshBuilder;
import dev.jonny.createroads.road.RoadNetwork;
import dev.jonny.createroads.road.RoadPath;
import dev.jonny.createroads.road.RoadSpline;
import java.util.*;
import dev.jonny.createroads.magnetic.*;
import net.minecraft.world.level.Level;

/** Directed travel between actual lane attachments. No inferred links at overlapping decks. */
final class TrafficRoutes {
    record Lane(RoadPath path, MagneticTrack track, int index, int travel) {
        Lane(RoadPath path,int index){this(path,null,index,path.road.laneDirection(index));}
        Lane(MagneticTrack track,int index,int travel){this(null,track,index,travel);}
        int direction(){return travel;}
        double length(){return track==null?path.length:track.length;}
        V3 point(double d){
            if(track!=null)return track.laneCenter(index,d);
            var s=path.at(d);return RoadMeshBuilder.edge(s,path.laneOffset(index,s),0);
        }
        V3 forward(double d){
            if(track!=null)return track.at(d).forward().mul(travel);
            var s=path.at(d);return path.road.tangent(s.segment(),s.t()).mul(travel);
        }
        double remaining(double d){return travel>0?length()-d:d;}
        double width(double d){
            if(track==null)return path.laneWidth(index,path.at(d));
            return track.directionalLane(index,travel,d)==index?track.laneEdge(index+1,d)-track.laneEdge(index,d):0;
        }
    }

    record Spot(Lane lane,double distance){
        V3 point(){return lane.point(distance);}
        V3 forward(){return lane.forward(distance);}
        float yaw(){var f=forward();return (float)Math.toDegrees(Math.atan2(-f.x(),f.z()));}
    }

    record Movement(UUID junction,int approach,Spot in,Spot out,int startIndex,int endIndex) {}
    record Merge(Spot out,int startIndex,int endIndex) {}
    record Link(int sample,Lane source,Lane target) {}
    private record Edge(Spot in,Spot out,double cost,UUID junction,int approach,MagneticTurnout turnout) {
        Edge(Spot in,Spot out,double cost,UUID junction,int approach){this(in,out,cost,junction,approach,null);}
    }
    private record Node(Spot arrival,double score,Node parent,Edge via){}
    record Route(List<V3> points,Spot goal,List<Movement> movements,List<Merge> merges,List<Link> links,Lane first){}

    private final RoadNetwork network;
    private final Level level;
    private final Map<UUID,RoadPath> paths=new HashMap<>();
    private final Map<Lane,List<Edge>> edges=new HashMap<>();
    private final double width;
    private final double length;

    TrafficRoutes(RoadNetwork network,double width,double length){
        this(network,null,width,length);
    }

    TrafficRoutes(RoadNetwork network,Level level,double width,double length){
        this.network=network;
        this.level=level;
        this.width=width;
        this.length=length;
    }

    private RoadPath path(RoadSpline road){return paths.computeIfAbsent(road.id(),id->new RoadPath(road));}

    Spot locate(V3 position,Double yaw){
        V3 heading = yaw==null?null:new V3(-Math.sin(Math.toRadians(yaw)),0,Math.cos(Math.toRadians(yaw)));
        return locate(position,heading,null);
    }

    Spot locate(V3 position,V3 heading,UUID grip){
        Spot best=null;
        double error=Double.POSITIVE_INFINITY;
        if(grip==null) for(var road:network.roads()){
            if(!network.connections.nearRay(road,position,new V3(0,1,0),0))continue;
            var hit=road.nearest(position,network.connections.samples(road));
            if(hit==null||Math.abs(hit.position().y()-position.y())>1.45)continue;
            if(hit.position().sub(position).horizontal()>road.settings().maxWidth()/2+.5)continue;
            var path=path(road);
            var sample=path.at(path.distance(hit.segment(),hit.t()));
            int laneIndex=path.laneAt(sample,position.sub(sample.position()).dot(sample.right()));
            if(laneIndex<0)continue;
            var lane=new Lane(path,laneIndex);
            if(lane.direction()==0||lane.width(sample.distance())+.04<width)continue;
            var candidate=new Spot(lane,sample.distance());
            if(heading!=null&&heading.dot(candidate.forward())<.42)continue;
            double delta=candidate.point().distance(position);
            if(delta<error){error=delta;best=candidate;}
        }
        if(level!=null)for(var track:MagneticNetwork.tracks(level)){
            if(grip!=null&&!track.id.equals(grip) || !track.bounds.contains(position.x(),position.y(),position.z()))continue;
            var hit=track.project(position);
            double d=hit.frame().distance();
            if(Math.abs(hit.height())>1.45||Math.abs(hit.overhang())>.55
                ||Math.abs(hit.lateral())>track.widthAt(d)*.5+.25)continue;
            int nearest=track.laneAt(hit.lateral(),d);
            for(int direction:new int[]{1,-1}){
                var lane=new Lane(track,nearest,direction);
                var candidate=new Spot(lane,d);
                if(lane.width(d)+.04<width||heading!=null&&heading.dot(candidate.forward())<.42)continue;
                double delta=candidate.point().distance(position);
                if(delta<error){error=delta;best=candidate;}
            }
        }
        return best;
    }

    Spot opposite(Spot spot){
        if(spot==null||spot.lane.track==null)return null;
        var lane=new Lane(spot.lane.track,spot.lane.index,-spot.lane.direction());
        return lane.width(spot.distance)+.04>=width?new Spot(lane,spot.distance):null;
    }

    Route route(Spot start,Spot finish){
        var route=directedRoute(start,finish);
        return route!=null?route:directedRoute(start,opposite(finish));
    }

    private Route directedRoute(Spot start,Spot finish){
        if(start==null||finish==null)return null;
        var queue=new PriorityQueue<Node>(Comparator.comparingDouble(Node::score));
        var best=new HashMap<Spot,Double>();
        queue.add(new Node(start,0,null,null));
        best.put(start,0d);
        Node winner=null;
        double score=Double.POSITIVE_INFINITY;
        for(int visits=0;!queue.isEmpty()&&visits<2048;visits++){
            var node=queue.poll();
            if(node.score>=score)break;
            if(node.score>best.getOrDefault(node.arrival,Double.POSITIVE_INFINITY))continue;
            var at=node.arrival;
            if(at.lane.equals(finish.lane)){
                double advance=along(at,finish);
                if(advance>=-.12&&node.score+advance<=4000&&fits(at,finish)&&node.score+advance<score){
                    score=node.score+advance;winner=node;
                }
            }
            var options=new ArrayList<>(exits(at.lane));
            options.addAll(merges(at));
            for(var next:options){
                double advance=along(at,next.in);
                if(advance<-.14||!fits(at,next.in))continue;
                double candidate=node.score+Math.max(0,advance)+next.cost;
                if(candidate>4000||candidate>=best.getOrDefault(next.out,Double.POSITIVE_INFINITY))continue;
                best.put(next.out,candidate);
                queue.add(new Node(next.out,candidate,node,next));
            }
        }
        if(winner==null)return null;
        var transitions=new ArrayDeque<Edge>();
        for(var step=winner;step.via!=null;step=step.parent)transitions.addFirst(step.via);
        return build(start,finish,transitions);
    }

    private Route build(Spot start,Spot goal,Iterable<Edge> edges){
        var points=new ArrayList<V3>();
        var movements=new ArrayList<Movement>();
        var merges=new ArrayList<Merge>();
        var links=new ArrayList<Link>();
        var at=start;
        add(points,start.point());
        for(var edge:edges){
            segmentWithJunctions(points,movements,at,edge.in);
            int first=points.size()-1;
            connector(points,edge);
            int last=points.size()-1;
            if(edge.junction!=null)movements.add(new Movement(edge.junction,edge.approach,edge.in,edge.out,first,last));
            else if(edge.in.lane.track!=null||edge.out.lane.track!=null)
                links.add(new Link(first,edge.in.lane,edge.out.lane));
            else merges.add(new Merge(edge.out,first,last));
            at=edge.out;
        }
        segmentWithJunctions(points,movements,at,goal);
        return new Route(List.copyOf(points),goal,List.copyOf(movements),List.copyOf(merges),List.copyOf(links),start.lane);
    }

    Route wander(Spot start,Random random){
        if(start==null)return null;
        var options=new ArrayList<>(exits(start.lane).stream().filter(e->along(start,e.in)>.2&&fits(start,e.in)).toList());
        for(var merge:merges(start))for(var exit:exits(merge.out.lane))
            if(along(merge.out,exit.in)>.2&&fits(merge.out,exit.in))options.add(exit);
        if(!options.isEmpty()){
            var choice=options.get(random.nextInt(options.size()));
            var goal=new Spot(choice.out.lane,choice.out.distance+choice.out.lane.direction()*Math.min(
                Math.max(.85,length*.6),choice.out.lane.remaining(choice.out.distance)));
            if(!start.lane.equals(choice.in.lane))return route(start,goal);
            return build(start,goal,List.of(choice));
        }
        double remaining=start.lane.remaining(start.distance)-Math.max(1.2,length*.45);
        if(remaining<.4)return null;
        var goal=new Spot(start.lane,start.distance+start.lane.direction()*remaining);
        return build(start,goal,List.of());
    }

    private void segmentWithJunctions(List<V3> points,List<Movement> movements,Spot a,Spot b){
        var lane=a.lane;
        if(lane.track!=null){segment(points,a,b);return;}
        var crossings=new ArrayList<Edge>();
        for(var junctionId:lane.path.road.junctions()){
            var junction=network.junction(junctionId);
            if(junction==null||junction.attachments().size()<2)continue;
            for(var attach:junction.attachments()){
                if(!attach.road().equals(lane.path.road.id())||attach.lane()>=0&&attach.lane()!=lane.index)continue;
                var center=new Spot(lane,lane.path.distance(attach.segment(),attach.t()));
                double travel=along(a,center);
                if(travel<.1||along(center,b)<.1)continue;
                double radius=Math.clamp(length*.3,1.4,5);
                var in=new Spot(lane,center.distance-lane.direction()*Math.min(radius,travel));
                var out=new Spot(lane,center.distance+lane.direction()*Math.min(radius,along(center,b)));
                var approach=center.forward();
                int angle=Math.floorMod((int)Math.round(Math.toDegrees(Math.atan2(approach.z(),approach.x()))/45),8);
                crossings.add(new Edge(in,out,0,junctionId,angle));
            }
        }
        crossings.sort(Comparator.comparingDouble(c->along(a,c.in)));
        var cursor=a;
        for(var crossing:crossings){
            if(along(cursor,crossing.in)<-.05)continue;
            segment(points,cursor,crossing.in);
            int first=points.size()-1;
            segment(points,crossing.in,crossing.out);
            movements.add(new Movement(crossing.junction,crossing.approach,crossing.in,crossing.out,first,points.size()-1));
            cursor=crossing.out;
        }
        segment(points,cursor,b);
    }
    
    private List<Edge> merges(Spot at){
        var lane=at.lane;
        double ahead=Math.clamp(length*.65,7,15);
        double end=at.distance+lane.direction()*ahead;
        if(lane.remaining(at.distance)<ahead+2)return List.of();
        if(lane.track==null) for(var id:lane.path.road.junctions()){
            var junction=network.junction(id);
            if(junction==null)continue;
            for(var attachment:junction.attachments()){
                if(!attachment.road().equals(lane.path.road.id()))continue;
                double station=lane.path.distance(attachment.segment(),attachment.t());
                double distance=(station-at.distance)*lane.direction();
                if(distance>=-1&&distance<ahead+Math.max(5,length*.7))return List.of();
            }
        }
        var choices=new ArrayList<Edge>();
        for(int i:new int[]{lane.index-1,lane.index+1}){
            if(i<0||i>= (lane.track==null?lane.path.road.settings().maxLanes():lane.track.style.maxLanes()))continue;
            var other=lane.track==null?new Lane(lane.path,i):new Lane(lane.track,i,lane.direction());
            if(other.direction()!=lane.direction()||!fits(at,new Spot(lane,end))
                ||!fits(new Spot(other,at.distance),new Spot(other,end)))continue;
            choices.add(new Edge(at,new Spot(other,end),ahead+3,null,0));
        }
        return choices;
    }

    private List<Edge> exits(Lane lane){return edges.computeIfAbsent(lane,this::collectExits);}

    private List<Edge> collectExits(Lane lane){
        var result=new ArrayList<Edge>();
        if(level!=null){
            if(lane.track!=null) magneticExits(lane,result);
            mixedExits(lane,result);
        }
        if(lane.track!=null)return List.copyOf(result);
        var road=lane.path.road;
        for(UUID id:road.junctions()){
            var junction=network.junction(id);
            if(junction==null)continue;
            for(var from:junction.attachments()){
                if(!from.road().equals(road.id())||(from.lane()>=0&&from.lane()!=lane.index))continue;
                double station=lane.path.distance(from.segment(),from.t());
                double before=lane.direction()>0?station:lane.path.length-station;
                if(before<.15)continue;
                for(var to:junction.attachments()){
                    boolean continuation=to.equals(from);
                    if(continuation&&(junction.attachments().size()<2||from.lane()>=0))continue;
                    var nextRoad=network.road(to.road());
                    if(nextRoad==null)continue;
                    var path=path(nextRoad);
                    double join=path.distance(to.segment(),to.t());
                    for(int i=0;i<nextRoad.settings().maxLanes();i++){
                        if(to.lane()>=0&&i!=to.lane())continue;
                        var next=new Lane(path,i);
                        double after=next.remaining(join);
                        if(next.direction()==0||after<.24||next.width(join+next.direction()*.18)+.04<width)continue;
                        V3 a=lane.forward(station),b=next.forward(join);
                        var turn=JunctionPaintBuilder.classifyTurn(a,b);
                        if(junction.turningRestrictions().contains(turn.name())||a.dot(b)<-.76)continue;
                        if(!eligible(lane,next,from.lane(),to.lane(),turn))continue;
                        double rawGap=lane.point(station).distance(next.point(join));
                        if(length>8&&a.dot(b)<.5&&(before<length*.32||after<length*.32))continue;
                        double cutback=Math.clamp(length*.30+rawGap*.25,1.4,5);
                        var in=new Spot(lane,station-lane.direction()*Math.min(before,cutback));
                        var out=new Spot(next,join+next.direction()*Math.min(after,cutback));
                        if(in.point().distance(out.point())>26||in.lane.width(in.distance)+.04<width)continue;
                        int approach=Math.floorMod((int)Math.round(Math.toDegrees(Math.atan2(a.z(),a.x()))/45),8);
                        result.add(new Edge(in,out,in.point().distance(out.point())+1.5+(1-a.dot(b))*3,
                            junction.id(),approach));
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    private void magneticExits(Lane lane,List<Edge> result){
        var track=lane.track;
        for(var exit:MagneticNetwork.exits(level,track)){
            double before=lane.direction()>0?exit.station():track.length-exit.station();
            double after=exit.direction()>0?exit.track().length-exit.entry():exit.entry();
            if(before<.16||after<.16)continue;
            var turnout=MagneticNetwork.turnout(level,track,lane.direction(),exit);
            var source=new Spot(lane,turnout==null?exit.station():turnout.approach());
            double end=turnout==null?exit.entry():turnout.departure();
            if(turnout==null && (source.forward().dot(exit.track().at(end).forward().mul(exit.direction()))<.90
                || track.at(source.distance).up().dot(exit.track().at(end).up())<.85))continue;
            int index=exit.track().directionalLane(lane.index,exit.direction(),end);
            var target=new Spot(new Lane(exit.track(),index,exit.direction()),end);
            if(source.lane.width(source.distance)+.04<width||target.lane.width(end)+.04<width)continue;
            if(turnout!=null&&(turnout.width()+.04<width||!fitsRig(turnout)))continue;
            result.add(new Edge(source,target,turnout==null?.25:turnout.length(),null,0,turnout));
        }
    }

    private boolean fitsRig(MagneticTurnout turnout){
        var frames=turnout.frames();
        for(int i=0,j=1;i<frames.size()-1;i++){
            while(j<frames.size()-1&&frames.get(j).distance()-frames.get(i).distance()<length*.45)j++;
            if(frames.get(i).forward().dot(frames.get(j).forward())<.35)return false;
        }
        return true;
    }

    private void mixedExits(Lane lane,List<Edge> result){
        for(var track:lane.track==null?MagneticNetwork.tracks(level):List.of(lane.track)){
            for(boolean first:new boolean[]{true,false}){
                if(!track.anchored(first)||(first?track.startMagnetic():track.endMagnetic()))continue;
                var frame=track.at(first?0:track.length);
                if(frame.up().y()<.94||Math.abs(frame.forward().y())>.25)continue;
                int travel=(first?1:-1)*(lane.track==null?1:-1);
                if(lane.track!=null&&lane.direction()!=travel)continue;
                var anchor=(first?track.start:track.end).anchor();
                var roads=lane.path==null?network.roads():List.of(lane.path.road);
                for(var road:roads){
                    if(!road.points().stream().anyMatch(p->p.position().distance(
                        new V3(anchor.getX()+.5,anchor.getY(),anchor.getZ()+.5))<.20))continue;
                    var p=path(road);
                    double station=p.closest(frame.position()).distance();
                    int count=lane.path==null?road.settings().maxLanes():1;
                    for(int i=0;i<count;i++){
                        var normal=lane.path==null?new Lane(p,i):lane;
                        double available=lane.path==null?normal.remaining(station):normal.length()-normal.remaining(station);
                        if(available<.18||normal.direction()==0||normal.width(station)+.04<width)continue;
                        V3 direction=frame.forward().mul(travel);
                        if(direction.dot(normal.forward(station))<.35)continue;
                        double end=frame.distance();
                        int index=track.directionalLane(track.laneAt(normal.point(station).sub(frame.position()).dot(frame.right()),end),travel,end);
                        var magnetic=lane.track==null?new Lane(track,index,travel):lane;
                        if(magnetic.width(end)+.04<width)continue;
                        var regularSpot=new Spot(normal,station);
                        var magneticSpot=new Spot(magnetic,end);
                        if(regularSpot.point().distance(magneticSpot.point())>Math.max(3.5,width))continue;
                        result.add(lane.path==null?new Edge(magneticSpot,regularSpot,2,null,0)
                            :new Edge(regularSpot,magneticSpot,2,null,0));
                    }
                }
            }
        }
    }

    private static boolean eligible(Lane in,Lane out,int explicitIn,int explicitOut,JunctionPaintBuilder.Turn turn){
        int source=rank(in), target=rank(out), sources=count(in), targets=count(out);
        if(turn==JunctionPaintBuilder.Turn.RIGHT)
            return (explicitIn>=0||source==0)&&(explicitOut>=0||target==0);
        if(turn==JunctionPaintBuilder.Turn.LEFT)
            return (explicitIn>=0||source==sources-1)&&(explicitOut>=0||target==targets-1);
        return explicitIn>=0||explicitOut>=0||target==Math.min(source,targets-1);
    }

    // Lane indices increase to the driver's left when moving in the forward spline direction.
    private static int rank(Lane lane){
        int result=0;
        var road=lane.path.road;
        for(int i=0;i<road.settings().maxLanes();i++)
            if(road.laneDirection(i)==lane.direction()&&(i-lane.index)*lane.direction()<0)result++;
        return result;
    }
    private static int count(Lane lane){
        int result=0;
        var road=lane.path.road;
        for(int i=0;i<road.settings().maxLanes();i++)if(road.laneDirection(i)==lane.direction())result++;
        return result;
    }

    private boolean fits(Spot a,Spot b){
        double from=Math.min(a.distance,b.distance),to=Math.max(a.distance,b.distance);
        // Lane tapers are linear between authored transitions; normal width is sampled at stations too.
        for(double d=from;d<to;d+=2)if(a.lane.width(d)+.04<width)return false;
        return a.lane.width(to)+.04>=width;
    }

    private static double along(Spot a,Spot b){return (b.distance-a.distance)*a.lane.direction();}
    private static void add(List<V3> points,V3 p){
        if(points.isEmpty()||points.getLast().distance(p)>.025)points.add(p);
    }
    private static void segment(List<V3> points,Spot a,Spot b){
        int n=Math.max(1,(int)Math.ceil(Math.abs(b.distance-a.distance)/.55));
        for(int i=1;i<=n;i++)add(points,a.lane.point(a.distance+(b.distance-a.distance)*i/n));
    }
    private static void connector(List<V3> points,Edge edge){
        if(edge.turnout!=null){
            var turn=edge.turnout;
            double from=edge.in.point().sub(turn.at(0).position()).dot(turn.at(0).right());
            var end=turn.at(turn.length());
            double to=edge.out.point().sub(end.position()).dot(end.right());
            for(var frame:turn.frames()){
                double fraction=frame.distance()/turn.length();
                add(points,frame.point(from+(to-from)*fraction,0));
            }
            return;
        }
        V3 p=edge.in.point(),s=edge.out.point();
        double chord=p.distance(s);
        if(chord<.12){add(points,s);return;}
        V3 q=p.add(edge.in.forward().mul(chord*.46)),r=s.sub(edge.out.forward().mul(chord*.46));
        int count=Math.max(4,(int)Math.ceil(chord/.43));
        for(int i=1;i<=count;i++){
            double t=i/(double)count,u=1-t;
            add(points,p.mul(u*u*u).add(q.mul(3*u*u*t)).add(r.mul(3*u*t*t)).add(s.mul(t*t*t)));
        }
    }
}
