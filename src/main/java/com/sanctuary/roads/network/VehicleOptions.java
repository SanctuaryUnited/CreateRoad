package com.sanctuary.roads.network;

import com.sanctuary.roads.VehicleRegistration;
import com.sanctuary.roads.compat.CsuRadio;
import com.sanctuary.roads.vehicle.RoadVehicle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class VehicleOptions {
    private VehicleOptions() {}
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(VehicleRegistration.ID,path));
    }

    public enum Action { ROOF, LIGHTS, COLOR, RADIO, ASSIST, BRAKING_ASSIST, AUTO_DRIFT, PRIMARY_PAINT, SECONDARY_PAINT, DRIFT_ENABLED, JUNCTION_ASSIST, JUNCTION_TURN, RIGHT_HAND_DRIVE, CRUISE, FOCUS_SETUP, HORN }
    public record Set(int vehicle, Action action, int value, String station) implements CustomPacketPayload {
        public static final Type<Set> TYPE = VehicleOptions.type("vehicle_option");
        public static final StreamCodec<RegistryFriendlyByteBuf,Set> CODEC = StreamCodec.of(
            (b,p) -> { b.writeVarInt(p.vehicle); b.writeEnum(p.action); b.writeVarInt(p.value); b.writeUtf(p.station,36); },
            b -> new Set(b.readVarInt(),b.readEnum(Action.class),b.readVarInt(),b.readUtf(36)));
        @Override public Type<Set> type() { return TYPE; }
        public static void handle(Set packet, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player) ||
                !(player.getVehicle() instanceof RoadVehicle car) ||
                car.getId() != packet.vehicle || car.driver() != player) return;
            switch (packet.action) {
                case ROOF -> car.requestRoof(packet.value == 1);
                case LIGHTS -> car.setHeadlights(packet.value == 1);
                case COLOR -> car.setHeadlightColor(packet.value);
                case RADIO -> {
                    if (CsuRadio.accepts(player.serverLevel(),packet.station)) car.setStation(packet.station);
                }
                case BRAKING_ASSIST -> car.setBrakeAssist(packet.value==1);
                case PRIMARY_PAINT -> car.setPaint(true,packet.value);
                case SECONDARY_PAINT -> car.setPaint(false,packet.value);
                case DRIFT_ENABLED -> car.setDriftEnabled(packet.value==1);
                case AUTO_DRIFT -> car.setAutoDrift(packet.value);
                case JUNCTION_ASSIST -> car.setJunctionAssist(packet.value==1);
                case JUNCTION_TURN -> car.requestJunctionTurn(packet.value);
                case FOCUS_SETUP -> {
                    if(packet.value==0||packet.value==1)car.requestFocusSetup(packet.value==1);
                }
                case HORN -> car.soundHorn();
                case CRUISE -> car.setCruise(packet.value==1);
                case RIGHT_HAND_DRIVE -> car.setRightHandDrive(packet.value==1);
                case ASSIST -> car.setAssist(packet.value == 1);
            }
        }
    }

    public record CatalogRequest(int vehicle, boolean full) implements CustomPacketPayload {
        public static final Type<CatalogRequest> TYPE = VehicleOptions.type("vehicle_radio_query");
        public static final StreamCodec<RegistryFriendlyByteBuf,CatalogRequest> CODEC = StreamCodec.of(
            (b,p) -> { b.writeVarInt(p.vehicle); b.writeBoolean(p.full); },
            b -> new CatalogRequest(b.readVarInt(),b.readBoolean()));
        private static final java.util.Map<ServerPlayer,Long> LAST_REQUEST = new java.util.WeakHashMap<>();
        @Override public Type<CatalogRequest> type() { return TYPE; }
        public static void handle(CatalogRequest packet, IPayloadContext context) {
            if (!(context.player() instanceof ServerPlayer player) ||
                !(player.getVehicle() instanceof RoadVehicle car) || car.getId() != packet.vehicle) return;
            long tick = player.serverLevel().getGameTime();
            Long last = LAST_REQUEST.get(player);
            if (last != null && tick >= last && tick - last < 10) return;
            LAST_REQUEST.put(player,tick);
            var catalog = CsuRadio.stations(player.serverLevel());
            boolean full = packet.full && car.driver() == player;
            var stations = full ? catalog : catalog.stream().filter(s -> s.id().equals(car.station())).toList();
            PacketDistributor.sendToPlayer(player,new Catalog(car.getId(),full,stations));
        }
    }

    public record Catalog(int vehicle, boolean full, List<CsuRadio.Station> stations) implements CustomPacketPayload {
        public static final Type<Catalog> TYPE = VehicleOptions.type("vehicle_radio_catalog");
        public static final StreamCodec<RegistryFriendlyByteBuf,Catalog> CODEC = StreamCodec.of(
            (b,p) -> {
                b.writeVarInt(p.vehicle); b.writeBoolean(p.full); b.writeVarInt(p.stations.size());
                for (var s : p.stations) { b.writeUtf(s.id(),36); b.writeUtf(s.name(),32); b.writeUtf(s.url(),256); }
            },
            b -> {
                int vehicle = b.readVarInt();
                boolean full = b.readBoolean();
                int count = b.readVarInt();
                if (count < 0 || count > 16) throw new IllegalArgumentException("Invalid CSU station count");
                var stations = new ArrayList<CsuRadio.Station>(count);
                for (int i = 0; i < count; i++) stations.add(new CsuRadio.Station(b.readUtf(36),b.readUtf(32),b.readUtf(256)));
                return new Catalog(vehicle,full,List.copyOf(stations));
            });
        @Override public Type<Catalog> type() { return TYPE; }
    }
}
