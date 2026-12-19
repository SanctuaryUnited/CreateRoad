package dev.jonny.createroads.mixin.client;

import dev.jonny.createroads.magnetic.MagneticMotion;
import dev.jonny.createroads.magnetic.MagneticTrack;
import com.sanctuary.roads.vehicle.RoadVehicle;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class MagneticCamera {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow @Final private Quaternionf rotation;
    @Shadow @Final private Vector3f forwards,up,left;
    @Shadow private float xRot,yRot,roll;
    @Unique private long createRoads$lastWalkFrame;
    @Unique private final Quaternionf createRoads$lastWalkRotation=new Quaternionf();

    @Inject(method="setup",at=@At("RETURN"))
    private void createRoads$trackView(BlockGetter level,Entity entity,boolean detached,boolean mirror,float partial,CallbackInfo ci){
        if(!(entity instanceof Player player))return;
        Vec3 origin;
        Quaternionf view;
        if(player.getVehicle() instanceof RoadVehicle car){
            if(car.magneticMode()==0)return;
            var body=car.bodyOrientation(partial);
            Vec3 mount=detached?new Vec3(0,car.model().height+.45,0):car.cockpitEye(player);
            origin=car.getPosition(partial).add(0,car.bodyOffset(partial),0).add(new Vec3(body.transform(mount.toVector3f())));
            view=new Quaternionf(body).rotateY((float)Math.PI);
            if(detached&&mirror)view.rotateY((float)Math.PI);
        }else{
            var walking=MagneticMotion.walkView(player,partial);
            long now=System.nanoTime();
            if(walking==null){
                double recovery=(now-createRoads$lastWalkFrame)/200_000_000.0;
                if(recovery>=0&&recovery<1)createRoads$setView(new Quaternionf(createRoads$lastWalkRotation).slerp(rotation,(float)recovery));
                return;
            }
            var f=walking.forward();
            var u=walking.up();
            var side=MagneticTrack.cross(u,f);
            var basis=new Matrix3f().setColumn(0,new Vector3f((float)side.x(),(float)side.y(),(float)side.z()))
                .setColumn(1,new Vector3f((float)u.x(),(float)u.y(),(float)u.z()))
                .setColumn(2,new Vector3f((float)f.x(),(float)f.y(),(float)f.z()));
            view=new Quaternionf().setFromNormalized(basis).rotateY((float)(Math.PI-walking.yaw()))
                .rotateX((float)-Math.toRadians(player.getViewXRot(partial)));
            if(detached&&mirror)view.rotateY((float)Math.PI);
            var eye=walking.eye();
            origin=new Vec3(eye.x(),eye.y(),eye.z());
            createRoads$lastWalkFrame=now;
            createRoads$lastWalkRotation.set(view);
        }
        createRoads$setView(view);
        if(detached){
            float distance=net.neoforged.neoforge.client.ClientHooks.getDetachedCameraDistance((Camera)(Object)this,mirror,player.getScale(),4F)*player.getScale();
            Vec3 ray=new Vec3(forwards).scale(-1);
            for(int i=0;i<8;i++){
                Vec3 from=origin.add((i&1)==0?-.1:.1,(i&2)==0?-.1:.1,(i&4)==0?-.1:.1);
                var hit=level.clip(new ClipContext(from,from.add(ray.scale(distance)),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,net.minecraft.world.phys.shapes.CollisionContext.empty()));
                if(hit.getType()!=HitResult.Type.MISS)distance=(float)Math.max(0,from.distanceTo(hit.getLocation())-.12);
                distance=(float)dev.jonny.createroads.client.MagneticRenderer.clipCamera(
                    player.level(),from,ray,distance);
            }
            origin=origin.add(ray.scale(distance));
        }
        setPosition(origin);
    }

    @Unique private void createRoads$setView(Quaternionf view){
        rotation.set(view);
        rotation.transform(0,0,-1,forwards);
        rotation.transform(0,1,0,up);
        rotation.transform(-1,0,0,left);
        var euler=rotation.getEulerAnglesYXZ(new Vector3f());
        yRot=180-(float)Math.toDegrees(euler.y);
        xRot=-(float)Math.toDegrees(euler.x);
        roll=-(float)Math.toDegrees(euler.z);
    }
}
