package com.sanctuary.roads.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.vehicle.RoadVehicle;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class VehicleRenderer extends EntityRenderer<RoadVehicle> {
    static final ResourceLocation WHITE=ResourceLocation.fromNamespaceAndPath(VehicleRegistration.ID,"textures/entity/white.png");
    private final java.util.Map<String,CachedVoxelMesh> voxelModels=new java.util.HashMap<>();
    private final java.util.Map<String,CachedVoxelMesh> smoothModels=new java.util.HashMap<>();
    public VehicleRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=1.5F;}
    @Override protected float getShadowRadius(RoadVehicle car){return super.getShadowRadius(car)*car.model().scale;}
    @Override public ResourceLocation getTextureLocation(RoadVehicle car){return WHITE;}
    @Override public void render(RoadVehicle car,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light){
        AlphaHeadlights.render(car,partial,stack,buffers);
        stack.pushPose();
        stack.translate(0,car.bodyOffset(partial),0);
        stack.mulPose(car.bodyOrientation(partial));
        float scale=car.model().scale;
        stack.scale(scale,scale,scale);
        var solid=buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        boolean smooth=!RoadClientSettings.enabled("vehicle_voxel");
        var models=smooth?smoothModels:voxelModels;
        var mesh=models.computeIfAbsent(car.modelAsset(),model->CachedVoxelMesh.load(model,smooth));
        if(car.model().hasPaint()){
            renderPack(car,partial,stack,buffers,solid,light,mesh);
            stack.popPose();
            super.render(car,yaw,partial,stack,buffers,light);
            return;
        }
        mesh.render("body",stack,solid,light,1,-1,-1,-1,false);
        mesh.render("interior",stack,solid,light,1,-1,-1,-1,car.mirrorCabin());
        int color=net.minecraft.world.item.DyeColor.byId(car.headlightColor()).getTextureDiffuseColor();
        mesh.render("headlights",stack,solid,car.headlights()&&RoadClientSettings.enabled("vehicle_glow")?LightTexture.FULL_BRIGHT:light,1,color);
        mesh.render("taillights",stack,solid,car.braking()||car.headlights()&&RoadClientSettings.enabled("vehicle_glow")?LightTexture.FULL_BRIGHT:light,1);
        float spin=Mth.lerp(partial,car.previousWheelRotation,car.wheelRotation);
        for(int sx:new int[]{-1,1})for(int sz:new int[]{-1,1}){
            stack.pushPose();stack.translate(sx*1.0,11/32.0,sz*46/32.0);
            if(sz==1)stack.mulPose(Axis.YP.rotationDegrees(-car.steering()*26));
            stack.mulPose(Axis.XP.rotationDegrees(spin));
            mesh.render("wheel",stack,solid,light,1,-1,-1,-1,false);
            if(car.magneticLights()>0)magneticRim(car,new CachedVoxelMesh.Wheel(sx,11/32.0,sz*46/32.0,sz==1,java.util.List.of()),stack,solid);
            stack.popPose();
        }
        float roof=car.roofPosition(partial);
        if(roof>.01F){
            float folding=1-roof;
            // Rear hinge pivots the frame; the front panel folds over it into the deck.
            stack.pushPose();
            stack.translate(0,-Math.max(0,folding-.68)*2.05,0);
            hinge(stack,26/32.0,-37/32.0,Math.min(1,folding/.78F)*-81);
            mesh.render("roof_rear",stack,solid,light,1);
            stack.pushPose();
            hinge(stack,43/32.0,-21/32.0,Math.min(1,folding/.70F)*108);
            mesh.render("roof",stack,solid,light,1,-1,-1,-1,false);
            stack.popPose();
            mesh.render("roof_glass",stack,buffers.getBuffer(RenderType.entityTranslucent(WHITE)),light,.32F);
            stack.popPose();
        }
        mesh.render("glass",stack,buffers.getBuffer(RenderType.entityTranslucent(WHITE)),light,.32F);
        stack.popPose();
        super.render(car,yaw,partial,stack,buffers,light);
    }
    private void renderPack(RoadVehicle car,float partial,PoseStack stack,MultiBufferSource buffers,
                            com.mojang.blaze3d.vertex.VertexConsumer solid,int light,CachedVoxelMesh body){
        int primary=car.model().trailer()?car.trailerColor(true):paint(car.paint(true));
        int secondary=car.model().trailer()?car.trailerColor(false):paint(car.paint(false));
        for(String group:body.stationary){
            if(group.endsWith("glass"))continue;
            String part=group.substring(group.lastIndexOf('/')+1);
            if(car.model().cityBus()&&car.trafficDriven()&&part.equals("destination_sign"))continue;
            boolean lit=switch(part){
                case "headlights","taillights","marker_lights","fog_lights","rally_lights" -> car.headlights();
                case "brake_lights" -> car.braking();
                case "reverse_lights" -> car.speed()<-.02;
                case "displays" -> car.driver()!=null;
                case "running_lights","destination_sign","interior_lights" -> true;
                default -> false;
            };
            int tint=group.equals("headlights")&&car.headlightColor()!=0?paint(car.headlightColor()):-1;
            boolean cockpit=group.equals("cabin")||group.equals("cabin_trim")||group.equals("dash_accent")||group.equals("displays");
            drawPart(car,partial,body,group,stack,solid,lit&&RoadClientSettings.enabled("vehicle_glow")?LightTexture.FULL_BRIGHT:light,1,tint,primary,secondary,cockpit&&car.mirrorCabin());
        }
        if(car.model().cityBus()&&car.trafficDriven()){
            BusDestinationSigns.render(car,stack,buffers);
            if(car.model().articulated()){
                stack.pushPose();
                rearPose(car,partial,stack);
                BusDestinationSigns.renderRear(car,stack,buffers);
                stack.popPose();
            }
        }
        float spin=Mth.lerp(partial,car.previousWheelRotation,car.wheelRotation);
        for(var wheel:body.wheels){
            stack.pushPose();
            if(wheel.groups().getFirst().startsWith("rear/"))rearPose(car,partial,stack);
            stack.translate(wheel.x(),wheel.y(),wheel.z());
            if(wheel.steers())stack.mulPose(Axis.YP.rotationDegrees(-car.steering()*26));
            stack.mulPose(Axis.XP.rotationDegrees(spin));
            for(String group:wheel.groups())body.render(group,stack,solid,
                car.model()==com.sanctuary.roads.vehicle.VehicleModel.CYBER_CYCLE&&group.endsWith("_ring")
                    ?LightTexture.FULL_BRIGHT:light,1,-1,primary,secondary,false);
            if(car.magneticLights()>0)magneticRim(car,wheel,stack,solid);
            stack.popPose();
        }
        if(car.model()==com.sanctuary.roads.vehicle.VehicleModel.LOGGING_TRAILER)
            TrailerCargoRender.render(car,stack,buffers,light);
        var glass=buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        body.render("glass",stack,glass,light,.31F,-1,-1,-1,false);
        if(car.model().articulated())drawPart(car,partial,body,"rear/glass",stack,glass,light,.31F,-1,-1,-1,false);
    }
    private static void rearPose(RoadVehicle bus,float partial,PoseStack stack){
        double pivot=RoadVehicle.ARTICULATION_PIVOT;
        stack.translate(0,0,pivot);
        stack.mulPose(Axis.YP.rotation(bus.articulation(partial)));
        stack.mulPose(Axis.XP.rotation(bus.rearPitch()));
        stack.mulPose(Axis.ZP.rotation(bus.rearRoll()));
        stack.translate(0,0,-pivot);
    }
    private static void drawPart(RoadVehicle car,float partial,CachedVoxelMesh mesh,String group,PoseStack stack,
                                 com.mojang.blaze3d.vertex.VertexConsumer out,int light,float alpha,int tint,
                                 int primary,int secondary,boolean mirror){
        stack.pushPose();
        if(group.startsWith("rear/"))rearPose(car,partial,stack);
        float flex=group.startsWith("joint/")?car.articulation(partial):0;
        mesh.render(group,stack,out,light,alpha,tint,primary,secondary,mirror,flex);
        stack.popPose();
    }
    private static void magneticRim(RoadVehicle car,CachedVoxelMesh.Wheel wheel,PoseStack stack,com.mojang.blaze3d.vertex.VertexConsumer solid){
        double radius=wheel.y()*.70;
        double half=car.model().motorcycle()?(car.model()==com.sanctuary.roads.vehicle.VehicleModel.CYBER_CYCLE?.39:
            wheel.steers()?.222:.285):car.model().width*.5-Math.abs(wheel.x())+.008;
        int red=car.magneticLights()==2?255:34,green=car.magneticLights()==2?194:151,blue=car.magneticLights()==2?36:255;
        for(int side:new int[]{-1,1})for(int step=0;step<24;step++){
            double a=step*Math.PI/12,b=(step+1)*Math.PI/12;
            double outer=radius+.018;
            for(int i=0;i<4;i++){
                double angle=i==0||i==3?a:b;
                double r=i<2?radius:outer;
                solid.addVertex(stack.last(),(float)(side*half),(float)(Math.sin(angle)*r),(float)(Math.cos(angle)*r))
                    .setColor(red,green,blue,255).setUv(.5F,.5F)
                    .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                    .setLight(LightTexture.FULL_BRIGHT).setNormal(stack.last(),side,0,0);
            }
        }
    }
    private static int paint(int dye){return dye<0?-1:0xFFFFFF&net.minecraft.world.item.DyeColor.byId(dye).getTextureDiffuseColor();}
    private static void hinge(PoseStack stack,double y,double z,float angle){
        stack.translate(0,y,z);
        stack.mulPose(Axis.XP.rotationDegrees(angle));
        stack.translate(0,-y,-z);
    }
}

