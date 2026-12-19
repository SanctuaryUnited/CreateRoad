package com.sanctuary.roads.traffic;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class ScheduleItem extends Item {
    ScheduleItem(Properties properties){super(properties);}

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        if(hand!=InteractionHand.MAIN_HAND)return InteractionResultHolder.pass(player.getItemInHand(hand));
        if(player instanceof ServerPlayer server)TrafficMenu.open(server,null,Component.translatable("item.create_roads.vehicle_schedule"));
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }
}
