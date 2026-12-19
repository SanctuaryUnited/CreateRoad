package dev.jonny.createroads.client;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.road.RoadSpline;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Hover targeting is updated on ticks; fill geometry is cached by the renderer. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID, value = Dist.CLIENT)
public final class ToolHighlights {
  public static RoadSpline hovered;

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    var mc = Minecraft.getInstance();
    if (mc.player == null || !FourTools.wand()) {
      hovered = null;
      return;
    }
    if (mc.screen == null) hovered = AnchorController.pick();
  }
}
