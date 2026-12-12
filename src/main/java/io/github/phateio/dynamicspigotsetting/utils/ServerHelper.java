package io.github.phateio.dynamicspigotsetting.utils;

import io.papermc.paper.configuration.WorldConfiguration;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

public class ServerHelper {

    static public double getTPS() {
        return MinecraftServer.getServer().getTPS()[0];
    }

    static public double getItemMerge() {
        return mergeRadius(MinecraftServer.getServer().getAllLevels().iterator().next()).item;
    }

    static public void setItemMerge(double radius) {
        MinecraftServer.getServer().getAllLevels().forEach((ws) -> mergeRadius(ws).item = radius);
    }

    static public double getExpMerge() {
        return mergeRadius(MinecraftServer.getServer().getAllLevels().iterator().next()).experience;
    }

    static public void setExpMerge(double radius) {
        MinecraftServer.getServer().getAllLevels().forEach((ws) -> mergeRadius(ws).experience = radius);
    }

    static private WorldConfiguration.Entities.Behavior.MergeRadius mergeRadius(ServerLevel level) {
        return level.paperConfig().entities.behavior.mergeRadius;
    }

}
