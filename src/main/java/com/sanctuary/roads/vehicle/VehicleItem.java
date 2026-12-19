package com.sanctuary.roads.vehicle;

import com.sanctuary.roads.VehicleRegistration;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

public final class VehicleItem extends Item {
    private final VehicleModel model;
    public VehicleItem(Properties props){this(VehicleModel.COUPE,props);}
    public VehicleItem(VehicleModel model,Properties props){super(props);this.model=model;}
    @Override public InteractionResult useOn(UseOnContext ctx){
        if(ctx.getPlayer()==null)return InteractionResult.PASS;
        if(!ctx.getLevel().mayInteract(ctx.getPlayer(),ctx.getClickedPos()))return InteractionResult.FAIL;
        if(!ctx.getLevel().isClientSide){
            RoadVehicle car=VehicleRegistration.TEST_COUPE.get().create(ctx.getLevel());
            if(car==null)return InteractionResult.FAIL;
            car.setModel(model);
            if(model.hasPaint()){car.setAssist(true);car.setBrakeAssist(true);}
            var paint=ctx.getItemInHand().get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if(paint!=null)car.readCustomization(paint.copyTag());
            Vec3 at=ctx.getClickLocation().add(0,.05,0);
            car.moveTo(at.x,at.y,at.z,ctx.getPlayer().getYRot(),0);
            if(!ctx.getLevel().noCollision(car,car.getBoundingBox()))return InteractionResult.FAIL;
            if(!ctx.getLevel().addFreshEntity(car))return InteractionResult.FAIL;
            if(!ctx.getPlayer().isCreative())ctx.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }
}

