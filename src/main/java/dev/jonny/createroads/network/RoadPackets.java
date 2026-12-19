package dev.jonny.createroads.network;

import dev.jonny.createroads.CreateRoads;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class RoadPackets {
  /** Set only by the client bootstrap. Common classes never reference Minecraft client classes. */
  public static Consumer<CompoundTag> clientReceiver = t -> {};

  public record Edit(CompoundTag data) implements CustomPacketPayload {
    public static final Type<Edit> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID, "edit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC =
        StreamCodec.of((b, p) -> b.writeNbt(p.data), b -> new Edit(b.readNbt()));

    @Override
    public Type<Edit> type() {
      return TYPE;
    }
  }

  public record Sync(CompoundTag data) implements CustomPacketPayload {
    public static final Type<Sync> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID, "sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC =
        StreamCodec.of((b, p) -> b.writeNbt(p.data), b -> new Sync(b.readNbt()));

    @Override
    public Type<Sync> type() {
      return TYPE;
    }
  }

  public static void register(RegisterPayloadHandlersEvent event) {
    var registrar = event.registrar("51");
    com.sanctuary.roads.VehicleRegistration.packets(registrar);
    dev.jonny.createroads.race.RacePackets.register(registrar);
    com.sanctuary.roads.traffic.TrafficEditorPackets.register(registrar);
    registrar.playToServer(
        Edit.TYPE,
        Edit.CODEC,
        (packet, ctx) -> {
          // readNbt() decodes an empty (TAG_End) payload as null.
          if (packet.data() != null && ctx.player() instanceof ServerPlayer player)
            if (packet.data().getString("op").startsWith("MAGNETIC_"))
              dev.jonny.createroads.magnetic.MagneticNetwork.edit(player, packet.data());
            else if (dev.jonny.createroads.hybrid.HybridServer.handles(packet.data().getString("op")))
              ctx.enqueueWork(
                  () -> dev.jonny.createroads.hybrid.HybridServer.handle(player, packet.data()));
            else RoadEditQueue.submit(player, packet.data());
        });
    registrar.playToClient(
        Sync.TYPE, Sync.CODEC, (packet, ctx) -> clientReceiver.accept(packet.data()));
  }
}
