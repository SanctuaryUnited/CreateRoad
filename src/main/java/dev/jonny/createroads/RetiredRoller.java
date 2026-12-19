package dev.jonny.createroads;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Compatibility ID only; remove carried/dropped old rollers without a missing-registry prompt. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class RetiredRoller {
  private static void clean(Player p) {
    for (int i = 0; i < p.getInventory().getContainerSize(); i++)
      if (p.getInventory().getItem(i).is(CreateRoads.RETIRED_ROLLER.get()))
        p.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
  }

  @SubscribeEvent
  public static void login(PlayerEvent.PlayerLoggedInEvent event) {
    clean(event.getEntity());
  }

  @SubscribeEvent
  public static void joined(EntityJoinLevelEvent event) {
    if (event.getLevel().isClientSide) return;
    if (event.getEntity() instanceof ItemEntity item
        && item.getItem().is(CreateRoads.RETIRED_ROLLER.get())) {
      event.setCanceled(true);
      item.discard();
    }
  }
}
