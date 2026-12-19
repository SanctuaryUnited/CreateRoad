package dev.jonny.createroads.collision;

import dev.jonny.createroads.CreateRoads;
import dev.jonny.createroads.road.RoadNetwork;
import java.util.Locale;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Operator-only, read-only checks for the actual running server and road contacts. */
@EventBusSubscriber(modid = CreateRoads.MOD_ID)
public final class CollisionDiagnostics {
  @SubscribeEvent
  public static void started(ServerStartedEvent event) {
    CreateRoads.LOGGER.info(
        "Create: Roads {}: overlay world collision enabled; server={}, Youer={}",
        version("create_roads"),
        event.getServer().getServerModName(),
        version("youer"));
  }

  private static String version(String id) {
    return ModList.get()
        .getModContainerById(id)
        .map(c -> c.getModInfo().getVersion().toString())
        .orElse("absent");
  }

  @SubscribeEvent
  public static void commands(RegisterCommandsEvent event) {
    event
        .getDispatcher()
        .register(
            Commands.literal("create_roads")
                .requires(s -> s.hasPermission(2))
                .then(
                    Commands.literal("collision")
                        .executes(
                            ctx -> {
                              var source = ctx.getSource();
                              var player = source.getPlayerOrException();
                              var level = player.serverLevel();
                              var network = RoadNetwork.get(level);
                              var body = player.getBoundingBox();
                              var support = body.inflate(.0625).expandTowards(0, -.55, 0);
                              int bodyShapes = RoadCollisionAccess.query(level, body).size();
                              int nearbyShapes = RoadCollisionAccess.query(level, support).size();
                              int worldShapes = 0;
                              for (var shape : level.getBlockCollisions(player, support))
                                if (!shape.isEmpty()) worldShapes++;
                              String text =
                                  String.format(
                                      Locale.ROOT,
                                      "Create: Roads %s | server=%s | Youer=%s | dimension=%s |"
                                          + " roads=%d modules=%d | position=%.2f,%.2f,%.2f |"
                                          + " overlay body=%d nearby=%d world=%d | noPhysics=%s"
                                          + " flying=%s mode=%s",
                                      version("create_roads"),
                                      source.getServer().getServerModName(),
                                      version("youer"),
                                      level.dimension().location(),
                                      network.roads().size(),
                                      network.modules().size(),
                                      player.getX(),
                                      player.getY(),
                                      player.getZ(),
                                      bodyShapes,
                                      nearbyShapes,
                                      worldShapes,
                                      player.noPhysics,
                                      player.getAbilities().flying,
                                      player.gameMode.getGameModeForPlayer());
                              source.sendSuccess(() -> Component.literal(text), false);
                              CreateRoads.LOGGER.info(
                                  "Collision diagnostic for {}: {}",
                                  player.getGameProfile().getName(),
                                  text);
                              return 1;
                            })));
  }
}
