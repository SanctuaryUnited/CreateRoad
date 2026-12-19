package com.sanctuary.roads.client;

import com.sanctuary.roads.network.VehicleOptions;
import com.sanctuary.roads.vehicle.RoadVehicle;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;

final class VehiclePaintScreen extends Screen {
    private final RoadVehicle car;
    private final Screen parent;
    private int x,y;
    VehiclePaintScreen(RoadVehicle car,Screen parent){
        super(Component.literal("Body Paint"));this.car=car;this.parent=parent;
    }
    @Override protected void init(){
        x=width/2-111;y=Math.max(2,height/2-91);
        for(boolean primary:new boolean[]{true,false}){
            int top=top(primary);
            for(var dye:DyeColor.values()){
                int id=dye.getId();
                var name=Component.translatable("block.minecraft."+dye.getName()+"_wool");
                addRenderableWidget(Button.builder(Component.empty(),b->set(primary,id))
                    .bounds(x+id*14,top,13,19).tooltip(Tooltip.create(name)).build());
            }
            addRenderableWidget(Button.builder(Component.literal("Original Finish"),b->set(primary,-1))
                .bounds(x,top+23,112,20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Back"),b->onClose())
            .bounds(width/2-38,y+159,76,20).build());
    }
    private int top(boolean primary){return y+(primary?35:103);}
    private void set(boolean primary,int color){
        PacketDistributor.sendToServer(new VehicleOptions.Set(car.getId(),
            primary?VehicleOptions.Action.PRIMARY_PAINT:VehicleOptions.Action.SECONDARY_PAINT,color,""));
    }
    @Override public void render(GuiGraphics graphics,int mx,int my,float delta){
        super.render(graphics,mx,my,delta);
        graphics.drawCenteredString(font,title,width/2,y+4,0xFFFFFF);
        for(boolean primary:new boolean[]{true,false}){
            int top=top(primary);
            graphics.drawString(font,primary?"Primary":"Secondary",x,top-13,0xFFFFFFFF);
            for(var dye:DyeColor.values()){
                int left=x+dye.getId()*14;
                graphics.fill(left+2,top+2,left+11,top+17,0xFF000000|dye.getTextureDiffuseColor());
                if(car.paint(primary)==dye.getId())graphics.renderOutline(left,top,13,19,0xFFFFDE70);
            }
        }
    }
    @Override public void tick(){
        if(minecraft.player==null||minecraft.player.getVehicle()!=car||car.driver()!=minecraft.player)minecraft.setScreen(null);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public boolean isPauseScreen(){return false;}
}
