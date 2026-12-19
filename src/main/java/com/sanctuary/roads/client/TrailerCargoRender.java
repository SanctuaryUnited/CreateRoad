package com.sanctuary.roads.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sanctuary.roads.vehicle.RoadVehicle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Uses the installed block model and atlas, including resource packs and other mods' woods. */
final class TrailerCargoRender {
    private TrailerCargoRender(){}

    static void render(RoadVehicle trailer,PoseStack pose,MultiBufferSource buffers,int light){
        var item=trailer.visibleCargo();
        if(!(item.getItem() instanceof BlockItem block)||trailer.cargoCount()==0)return;
        var state=block.getBlock().defaultBlockState();
        if(state.hasProperty(BlockStateProperties.AXIS))state=state.setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        var renderer=Minecraft.getInstance().getBlockRenderer();
        int bars=Math.min(30,(trailer.cargoCount()+15)/16);
        boolean planks=item.is(ItemTags.PLANKS);
        float side=planks?.385F:.36F, height=planks?.16F:.30F;
        for(int i=0;i<bars;i++){
            int bay=i%3, column=(i/3)%5, row=i/15;
            float x=(column-2)*.416F-side*.5F;
            float y=1.34F+row*height;
            float center=3.60F-bay*3.61F;
            for(int piece=0;piece<3;piece++){
                pose.pushPose();
                pose.translate(x,y,center-1.36+piece*.90);
                pose.scale(side,height,.91F);
                renderer.renderSingleBlock(state,pose,buffers,light,OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
    }
}
