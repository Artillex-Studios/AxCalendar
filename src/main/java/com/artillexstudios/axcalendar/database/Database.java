package com.artillexstudios.axcalendar.database;

import it.unimi.dsi.fastutil.ints.IntSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public interface Database {

    String getType();

    void setup();

    boolean claim(@NotNull UUID uuid, @NotNull String period, int day, int ipKey);

    @Nullable
    IntSet claimedDays(@NotNull UUID uuid, @NotNull String period);

    int countIps(@NotNull String period, int day, int ipKey);

    boolean reset(@NotNull UUID uuid);

    @NotNull
    List<PendingReward> pendingRewards(@NotNull UUID uuid);

    void removePendingReward(@NotNull UUID uuid, @NotNull PendingReward reward);

    void disable();
}
