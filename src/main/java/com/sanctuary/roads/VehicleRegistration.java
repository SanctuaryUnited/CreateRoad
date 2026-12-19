package com.sanctuary.roads;

import com.sanctuary.roads.network.DriveInput;
import com.sanctuary.roads.network.VehicleOptions;
import com.sanctuary.roads.vehicle.*;
import dev.jonny.createroads.CreateRoads;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.*;

public final class VehicleRegistration {
  public static final String ID = CreateRoads.MOD_ID;
  private static final DeferredRegister<EntityType<?>> ENTITIES =
      DeferredRegister.create(Registries.ENTITY_TYPE, ID);

  public static final DeferredHolder<EntityType<?>, EntityType<RoadVehicle>> TEST_COUPE =
      ENTITIES.register("test_coupe", () -> EntityType.Builder.of(RoadVehicle::new, MobCategory.MISC)
          .sized(1.85F, 1.35F).clientTrackingRange(12).updateInterval(1).build(ID + ":test_coupe"));

  public static final Map<VehicleModel, DeferredItem<Item>> VEHICLE_ITEMS = new EnumMap<>(VehicleModel.class);

  static {
    for (var model : VehicleModel.values()) {
      VEHICLE_ITEMS.put(model, CreateRoads.ITEMS.register(model.id,
          () -> new VehicleItem(model, new Item.Properties().stacksTo(1))));
    }
  }

  private VehicleRegistration() {}

  public static void register(IEventBus bus) {
    ENTITIES.register(bus);
    VehicleSounds.SOUNDS.register(bus);
  }

  public static void packets(PayloadRegistrar registrar) {
    registrar.playToServer(DriveInput.TYPE, DriveInput.CODEC, DriveInput::handle)
        .playToServer(VehicleOptions.Set.TYPE, VehicleOptions.Set.CODEC, VehicleOptions.Set::handle)
        .playToServer(VehicleOptions.CatalogRequest.TYPE, VehicleOptions.CatalogRequest.CODEC,
            VehicleOptions.CatalogRequest::handle)
        .playToClient(VehicleOptions.Catalog.TYPE, VehicleOptions.Catalog.CODEC,
            (packet, context) -> com.sanctuary.roads.client.VehicleAudio.receive(packet));
  }
}
