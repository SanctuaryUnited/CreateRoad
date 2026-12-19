package com.sanctuary.roads.client;

import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.network.DriveInput;
import com.sanctuary.roads.network.VehicleOptions;
import com.sanctuary.roads.vehicle.RoadVehicle;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid=VehicleRegistration.ID,value=Dist.CLIENT)
public final class ClientDriving {
    private static int previousVehicle=-1;
    private static boolean headlights;
    private static RoadVehicle cameraVehicle;
    private static float cameraHeading;
    static void toggleHeadlights(){headlights=!headlights;}
    static boolean headlights(){return headlights;}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        Minecraft mc=Minecraft.getInstance();
        var mounted=mc.player!=null&&mc.player.getVehicle() instanceof RoadVehicle vehicle?vehicle:null;
        if(mounted!=null&&mounted==cameraVehicle&&RoadClientSettings.enabled("camera_follow")){
            float delta=net.minecraft.util.Mth.wrapDegrees(mounted.getYRot()-cameraHeading);
            mc.player.setYRot(mc.player.getYRot()+delta);
        }
        cameraVehicle=mounted;
        if(mounted!=null)cameraHeading=mounted.getYRot();
        if(mc.player==null||!(mc.player.getVehicle() instanceof RoadVehicle car)||car.driver()!=mc.player){
            previousVehicle=-1;
            if(mounted!=null){
                while(ClientRegistration.VEHICLE_MENU.consumeClick()){}
                while(ClientRegistration.JUNCTION_LEFT.consumeClick()){}
                while(ClientRegistration.JUNCTION_RIGHT.consumeClick()){}
            }
            while(ClientRegistration.CRUISE.consumeClick()){}
            while(ClientRegistration.LIGHTS.consumeClick()){}
            return;
        }
        if(car.getId()!=previousVehicle){
            previousVehicle=car.getId();
            headlights=car.headlights();
            var camera=switch(RoadClientSettings.value("camera_default","Current")){
                case "First person" -> net.minecraft.client.CameraType.FIRST_PERSON;
                case "Chase" -> net.minecraft.client.CameraType.THIRD_PERSON_BACK;
                case "Front" -> net.minecraft.client.CameraType.THIRD_PERSON_FRONT;
                default -> mc.options.getCameraType();
            };
            mc.options.setCameraType(camera);
        }
        while(ClientRegistration.LIGHTS.consumeClick())toggleHeadlights();
        if(ClientRegistration.VEHICLE_MENU.consumeClick() && mc.screen==null)mc.setScreen(new CoupeScreen(car));
        boolean focused=mc.screen==null&&mc.isWindowActive();
        if(ClientRegistration.CRUISE.consumeClick()&&focused){
            var action=car.model().tractor()?VehicleOptions.Action.HORN:VehicleOptions.Action.CRUISE;
            PacketDistributor.sendToServer(new VehicleOptions.Set(car.getId(),action,car.cruise()?0:1,""));
        }
        queueTurn(car,ClientRegistration.JUNCTION_LEFT,-1,focused);
        queueTurn(car,ClientRegistration.JUNCTION_RIGHT,1,focused);
        if(mc.player.tickCount%2!=0)return;
        float throttle=focused?(mc.options.keyUp.isDown()?1:0)-(mc.options.keyDown.isDown()?1:0):0;
        // Positive yaw steers right when looking along the vehicle's forward axis.
        float steer=focused?(mc.options.keyRight.isDown()?1:0)-(mc.options.keyLeft.isDown()?1:0):0;
        PacketDistributor.sendToServer(new DriveInput(car.getId(),throttle,steer,!focused||mc.options.keyJump.isDown(),headlights,focused&&mc.options.keySprint.isDown()));
    }
    private static void queueTurn(RoadVehicle car,net.minecraft.client.KeyMapping key,int direction,boolean focused){
        if(key.consumeClick()&&focused&&car.assist()&&car.junctionAssist()){
            var player=Minecraft.getInstance().player;
            PacketDistributor.sendToServer(new com.sanctuary.roads.network.VehicleOptions.Set(car.getId(),
                com.sanctuary.roads.network.VehicleOptions.Action.JUNCTION_TURN,direction,""));
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(direction<0?"Left turn queued":"Right turn queued"),true);
        }
    }
    @SubscribeEvent public static void camera(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event){
        var mc=Minecraft.getInstance();
        if(mc.player==null||!RoadClientSettings.enabled("camera_tilt")||
            !(mc.player.getVehicle() instanceof RoadVehicle car)||car.magneticMode()!=0)return;
        float roll=car.stuntRoll((float)event.getPartialTick());
        event.setRoll(event.getRoll()+(mc.options.getCameraType().isMirrored()?-roll:roll));
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event){
        Minecraft mc=Minecraft.getInstance();
        if(mc.player==null||!(mc.player.getVehicle() instanceof RoadVehicle car))return;
        boolean singleSpeed=car.model()==com.sanctuary.roads.vehicle.VehicleModel.ALPHA_GP||car.model()==com.sanctuary.roads.vehicle.VehicleModel.CYBER_CYCLE;
        String text=String.format(java.util.Locale.ROOT,"SANCTUARY CUSTOMS   %3.0f MPH   %s   %s",
            com.sanctuary.roads.core.DrivingPhysics.toMph(Math.abs(car.speed())),
            car.speed()<-.01?"R":singleSpeed?"D":"D"+car.gear(),car.magneticMode()==2?"MAG BOOST":car.magneticMode()==1?"MAG GRIP":car.cruise()?"AUTO CRUISE":car.guided()?"LANE LOCK":car.assist()?"ASSIST READY":car.headlights()?"LIGHTS ON":"LIGHTS OFF");
        int x=event.getGuiGraphics().guiWidth()/2-mc.font.width(text)/2;
        event.getGuiGraphics().fill(x-8,event.getGuiGraphics().guiHeight()-66,x+mc.font.width(text)+8,event.getGuiGraphics().guiHeight()-38,0xC0182028);
        event.getGuiGraphics().drawString(mc.font,text,x,event.getGuiGraphics().guiHeight()-60,0xFF75DDD4);
        String help=car.driver()==mc.player?(car.model().motorcycle()?"W/S Drive   A/D Steer   Sprint Wheelie   Space Brake   R Menu":(car.model().tractor()?"W/S Drive   A/D Steer   Space Brake   C Horn   R Menu":"W/S Drive   A/D Steer   Space Brake   R Menu")):(car.trafficDriven()&&!car.routeNext().isEmpty()?car.routeNext()+"   ·   Shift to exit":"Passenger — Shift to exit");
        event.getGuiGraphics().drawString(mc.font,help,event.getGuiGraphics().guiWidth()/2-mc.font.width(help)/2,event.getGuiGraphics().guiHeight()-48,0xFFEEEEEE);
    }
}

