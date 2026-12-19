package com.sanctuary.roads.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sanctuary.roads.vehicle.RoadVehicle;
import com.sanctuary.roads.vehicle.VehicleModel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Fade a beam onto the ground below the lamps. This is render-only and never edits the world. */
final class AlphaHeadlights {
    private AlphaHeadlights(){}

    static void render(RoadVehicle car,float partial,PoseStack pose,MultiBufferSource buffers){
        if(car.model()!=VehicleModel.ALPHA_GP||!car.headlights())return;
        double angle=Math.toRadians(-net.minecraft.util.Mth.rotLerp(partial,car.yRotO,car.getYRot()));
        var light=buffers.getBuffer(RenderType.entityTranslucent(VehicleRenderer.WHITE));
        var origin=car.getPosition(partial);
        pose.pushPose();
        for(int side:new int[]{-1,1}){
            double center=side*.258;
            Vec3 a=null,b=null;
            for(int i=0;i<=6;i++){
                double z=3.76+i*.83,w=.11+i*.17;
                var l=ground(car,origin,new Vec3(center-w,0,z).yRot((float)-angle));
                var r=ground(car,origin,new Vec3(center+w,0,z).yRot((float)-angle));
                if(a!=null&&b!=null&&l!=null&&r!=null){
                    int near=58-i*7,far=51-i*7;
                    vertex(light,pose,a,near);vertex(light,pose,l,far);
                    vertex(light,pose,r,far);vertex(light,pose,b,near);
                }
                a=l;b=r;
            }
        }
        pose.popPose();
    }

    private static Vec3 ground(RoadVehicle car,Vec3 origin,Vec3 at){
        var horizontal=origin.add(at);
        var hit=car.level().clip(new ClipContext(horizontal.add(0,1.25,0),horizontal.add(0,-1.65,0),
            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,car));
        if(hit.getType()==HitResult.Type.MISS)return null;
        return hit.getLocation().subtract(origin).add(0,.072,0);
    }

    private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer out,PoseStack pose,Vec3 p,int alpha){
        out.addVertex(pose.last(),(float)p.x,(float)p.y,(float)p.z)
            .setColor(221,237,255,alpha).setUv(.5F,.5F).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(),0,1,0);
    }
}
