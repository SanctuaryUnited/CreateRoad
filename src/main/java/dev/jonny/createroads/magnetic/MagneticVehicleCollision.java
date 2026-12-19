package dev.jonny.createroads.magnetic;

import dev.jonny.createroads.math.MagneticSpline.Frame;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.MagneticDecor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.Entity;

/** Sweeps the body in track coordinates, using a broad-phase box to find nearby obstacles. */
final class MagneticVehicleCollision {
    private static final V3[] WORLD_AXES={new V3(1,0,0),new V3(0,1,0),new V3(0,0,1)};
    private MagneticVehicleCollision(){}

    static final class Wall {
        private static final int[][] FACES = {{0,1,2,3},{4,7,6,5},{0,4,5,1},
            {1,5,6,2},{2,6,7,3},{3,7,4,0}};
        private final List<V3> points, edges, normals;
        private final AABB bounds;

        Wall(MagneticDecor.Wall wall) {
            points = wall.vertices();
            var dirs = new ArrayList<V3>(12);
            var perpendicular = new ArrayList<V3>(12);
            var p = points.getFirst();
            AABB box = new AABB(p.x(),p.y(),p.z(),p.x(),p.y(),p.z());
            for (var v : points) box = box.minmax(new AABB(v.x(),v.y(),v.z(),v.x(),v.y(),v.z()));
            bounds = box;
            for (var face : FACES) {
                var a = points.get(face[0]);
                var b = points.get(face[1]);
                var c = points.get(face[2]);
                var d = points.get(face[3]);
                perpendicular.add(MagneticTrack.cross(b.sub(a),c.sub(a)));
                perpendicular.add(MagneticTrack.cross(c.sub(a),d.sub(a)));
                for (int i=0;i<4;i++) {
                    int j = (i+1)%4;
                    if (face[i] < face[j]) dirs.add(points.get(face[j]).sub(points.get(face[i])));
                }
            }
            edges = List.copyOf(dirs);
            normals = List.copyOf(perpendicular);
        }

        AABB bounds() { return bounds; }

        boolean overlaps(V3 center,V3[] axes,double[] half) {
            for (var axis : normals) if (separates(axis,center,axes,half)) return false;
            for (var axis : axes) {
                if (separates(axis,center,axes,half)) return false;
                for (var edge : edges)
                    if (separates(MagneticTrack.cross(axis,edge),center,axes,half)) return false;
            }
            return true;
        }

        private boolean separates(V3 direction,V3 center,V3[] axes,double[] half) {
            if (direction.dot(direction) < 1e-12) return false;
            double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
            for (var point : points) {
                double projected = point.sub(center).dot(direction);
                min = Math.min(min,projected);
                max = Math.max(max,projected);
            }
            double extent = radius(direction,axes,half);
            return min >= extent || max <= -extent;
        }
    }

    static boolean clear(Entity entity,Frame frame,V3 from,V3 target,double length,double width,double height){
        return clear(entity,frame,from,target,length,width,height,false);
    }

    static boolean clear(Entity entity,Frame frame,V3 from,V3 target,double length,double width,double height,
            boolean assisted){
        V3[] axes={frame.forward(),frame.right(),frame.up()};
        double[] half={length,width,height};
        double hx=radius(WORLD_AXES[0],axes,half),hy=radius(WORLD_AXES[1],axes,half),hz=radius(WORLD_AXES[2],axes,half);
        int steps=Math.max(1,(int)Math.ceil(from.distance(target)/.25));
        var level=entity.level();
        var sweep = new AABB(from.x()-hx,from.y()-hy,from.z()-hz,from.x()+hx,from.y()+hy,from.z()+hz)
            .expandTowards(target.x()-from.x(),target.y()-from.y(),target.z()-from.z());
        var walls = assisted ? List.<Wall>of() : MagneticNetwork.walls(level,sweep);
        for(int i=1;i<=steps;i++){
            V3 center=from.lerp(target,(double)i/steps);
            var bounds=new AABB(center.x()-hx,center.y()-hy,center.z()-hz,
                center.x()+hx,center.y()+hy,center.z()+hz);
            for (var wall : walls)
                if (wall.bounds().intersects(bounds) && wall.overlaps(center,axes,half)
                    && !wall.overlaps(from,axes,half)) return false;
            if(!level.hasChunksAt((int)Math.floor(bounds.minX),(int)Math.floor(bounds.minZ),
                (int)Math.floor(bounds.maxX),(int)Math.floor(bounds.maxZ)))return false;
            if(!assisted) for(var shape:level.getBlockCollisions(entity,bounds))
                for(var obstacle:shape.toAabbs())
                    if(overlaps(center,axes,half,obstacle))return false;
            if(entity instanceof com.sanctuary.roads.vehicle.RoadVehicle car){
                for(var other:level.getEntities(car,bounds,e->!car.isOwnTowMember(e)&&car.canCollideWith(e)))
                    if(overlaps(center,axes,half,other.getBoundingBox()))return false;
            }else for(var shape:level.getEntityCollisions(entity,bounds))
                for(var obstacle:shape.toAabbs())
                    if(overlaps(center,axes,half,obstacle))return false;
        }
        return true;
    }

    private static boolean overlaps(V3 center,V3[] axes,double[] half,AABB box){
        V3 delta=new V3((box.minX+box.maxX)*.5-center.x(),
            (box.minY+box.maxY)*.5-center.y(),(box.minZ+box.maxZ)*.5-center.z());
        V3 extents=new V3(box.getXsize()*.5,box.getYsize()*.5,box.getZsize()*.5);
        for(V3 world:WORLD_AXES)if(separates(world,delta,axes,half,extents))return false;
        for(V3 axis:axes){
            if(separates(axis,delta,axes,half,extents))return false;
            for(V3 world:WORLD_AXES)
                if(separates(MagneticTrack.cross(axis,world),delta,axes,half,extents))return false;
        }
        return true;
    }

    private static boolean separates(V3 axis,V3 offset,V3[] axes,double[] half,V3 box){
        if(axis.dot(axis)<1e-12)return false;
        double extent=Math.abs(axis.x())*box.x()+Math.abs(axis.y())*box.y()+Math.abs(axis.z())*box.z();
        return Math.abs(axis.dot(offset))>=extent+radius(axis,axes,half);
    }

    private static double radius(V3 direction,V3[] axes,double[] half){
        return Math.abs(direction.dot(axes[0]))*half[0]+Math.abs(direction.dot(axes[1]))*half[1]
            +Math.abs(direction.dot(axes[2]))*half[2];
    }
}
