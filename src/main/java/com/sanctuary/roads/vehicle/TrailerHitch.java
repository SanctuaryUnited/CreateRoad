package com.sanctuary.roads.vehicle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

/** Fifth-wheel linkage between separately saved entities. Only the tractor advances a linked pair. */
final class TrailerHitch {
    static final double HEIGHT = 1.10;
    private static final double REACH = 1.45;
    private static final double MAX_ANGLE = 68;
    private static final double DOCK_ANGLE = 16;
    private static final double DOCK_WIDTH = .68;
    private static final double DOCK_DEPTH = 4;
    private static final double DOCK_OVERRUN = .13;
    private static final double CHASSIS_CLEARANCE = .29;
    private static final int HULL_SLICES = 10;

    private final RoadVehicle vehicle;
    @Nullable private UUID partnerId;

    TrailerHitch(RoadVehicle vehicle) {
        this.vehicle = vehicle;
    }

    boolean linked() {
        return partnerId != null;
    }

    boolean sharesLink(Entity entity) {
        return partnerId != null && partnerId.equals(entity.getUUID());
    }

    @Nullable RoadVehicle partner() {
        if (partnerId == null || !(vehicle.level() instanceof ServerLevel level)) return null;
        var entity = level.getEntity(partnerId);
        if (entity == null) return null; // Let the other half load without creating a duplicate.
        if (entity instanceof RoadVehicle other && other.hitch.sharesLink(vehicle)
                && (vehicle.model().tractor() ? other.model().trailer() : other.model().tractor())) return other;
        partnerId = null;
        return null;
    }

    boolean connectNearest() {
        if (!vehicle.model().trailer() || linked()) return false;
        Vec3 pin = pin(vehicle, vehicle.position(), vehicle.getYRot());
        AABB area = new AABB(pin, pin).inflate(6);
        return vehicle.level().getEntitiesOfClass(RoadVehicle.class, area,
                truck -> truck.model().tractor() && !truck.hitch.linked()).stream()
            .sorted(Comparator.comparingDouble(truck -> pin.distanceToSqr(pin(truck, truck.position(), truck.getYRot()))))
            .anyMatch(this::connect);
    }

    boolean connectSpawned(RoadVehicle trailer){
        if(!vehicle.model().tractor()||linked()||!trailer.model().trailer())return false;
        if(!moveTrailer(vehicle,trailer,pin(vehicle,vehicle.position(),vehicle.getYRot()),vehicle.getYRot(),0))return false;
        if(!vehicle.level().addFreshEntity(trailer))return false;
        partnerId=trailer.getUUID();
        trailer.hitch.partnerId=vehicle.getUUID();
        return true;
    }

    private boolean connect(RoadVehicle truck) {
        if (Math.abs(truck.speed()) > .10 || Math.abs(vehicle.speed()) > .04
            || Math.abs(Mth.wrapDegrees(vehicle.getYRot() - truck.getYRot())) > 35) return false;
        Vec3 attach = pin(truck, truck.position(), truck.getYRot());
        Vec3 kingpin = pin(vehicle, vehicle.position(), vehicle.getYRot());
        if (kingpin.distanceToSqr(attach) > REACH * REACH || Math.abs(attach.y - kingpin.y) > .55) return false;
        if (!moveTrailer(truck, vehicle, attach, vehicle.getYRot(), 0)) return false;
        truck.hitch.partnerId = vehicle.getUUID();
        partnerId = truck.getUUID();
        return true;
    }

    void disconnect() {
        RoadVehicle other = partner();
        partnerId = null;
        if (other != null) other.hitch.partnerId = null;
        vehicle.parkIfTrailer();
        if (other != null) other.parkIfTrailer();
    }

    boolean tow(RoadVehicle trailer, Vec3 oldPosition, float oldYaw,float oldPitch,float oldOffset) {
        Vec3 oldPin = oldPosition.add(0,oldOffset,0).add(socketOffset(vehicle, oldYaw,oldPitch));
        Vec3 newPin = pin(vehicle, vehicle.position(), vehicle.getYRot());
        Vec3 axle = trailer.position().add(forward(trailer.getYRot()).scale(trailer.model().rearAxle()));
        Vec3 offset = newPin.subtract(axle);
        float axleYaw = (float) Math.toDegrees(Math.atan2(-offset.x, offset.z));
        float relative = Mth.wrapDegrees(axleYaw - vehicle.getYRot());
        float yaw = vehicle.getYRot() + (float)Math.clamp(relative, -MAX_ANGLE, MAX_ANGLE);
        Vec3 movement = newPin.subtract(oldPin);
        float speed = (float) movement.dot(forward(yaw));
        return moveTrailer(vehicle, trailer, newPin, yaw, speed);
    }

    /**
     * The low rear frame of an aligned tractor can enter the space below the trailer nose.
     * Outside this approach corridor the normal vehicle collision still applies.
     */
    static boolean dockingPair(RoadVehicle truck, RoadVehicle trailer) {
        if (!truck.model().tractor() || !trailer.model().trailer() || truck.hitch.linked()
                || trailer.hitch.linked()) return false;
        if (Math.abs(Mth.wrapDegrees(truck.getYRot() - trailer.getYRot())) > DOCK_ANGLE) return false;
        Vec3 delta = pin(trailer, trailer.position(), trailer.getYRot())
            .subtract(pin(truck, truck.position(), truck.getYRot()));
        Vec3 forward = forward(truck.getYRot());
        double depth = -delta.dot(forward);
        double side = Math.abs(delta.x * forward.z - delta.z * forward.x);
        return depth >= -DOCK_OVERRUN - 1e-6 && depth <= DOCK_DEPTH
            && side < DOCK_WIDTH && Math.abs(delta.y) <= .55;
    }

    Vec3 limitBacking(Vec3 motion) {
        if (!vehicle.model().tractor() || linked()) return motion;
        Vec3 heading = forward(vehicle.getYRot());
        double reverse = -motion.dot(heading);
        if (reverse <= 0) return motion;
        Vec3 attach = pin(vehicle, vehicle.position(), vehicle.getYRot());
        double distance = reverse;
        for (var trailer : vehicle.level().getEntitiesOfClass(RoadVehicle.class,
                vehicle.getBoundingBox().expandTowards(motion).inflate(.2), candidate -> dockingPair(vehicle,candidate))) {
            Vec3 kingpin = pin(trailer, trailer.position(), trailer.getYRot());
            double depth = -kingpin.subtract(attach).dot(heading);
            distance = Math.min(distance, Math.max(0, depth + DOCK_OVERRUN));
        }
        return distance < reverse ? new Vec3(motion.x * distance / reverse, motion.y,
            motion.z * distance / reverse) : motion;
    }

    private static boolean moveTrailer(RoadVehicle truck, RoadVehicle trailer, Vec3 attach, float yaw, float speed) {
        float pitch = supportPitch(trailer, attach, yaw);
        Vec3 at = attach.subtract(socketOffset(trailer, yaw, pitch));
        var level = trailer.level();
        // Use pitched chassis slices, not a single collision box filled down to ground level.
        var slices = new ArrayList<AABB>(HULL_SLICES);
        AABB scan = null;
        double length = trailer.model().length, radius = trailer.model().width / 2 - .025;
        for (int i = 0; i < HULL_SLICES; i++) {
            double from = -length / 2 + length * i / HULL_SLICES;
            double to = -length / 2 + length * (i + 1) / HULL_SLICES;
            AABB slice = orientedBounds(at, yaw, pitch, radius, from, to, trailer.model().height);
            slices.add(slice);
            scan = scan == null ? slice : scan.minmax(slice);
        }
        for (double x : new double[]{scan.minX, scan.maxX}) {
            for (double z : new double[]{scan.minZ, scan.maxZ}) {
                if (!level.hasChunkAt(BlockPos.containing(x, at.y, z))) return false;
            }
        }
        boolean[] blocked={false};
        AABB sweep=scan;
        Runnable check=()->{
            for(var shape:level.getBlockCollisions(trailer,sweep))
                for(var slice:slices)
                    if(shape.bounds().intersects(slice)&&Shapes.joinIsNotEmpty(shape,Shapes.create(slice),BooleanOp.AND)){
                        blocked[0]=true;return;
                    }
        };
        if(truck.ignoresRoadsideDecor())trailer.withRouteSweep(sweep,check);
        else check.run();
        if(blocked[0])return false;
        for (var other : level.getEntitiesOfClass(RoadVehicle.class,scan,v -> v != truck && v != trailer)) {
            AABB hull = other.getBoundingBox();
            if (slices.stream().anyMatch(slice -> slice.intersects(hull))) return false;
        }
        trailer.followTruck(at, yaw, pitch);
        trailer.updateTrailerSignals(truck, speed);
        return true;
    }

    private static float supportPitch(RoadVehicle trailer, Vec3 attach, float yaw) {
        double axle = trailer.model().rearAxle();
        double span = trailer.model().hitchOffset() - axle;
        Vec3 previousAxle = trailer.position().add(rotate(new Vec3(0,0,axle),trailer.getYRot(),trailer.getXRot()));
        Vec3 predicted = attach.subtract(socketOffset(trailer,yaw,trailer.getXRot()))
            .add(rotate(new Vec3(0,0,axle),yaw,trailer.getXRot()));
        double ground = RoadContact.ground(trailer,new Vec3(predicted.x,previousAxle.y,predicted.z),1.25,.63);
        if (!Double.isFinite(ground)) return trailer.getXRot();
        double angle = Math.atan2(HEIGHT,span)
            - Math.asin(Math.clamp((attach.y-ground)/Math.hypot(HEIGHT,span),-1,1));
        return (float)Math.clamp(Math.toDegrees(angle), -35, 35);
    }

    private static AABB orientedBounds(Vec3 at, float yaw, float pitch, double halfWidth,
            double from, double to, double top) {
        AABB bounds = null;
        for (double x : new double[]{-halfWidth,halfWidth}) {
            for (double y : new double[]{CHASSIS_CLEARANCE,top-.015}) {
                for (double z : new double[]{from,to}) {
                    Vec3 point = at.add(rotate(new Vec3(x,y,z),yaw,pitch));
                    bounds = bounds == null ? new AABB(point,point) : bounds.minmax(new AABB(point,point));
                }
            }
        }
        return bounds.deflate(.004);
    }

    private static Vec3 rotate(Vec3 point,float yaw,float pitch) {
        return point.xRot((float)-Math.toRadians(pitch)).yRot((float)-Math.toRadians(yaw));
    }

    private static Vec3 pin(RoadVehicle vehicle, Vec3 center, float yaw) {
        return center.add(0,vehicle.bodyOffset(1),0).add(socketOffset(vehicle,yaw,vehicle.getXRot()));
    }

    private static Vec3 socketOffset(RoadVehicle vehicle,float yaw,float pitch) {
        return rotate(new Vec3(0,HEIGHT,vehicle.model().hitchOffset()),yaw,pitch);
    }

    private static Vec3 forward(float yaw) {
        double angle = Math.toRadians(yaw);
        return new Vec3(-Math.sin(angle), 0, Math.cos(angle));
    }

    void read(CompoundTag tag) {
        partnerId = tag.hasUUID("HitchPartner") ? tag.getUUID("HitchPartner") : null;
    }

    void write(CompoundTag tag) {
        if (partnerId != null) tag.putUUID("HitchPartner", partnerId);
    }
}
