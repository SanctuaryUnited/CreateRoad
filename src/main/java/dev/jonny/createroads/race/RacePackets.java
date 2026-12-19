package dev.jonny.createroads.race;

import dev.jonny.createroads.CreateRoads;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class RacePackets {
  private RacePackets() {}
  public static Consumer<CompoundTag> client = ignored -> {};
  public record Sync(CompoundTag value) implements CustomPacketPayload {
    static final Type<Sync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID,"race"));
    static final StreamCodec<RegistryFriendlyByteBuf,Sync> CODEC =
        StreamCodec.of((buf, packet) -> buf.writeNbt(packet.value), buf -> new Sync(buf.readNbt()));
    @Override public Type<Sync> type() { return TYPE; }
  }
  public record Pick(BlockPos position) implements CustomPacketPayload {
    static final Type<Pick> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID,"race_pick"));
    static final StreamCodec<RegistryFriendlyByteBuf,Pick> CODEC =
        StreamCodec.of((buf, packet) -> buf.writeBlockPos(packet.position), buf -> new Pick(buf.readBlockPos()));
    @Override public Type<Pick> type() { return TYPE; }
  }
  public static void register(PayloadRegistrar registrar) {
    registrar.playToServer(Pick.TYPE,Pick.CODEC,(packet,ctx)->{
      if(ctx.player() instanceof ServerPlayer player) Races.selectAnchor(player,packet.position);
    });
    registrar.playToClient(Sync.TYPE, Sync.CODEC, (packet, ctx) -> client.accept(packet.value));
  }
  static void send(ServerPlayer player, String type, CompoundTag tag) {
    tag.putString("type",type);
    PacketDistributor.sendToPlayer(player, new Sync(tag));
  }
}
