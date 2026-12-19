package com.sanctuary.roads.compat;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;

/** Bridges to the installed CSU V18.4 world catalog; CSU owns the data. */
public final class CsuRadio {
    public static final String MOD = "createtransit";
    public static final String PACKAGE = "com.sanctuarygames.createtransit.";
    public record Station(String id, String name, String url) {}
    private record Catalog(Method get, Method snapshot, Method station) {}
    private static final class ServerBridge {
        static final Catalog CATALOG = resolve();
        private static Catalog resolve() {
            if (!ModList.get().isLoaded(MOD)) return null;
            try {
                Class<?> type = Class.forName(PACKAGE + "radio.RadioStations");
                return new Catalog(type.getMethod("get", ServerLevel.class), type.getMethod("snapshot"),
                    type.getMethod("station", String.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                LogUtils.getLogger().warn("Create: Roads could not find the CSU radio catalog", e);
                return null;
            }
        }
    }
    private CsuRadio() {}
    public static List<Station> stations(ServerLevel level) {
        var bridge = ServerBridge.CATALOG;
        if (bridge == null) return List.of();
        try {
            var snapshot = (CompoundTag) bridge.snapshot.invoke(bridge.get.invoke(null, level));
            var tags = snapshot.getList("Stations", Tag.TAG_COMPOUND);
            var result = new ArrayList<Station>();
            for (int i = 0; i < Math.min(16, tags.size()); i++) {
                var tag = tags.getCompound(i);
                result.add(new Station(tag.getString("Id"), tag.getString("Name"), tag.getString("Url")));
            }
            return List.copyOf(result);
        } catch (ReflectiveOperationException e) {
            LogUtils.getLogger().debug("Unable to read CSU's current radio stations", e);
            return List.of();
        }
    }
    public static boolean accepts(ServerLevel level, String id) {
        if (id.isEmpty()) return true;
        var bridge = ServerBridge.CATALOG;
        if (bridge == null) return false;
        try {
            return bridge.station.invoke(bridge.get.invoke(null, level), id) != null;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
