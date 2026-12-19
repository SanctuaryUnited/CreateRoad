package com.sanctuary.roads.traffic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Compact item data. Position and dimension keep duplicate station names distinct. */
public record VehicleSchedule(String dimension, boolean repeat, List<Step> steps) {
    public static final int MAX_STEPS=24;
    public enum Kind { DRIVE, SPEED, HOME }
    public enum Condition { STATION_DEFAULT, TIMER, REDSTONE, LOADED, EMPTY }
    public record Step(Kind kind, BlockPos stop, String name, int value, Condition condition, boolean either) {
        public static Step drive(BlockPos pos,String name) {
            return new Step(Kind.DRIVE,pos,name,5,Condition.STATION_DEFAULT,false);
        }
        public static Step speed(int mph) {
            return new Step(Kind.SPEED,BlockPos.ZERO,"",mph,Condition.TIMER,false);
        }
        public static Step home() {
            return new Step(Kind.HOME,BlockPos.ZERO,"Home",0,Condition.TIMER,false);
        }
    }
    record Visit(BlockPos position,int speed,Step step) {}

    public VehicleSchedule {
        steps=List.copyOf(steps.stream().limit(MAX_STEPS).toList());
    }

    List<Visit> visits(BlockPos home) {
        var result=new ArrayList<Visit>();
        int speed=120;
        for(var step:steps){
            switch(step.kind()){
                case SPEED -> speed=step.value();
                case DRIVE -> result.add(new Visit(step.stop(),speed,step));
                case HOME -> {
                    if(home==null)return List.of();
                    result.add(new Visit(home,speed,step));
                }
            }
        }
        return List.copyOf(result);
    }

    public static VehicleSchedule read(ItemStack item) {
        return read(item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag());
    }
    static VehicleSchedule read(CompoundTag tag) {
        var steps=new ArrayList<Step>();
        for(Tag element:tag.getList("Steps",Tag.TAG_COMPOUND)){
            if(steps.size()>=MAX_STEPS)break;
            var row=(CompoundTag)element;
            int type=row.getInt("Kind"), condition=row.getInt("Condition");
            if(type<0||type>=Kind.values().length||condition<0||condition>=Condition.values().length)continue;
            var kind=Kind.values()[type];
            steps.add(new Step(kind,BlockPos.of(row.getLong("Stop")),TrafficMarker.clamp(row.getString("Name"),36),
                Math.clamp(row.getInt("Value"),kind==Kind.SPEED?1:0,kind==Kind.SPEED?120:300),
                Condition.values()[condition],row.getBoolean("Either")));
        }
        return new VehicleSchedule(tag.getString("Dimension"),!tag.contains("Loop")||tag.getBoolean("Loop"),steps);
    }
    CompoundTag save() {
        var tag=new CompoundTag();
        tag.putString("Dimension",dimension);
        tag.putBoolean("Loop",repeat);
        var rows=new ListTag();
        for(var step:steps){
            var row=new CompoundTag();
            row.putInt("Kind",step.kind().ordinal());
            row.putLong("Stop",step.stop().asLong());
            row.putString("Name",step.name());
            row.putInt("Value",step.value());
            row.putInt("Condition",step.condition().ordinal());
            row.putBoolean("Either",step.either());
            rows.add(row);
        }
        tag.put("Steps",rows);
        return tag;
    }
    public int revision() { return save().hashCode(); }

    void write(ItemStack item) {
        item.set(DataComponents.CUSTOM_DATA,CustomData.of(save()));
    }
}
