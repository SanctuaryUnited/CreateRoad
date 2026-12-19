package com.sanctuary.roads.client;

import com.sanctuary.roads.VehicleRegistration;
import com.mojang.blaze3d.platform.InputConstants;
import dev.jonny.createroads.client.RoadClient;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=VehicleRegistration.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class ClientRegistration {
    public static final KeyMapping LIGHTS=new KeyMapping("key.create_roads.headlights",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_L,"key.categories.create_roads");
    public static final KeyMapping VEHICLE_MENU=RoadClient.SETTINGS;
    static final KeyMapping CRUISE=new KeyMapping("key.create_roads.cruise",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_C,"key.categories.create_roads");
    static final KeyMapping JUNCTION_LEFT=RoadClient.UNDO;
    static final KeyMapping JUNCTION_RIGHT=RoadClient.EXTEND;
    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event){event.register(CRUISE);event.register(LIGHTS);}
    @SubscribeEvent public static void menus(RegisterMenuScreensEvent event){event.register(com.sanctuary.roads.traffic.TrafficMenu.TYPE.get(),TrafficScreen::new);
        event.register(com.sanctuary.roads.traffic.TrafficMenu.STOP_NAME.get(), StopNameScreen::new);
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event){
        event.registerEntityRenderer(VehicleRegistration.TEST_COUPE.get(),VehicleRenderer::new);
    }
}

