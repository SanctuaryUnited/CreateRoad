package com.sanctuary.roads.network;

import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.vehicle.RoadVehicle;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Only controls cross the trust boundary. Never accepts client position, velocity or tuning values. */
public record DriveInput(int entityId,float throttle,float steer,boolean handbrake,boolean headlights,boolean sprint) implements CustomPacketPayload {
    public DriveInput(int id,float throttle,float steer,boolean handbrake,boolean headlights) {
        this(id,throttle,steer,handbrake,headlights,false);
    }
    public static final Type<DriveInput> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(VehicleRegistration.ID,"drive"));
    public static final StreamCodec<RegistryFriendlyByteBuf,DriveInput> CODEC=StreamCodec.of(
        (buf,p)->{buf.writeVarInt(p.entityId);buf.writeFloat(p.throttle);buf.writeFloat(p.steer);buf.writeBoolean(p.handbrake);buf.writeBoolean(p.headlights);buf.writeBoolean(p.sprint);},
        buf->new DriveInput(buf.readVarInt(),buf.readFloat(),buf.readFloat(),buf.readBoolean(),buf.readBoolean(),buf.readBoolean()));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void handle(DriveInput p,IPayloadContext ctx) {
        if(!Float.isFinite(p.throttle)||!Float.isFinite(p.steer)||Math.abs(p.throttle)>1||Math.abs(p.steer)>1)return;
        if(ctx.player().getVehicle() instanceof RoadVehicle car && car.getId()==p.entityId && car.driver()==ctx.player())
            car.acceptInput(p.throttle,p.steer,p.handbrake,p.headlights,p.sprint);
    }
}

