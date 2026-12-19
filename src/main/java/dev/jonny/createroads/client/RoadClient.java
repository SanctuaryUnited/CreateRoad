package dev.jonny.createroads.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.network.RoadPackets;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(
    modid = CreateRoads.MOD_ID,
    bus = EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class RoadClient {
  private static KeyMapping key(String name, int key) {
    return new KeyMapping(
        "key.create_roads." + name,
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        key,
        "key.categories.create_roads");
  }

  public static final KeyMapping SETTINGS = key("settings", GLFW.GLFW_KEY_R),
      FINISH = key("finish", GLFW.GLFW_KEY_ENTER),
      CANCEL = key("cancel", GLFW.GLFW_KEY_BACKSPACE),
      EXTEND = key("extend", GLFW.GLFW_KEY_X),
      EDIT = key("edit", GLFW.GLFW_KEY_V),
      YAW = key("yaw", GLFW.GLFW_KEY_H),
      UP = key("up", GLFW.GLFW_KEY_PAGE_UP),
      DOWN = key("down", GLFW.GLFW_KEY_PAGE_DOWN),
      UNDO = key("undo", GLFW.GLFW_KEY_Z),
      REDO = key("redo", GLFW.GLFW_KEY_Y),
      DELETE = key("delete", GLFW.GLFW_KEY_DELETE),
      DECK = key("cycle_deck", GLFW.GLFW_KEY_K),
      MAGNETIC_ROLL_LEFT = key("magnetic_roll_left", GLFW.GLFW_KEY_LEFT_BRACKET),
      MAGNETIC_ROLL_RIGHT = key("magnetic_roll_right", GLFW.GLFW_KEY_RIGHT_BRACKET);

  @SubscribeEvent
  public static void setup(FMLClientSetupEvent event) {
    event.enqueueWork(
        () -> {
          dev.jonny.createroads.hybrid.client.HybridSettings.load();
          dev.jonny.createroads.race.RacePackets.client = dev.jonny.createroads.race.RaceClient::receive;
          RoadPackets.clientReceiver =
              t -> {
                if (!dev.jonny.createroads.magnetic.MagneticNetwork.receive(
                        net.minecraft.client.Minecraft.getInstance().level, t)
                    && !dev.jonny.createroads.hybrid.client.HybridClient.receive(t))
                  ClientRoads.receive(t);
              };
        });
  }

  @SubscribeEvent
  public static void shaders(RegisterShadersEvent event) throws java.io.IOException {
    event.registerShader(
        new ShaderInstance(
            event.getResourceProvider(),
            ResourceLocation.fromNamespaceAndPath(CreateRoads.MOD_ID, "road"),
            DefaultVertexFormat.NEW_ENTITY),
        RoadRenderer::setVanillaShader);
  }

  @SubscribeEvent
  public static void keys(RegisterKeyMappingsEvent event) {
    for (KeyMapping k :
        new KeyMapping[] {
          SETTINGS, FINISH, CANCEL, EXTEND, EDIT, YAW, UP, DOWN, UNDO, REDO, DELETE, DECK,
          MAGNETIC_ROLL_LEFT, MAGNETIC_ROLL_RIGHT
        }) event.register(k);
  }
}
