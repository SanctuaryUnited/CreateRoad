package com.sanctuary.roads.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sanctuary.roads.vehicle.RoadVehicle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;

/** Route names are supplied by the server; glyphs use the installed Minecraft font. */
final class BusDestinationSigns {
    private static final int AMBER=0xFFFFB233;
    private BusDestinationSigns(){}

    static void render(RoadVehicle bus,PoseStack stack,MultiBufferSource buffers){
        double shift=bus.model().articulated()?3.5:0;
        String line=bus.routeLine();
        String terminus=bus.routeTerminus();
        String next=bus.routeNext();
        if(terminus.isEmpty())terminus="Not in service";
        String exterior=line.isEmpty()?terminus:line+"  "+terminus;
        text(exterior,0,2.410,6.009+shift,0,2.27,.021F,stack,buffers);
        // This screen faces the aisle behind the driver.
        if(!next.isEmpty())text(next,0,2.342,3.827+shift,180,1.12,.016F,stack,buffers);
        if(!line.isEmpty()&&!bus.model().articulated())
            text(line,.912,2.024,-6.009,180,.48,.019F,stack,buffers);
    }

    static void renderRear(RoadVehicle bus,PoseStack stack,MultiBufferSource buffers){
        if(!bus.routeLine().isEmpty())text(bus.routeLine(),.912,2.024,-9.509,180,.48,.019F,stack,buffers);
    }

    private static void text(String value,double x,double y,double z,float rotation,double span,
            float maxScale,PoseStack stack,MultiBufferSource buffers){
        var font=Minecraft.getInstance().font;
        int width=font.width(value);
        if(width==0)return;
        float scale=(float)Math.min(maxScale,span/width);
        stack.pushPose();
        stack.translate(x,y,z);
        stack.mulPose(Axis.YP.rotationDegrees(rotation));
        stack.scale(scale,-scale,scale);
        font.drawInBatch(value,-width*.5F,.2F,AMBER,false,stack.last().pose(),buffers,
            Font.DisplayMode.POLYGON_OFFSET,0,LightTexture.FULL_BRIGHT);
        stack.popPose();
    }
}
