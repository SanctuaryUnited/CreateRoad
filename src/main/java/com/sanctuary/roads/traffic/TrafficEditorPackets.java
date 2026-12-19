package com.sanctuary.roads.traffic;

import dev.jonny.createroads.CreateRoads;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class TrafficEditorPackets {
    private TrafficEditorPackets() {}

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(EditStep.TYPE, EditStep.CODEC, (edit, context) -> {
            if (context.player() instanceof ServerPlayer player
                    && player.containerMenu instanceof TrafficMenu menu
                    && menu.containerId == edit.menuId() && !menu.editStep(player, edit)) {
                player.displayClientMessage(Component.literal("Schedule edit could not be saved. Reopen the instruction and try again."), true);
            }
        });
        registrar.playToServer(NameStop.TYPE, NameStop.CODEC, (edit, context) -> {
            if (context.player() instanceof ServerPlayer player
                    && player.containerMenu instanceof StopNameMenu menu && menu.containerId == edit.menuId()) {
                menu.rename(player, edit.name());
            }
        });
    }

    public record EditStep(int menuId, int revision, int index, int kind, int station, int value,
                           int condition, boolean either) implements CustomPacketPayload {
        private static final Type<EditStep> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID, "edit_schedule_step"));
        private static final StreamCodec<RegistryFriendlyByteBuf, EditStep> CODEC = StreamCodec.of(
            (buffer, edit) -> {
                buffer.writeVarInt(edit.menuId);
                buffer.writeInt(edit.revision);
                buffer.writeVarInt(edit.index);
                buffer.writeVarInt(edit.kind);
                buffer.writeVarInt(edit.station);
                buffer.writeVarInt(edit.value);
                buffer.writeVarInt(edit.condition);
                buffer.writeBoolean(edit.either);
            },
            buffer -> new EditStep(buffer.readVarInt(), buffer.readInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean()));
        @Override public Type<EditStep> type() { return TYPE; }
    }

    public record NameStop(int menuId, String name) implements CustomPacketPayload {
        private static final Type<NameStop> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID, "name_vehicle_stop"));
        private static final StreamCodec<RegistryFriendlyByteBuf, NameStop> CODEC = StreamCodec.of(
            (buffer, edit) -> {
                buffer.writeVarInt(edit.menuId);
                buffer.writeUtf(edit.name, StopNameMenu.MAX_NAME_LENGTH);
            },
            buffer -> new NameStop(buffer.readVarInt(), buffer.readUtf(StopNameMenu.MAX_NAME_LENGTH)));
        @Override public Type<NameStop> type() { return TYPE; }
    }
}
