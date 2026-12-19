package com.sanctuary.roads.client;

import com.sanctuary.roads.network.VehicleOptions;
import com.sanctuary.roads.vehicle.RoadVehicle;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.ArrayList;

final class CoupeScreen extends Screen {
    private final RoadVehicle car;
    private Button driftToggle,roof,station,left,right,lights,assist,braking,drift,junction,handDrive;
    private Button focusSetup;
    private int x,y;
    CoupeScreen(RoadVehicle car){super(Component.literal("Sanctuary Customs"));this.car=car;}
    @Override protected void init(){
        x=width/2-119;y=Math.max(4,height/2-(car.hasFocusSetup()?134:122));
        if(car.model().hasPaint()){
            button("Body Paint",x+10,y+21,104,()->minecraft.setScreen(new VehiclePaintScreen(car,this)));
            driftToggle=button("",x+122,y+21,106,()->option(VehicleOptions.Action.DRIFT_ENABLED,car.driftEnabled()?0:1,""));
        }else roof=button("",x+10,y+21,218,()->option(VehicleOptions.Action.ROOF,car.roofUp()?0:1,""));
        left=button("‹",x+10,y+44,22,()->station(-1));
        station=button("",x+35,y+44,169,()->station(1));
        right=button("›",x+207,y+44,21,()->station(1));
        lights=button("",x+10,y+67,218,ClientDriving::toggleHeadlights);
        for(var dye:DyeColor.values()){
            int i=dye.getId();
            var wool=wool(dye);
            Button b=button("",x+27+(i%8)*23,y+91+(i/8)*19,21,()->option(VehicleOptions.Action.COLOR,i,""));
            b.setTooltip(Tooltip.create(wool.getHoverName()));
        }
        assist=button("",x+10,y+128,218,()->option(VehicleOptions.Action.ASSIST,car.assist()?0:1,""));
        braking=button("",x+10,y+150,218,()->option(VehicleOptions.Action.BRAKING_ASSIST,car.brakeAssist()?0:1,""));
        drift=button("",x+10,y+172,218,()->option(VehicleOptions.Action.AUTO_DRIFT,(car.autoDrift()+1)%4,""));
        junction=button("",x+10,y+195,106,()->option(VehicleOptions.Action.JUNCTION_ASSIST,car.junctionAssist()?0:1,""));
        handDrive=button("",x+122,y+195,106,()->option(VehicleOptions.Action.RIGHT_HAND_DRIVE,car.rightHandDrive()?0:1,""));
        if(car.hasFocusSetup())focusSetup=button("",x+10,y+218,218,()->option(VehicleOptions.Action.FOCUS_SETUP,car.focusRally()?0:1,""));
        button("Done",x+64,y+(focusSetup==null?218:241),110,this::onClose);
        VehicleAudio.refreshCatalog();
        updateLabels();
    }
    private Button button(String label,int x,int y,int width,Runnable click){
        return addRenderableWidget(Button.builder(Component.literal(label),b->click.run()).bounds(x,y,width,20).build());
    }
    private static ItemStack wool(DyeColor dye){
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(dye.getName()+"_wool")));
    }
    private void station(int change){
        var options=new ArrayList<String>();
        options.add("");
        VehicleAudio.choices().forEach(s->options.add(s.id()));
        int index=Math.max(0,options.indexOf(car.station()));
        option(VehicleOptions.Action.RADIO,0,options.get(Math.floorMod(index+change,options.size())));
    }
    private void option(VehicleOptions.Action action,int value,String station){
        PacketDistributor.sendToServer(new VehicleOptions.Set(car.getId(),action,value,station));
    }
    private void updateLabels(){
        braking.setMessage(Component.literal("Braking Assist: "+(car.brakeAssist()?"On":"Off")));
        drift.setMessage(Component.literal("Auto Drift: "+new String[]{"Off","Normal bends","Sharp bends","All corners"}[car.autoDrift()]));
        boolean parked=Math.abs(car.speed())<.025F && car.onGround();
        junction.active=car.assist();
        junction.setMessage(Component.literal(car.junctionAssist()?"Junction Assist: On":"Junction Assist: Off"));
        handDrive.active=parked&&!car.model().fixedCabin();
        handDrive.setMessage(Component.literal(car.rightHandDrive()?"Right-hand drive":"Left-hand drive"));
        if(focusSetup!=null){
            focusSetup.active=car.canChangeFocusSetup();
            focusSetup.setMessage(Component.literal(car.focusRally()?"Setup: Rally tires + suspension":"Setup: Stock street"));
            focusSetup.setTooltip(Tooltip.create(Component.literal(focusSetup.active?
                "Swap tires and suspension to change class":"Stop on solid ground to change setup")));
        }
        if(driftToggle!=null){
            driftToggle.active=car.allowsDrift();
            driftToggle.setMessage(Component.literal(!driftToggle.active?
                (car.model().kind==com.sanctuary.roads.vehicle.VehicleModel.Kind.SERVICE?"Service":"Rally"):
                car.driftEnabled()?"Drifting: On":"Drifting: Off"));
        }
        drift.active=car.driftEnabled();
        if(roof!=null){roof.active=parked&&!car.roofMoving();
        roof.setMessage(Component.literal(car.roofMoving()?"Roof moving…":!parked?"Stop to operate the roof":car.roofUp()?"Lower Convertible Roof":"Raise Convertible Roof"));}
        station.setMessage(Component.literal(font.plainSubstrByWidth("Radio: "+VehicleAudio.radioStatus(car),163)));
        left.active=right.active=station.active=VehicleAudio.supported() &&
            (VehicleAudio.listingReady() || !car.station().isEmpty());
        lights.setMessage(Component.literal("Headlights: "+(ClientDriving.headlights()?"On":"Off")));
        assist.setMessage(Component.literal("Steering Assist: "+(car.assist()?car.guided()?"Lane locked":"Looking for road":"Off")));
    }
    @Override public void tick(){
        if(minecraft.player==null || minecraft.player.getVehicle()!=car || car.driver()!=minecraft.player){onClose();return;}
        updateLabels();
    }
    @Override public boolean keyPressed(int code,int scan,int modifiers){
        if(ClientRegistration.VEHICLE_MENU.matches(code,scan)){onClose();return true;}
        return super.keyPressed(code,scan,modifiers);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        super.render(g,mx,my,partial);
        g.drawCenteredString(font,title,width/2,y+7,0xFFFFFF);
        for(var dye:DyeColor.values()){
            int id=dye.getId(),left=x+27+(id%8)*23,top=y+91+(id/8)*19;
            g.renderItem(wool(dye),left+2,top+2);
            if(id==car.headlightColor())g.renderOutline(left,top,21,20,0xFFFFDA69);
        }
    }
    @Override public boolean isPauseScreen(){return false;}
}
