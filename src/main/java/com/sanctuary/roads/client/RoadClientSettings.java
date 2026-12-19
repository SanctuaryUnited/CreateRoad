package com.sanctuary.roads.client;

import com.sanctuary.roads.VehicleRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;

@EventBusSubscriber(modid=VehicleRegistration.ID,value=Dist.CLIENT)
public final class RoadClientSettings {
    private static final Path FILE=FMLPaths.CONFIGDIR.get().resolve("create-roads-client.properties");
    private static final Properties SETTINGS=new Properties();
    static {
        if(Files.isRegularFile(FILE))try(var in=Files.newInputStream(FILE)){SETTINGS.load(in);}
        catch(IOException|IllegalArgumentException e){com.mojang.logging.LogUtils.getLogger().warn("Could not load Create: Roads client settings",e);}
    }
    public static boolean enabled(String key) {
        return Boolean.parseBoolean(SETTINGS.getProperty(key,key.endsWith("voxel")||key.equals("camera_tilt")?"false":"true"));
    }
    static void toggle(String key) {
        set(key, Boolean.toString(!enabled(key)));
    }

    static String value(String key, String fallback) { return SETTINGS.getProperty(key, fallback); }

    private static void set(String key, String value) {
        SETTINGS.setProperty(key,value);
        try {
            Files.createDirectories(FILE.getParent());
            try(var out=Files.newOutputStream(FILE)){ SETTINGS.store(out,"Create: Roads client settings"); }
        } catch(IOException e){com.mojang.logging.LogUtils.getLogger().warn("Could not save Create: Roads client settings",e);}
    }
    @SubscribeEvent public static void command(RegisterClientCommandsEvent event) {
        var settings = Commands.literal("settings").executes(ctx -> open());
        event.getDispatcher().register(Commands.literal("roads")
            .then(Commands.literal("client").then(settings))
            .then(Commands.literal("settings").executes(ctx -> open()))
            .then(Commands.literal("vehicle_settings").executes(ctx -> open())));
    }

    public static int open() {
        var mc = Minecraft.getInstance();
        mc.execute(() -> mc.setScreen(new SettingsScreen()));
        return 1;
    }

    private static final class SettingsScreen extends Screen {
        private static final String[] TABS = {"Roads", "Vehicles", "Driving", "Performance"};
        private int tab, left, top, panel, row;

        SettingsScreen(){super(Component.literal("Create: Roads / Client settings"));}

        @Override protected void init(){
            panel=Math.min(448,width-16);
            left=(width-panel)/2;
            top=Math.max(4,(height-195)/2);
            row=top+51;
            int tabWidth=(panel-15)/4;
            for(int i=0;i<TABS.length;i++){
                int target=i;
                control(left+6+tabWidth*i,top+25,tabWidth-2,TABS[i],i==tab,()->tab=target);
            }
            switch(tab){
                case 0 -> {
                    option("Roads & structures · "+style("road_voxel"), ()->{
                    toggle("road_voxel");
                    dev.jonny.createroads.client.RoadRenderer.clear();
                    dev.jonny.createroads.client.RoadRenderer.previewChanged();
                    });
                    option("Reset regular road defaults",()->dev.jonny.createroads.client.RoadPreferences.reset(false));
                    option("Reset magnetic road defaults",()->dev.jonny.createroads.client.RoadPreferences.reset(true));
                }
                case 1 -> {
                    option("Vehicle rendering · "+style("vehicle_voxel"),()->toggle("vehicle_voxel"));
                    onOff("vehicle_glow","Glowing vehicle textures");
                    onOff("vehicle_audio","Vehicle engine and tire sounds");
                }
                case 2 -> {
                    onOff("camera_follow","Camera auto-centering");
                    onOff("camera_tilt","Camera tilt");
                    option("Default camera · "+value("camera_default","Current"),()->{
                        var choices=java.util.List.of("Current","First person","Chase","Front");
                        set("camera_default",choices.get((choices.indexOf(value("camera_default","Current"))+1)%choices.size()));
                    });
                    var player=minecraft.player;
                    if(player!=null&&player.getVehicle() instanceof com.sanctuary.roads.vehicle.RoadVehicle vehicle
                        &&vehicle.driver()==player)
                        option("Vehicle driving assists…",()->minecraft.setScreen(new CoupeScreen(vehicle)));
                }
                default -> {
                    onOff("road_culling","Road frustum culling");
                    option("Road detail reduction · "+(dev.jonny.createroads.hybrid.client.HybridSettings.lod?"On":"Off"),()->{
                        var v=dev.jonny.createroads.hybrid.client.HybridSettings.lod;
                        dev.jonny.createroads.hybrid.client.HybridSettings.lod=!v;
                        dev.jonny.createroads.hybrid.client.HybridSettings.save();
                    });
                }
            }
            control(left+panel-84,Math.min(height-24,top+169),75,"Done",true,this::onClose);
        }
        private static String style(String key){return enabled(key)?"Voxel":"Smooth";}
        private void onOff(String key,String label){option(label+" · "+(enabled(key)?"On":"Off"),()->toggle(key));}
        private void option(String label,Runnable action){
            control(left+10,row,panel-20,label,false,action);
            row+=25;
        }
        private void control(int x,int y,int width,String label,boolean selected,Runnable action){
            addRenderableWidget(new dev.jonny.createroads.client.HammerTheme.Control(x,y,width,20,label,selected,()->{
                action.run();
                if(minecraft.screen==this)rebuildWidgets();
            }));
        }
        @Override public void render(net.minecraft.client.gui.GuiGraphics g,int mx,int my,float partial){
            dev.jonny.createroads.client.HammerTheme.frame(g,left,top,panel,Math.min(195,height-top-4),0xff1e1e1b);
            g.drawString(font,title,left+9,top+8,dev.jonny.createroads.client.HammerTheme.GOLD);
            super.render(g,mx,my,partial);
        }
        @Override public boolean isPauseScreen(){return false;}
    }
}
