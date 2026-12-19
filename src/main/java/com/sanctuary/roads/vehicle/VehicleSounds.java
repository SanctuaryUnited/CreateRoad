package com.sanctuary.roads.vehicle;

import com.sanctuary.roads.VehicleRegistration;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class VehicleSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT,VehicleRegistration.ID);
    public static final DeferredHolder<SoundEvent,SoundEvent> MOTOR = register("coupe.motor");
    public static final DeferredHolder<SoundEvent,SoundEvent> V8 = register("coupe.v8");
    public static final DeferredHolder<SoundEvent,SoundEvent> V10 = register("coupe.v10");
    public static final DeferredHolder<SoundEvent,SoundEvent> V12 = register("coupe.v12");
    public static final DeferredHolder<SoundEvent,SoundEvent> ELECTRIC = register("coupe.electric");
    public static final DeferredHolder<SoundEvent,SoundEvent> WHINE = register("coupe.whine");
    public static final DeferredHolder<SoundEvent,SoundEvent> TIRES = register("coupe.tires");
    public static final DeferredHolder<SoundEvent,SoundEvent> RADIO = register("coupe.radio");
    public static final DeferredHolder<SoundEvent,SoundEvent> MAGNET = register("vehicle.magnet");
    public static final DeferredHolder<SoundEvent,SoundEvent> SEMI_DIESEL = register("vehicle.semi_diesel");
    public static final DeferredHolder<SoundEvent,SoundEvent> SEMI_HORN = register("vehicle.semi_horn");
    public static final DeferredHolder<SoundEvent,SoundEvent> SEMI_BRAKE = register("vehicle.semi_brake");
    private VehicleSounds() {}
    private static DeferredHolder<SoundEvent,SoundEvent> register(String name) {
        var id = ResourceLocation.fromNamespaceAndPath(VehicleRegistration.ID,name);
        return SOUNDS.register(name,() -> SoundEvent.createVariableRangeEvent(id));
    }
}
