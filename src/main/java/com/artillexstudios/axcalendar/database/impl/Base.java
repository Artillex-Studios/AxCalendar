package com.artillexstudios.axcalendar.database.impl;

import com.artillexstudios.axcalendar.AxCalendar;
import com.artillexstudios.axcalendar.database.Database;
import com.artillexstudios.axcalendar.database.PendingReward;
import com.artillexstudios.axcalendar.utils.CalendarUtils;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

public abstract class Base implements Database {
    private static final String CREATE_TABLE = """
            CREATE TABLE IF NOT EXISTS axcalendar_claims (
                player_uuid VARCHAR(36) NOT NULL,
                claim_period VARCHAR(7) NOT NULL,
                claim_day INT NOT NULL,
                ip INT NOT NULL,
                PRIMARY KEY (player_uuid, claim_period, claim_day)
            )
            """;
    private static final String CREATE_PENDING_TABLE = """
            CREATE TABLE IF NOT EXISTS axcalendar_pending (
                player_uuid VARCHAR(36) NOT NULL,
                claim_period VARCHAR(7) NOT NULL,
                claim_day INT NOT NULL,
                PRIMARY KEY (player_uuid, claim_period, claim_day)
            )
            """;
    private static final String ADD_PENDING = "INSERT INTO axcalendar_pending (player_uuid, claim_period, claim_day) VALUES (?, ?, ?)";
    private static final String LIST_PENDING = "SELECT claim_period, claim_day FROM axcalendar_pending WHERE player_uuid = ?";
    private static final String REMOVE_PENDING = "DELETE FROM axcalendar_pending WHERE player_uuid = ? AND claim_period = ? AND claim_day = ?";
    private static final String DELETE_USER_PENDING = "DELETE FROM axcalendar_pending WHERE player_uuid = ?";
    private static final String CREATE_IP_INDEX = "CREATE INDEX idx_axcalendar_claims_ip ON axcalendar_claims (claim_period, claim_day, ip)";
    private static final String LEGACY_PROBE = "SELECT 1 FROM axcalendar_data WHERE 1 = 0";
    private static final String LEGACY_RENAME = "ALTER TABLE axcalendar_data RENAME TO axcalendar_data_legacy";
    private static final String CLAIM = "INSERT INTO axcalendar_claims (player_uuid, claim_period, claim_day, ip) VALUES (?, ?, ?, ?)";
    private static final String CLAIMED_DAYS = "SELECT claim_day FROM axcalendar_claims WHERE player_uuid = ? AND claim_period = ?";
    private static final String COUNT_IP = "SELECT COUNT(*) FROM axcalendar_claims WHERE claim_period = ? AND claim_day = ? AND ip = ?";
    private static final String DELETE_USER = "DELETE FROM axcalendar_claims WHERE player_uuid = ?";

    public abstract Connection getConnection() throws SQLException;

    protected String quoteLegacyIdentifier(@NotNull String identifier) {
        return identifier;
    }

    @Override
    public void setup() {
        try (Connection connection = getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(CREATE_TABLE);
            statement.execute(CREATE_PENDING_TABLE);
        } catch (SQLException exception) {
            throw new IllegalStateException("Failed to create the axcalendar_claims table", exception);
        }

        try (Connection connection = getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(CREATE_IP_INDEX);
        } catch (SQLException ignored) {
        }

        migrateLegacyTable();
    }

    private void migrateLegacyTable() {
        try (Connection connection = getConnection()) {
            try (Statement probe = connection.createStatement()) {
                probe.executeQuery(LEGACY_PROBE).close();
            } catch (SQLException missingLegacyTable) {
                return;
            }

            final String uuidColumn = "legacy." + quoteLegacyIdentifier("uuid");
            final String dayColumn = "legacy." + quoteLegacyIdentifier("day");
            final String period = CalendarUtils.getPeriod();
            try (PreparedStatement migrate = connection.prepareStatement("INSERT INTO axcalendar_claims (player_uuid, claim_period, claim_day, ip) SELECT "
                    + uuidColumn + ", ?, " + dayColumn + ", legacy." + quoteLegacyIdentifier("ipv4") + " FROM axcalendar_data legacy"
                    + " WHERE NOT EXISTS (SELECT 1 FROM axcalendar_claims claims WHERE claims.player_uuid = " + uuidColumn
                    + " AND claims.claim_period = ? AND claims.claim_day = " + dayColumn + ")")) {
                migrate.setString(1, period);
                migrate.setString(2, period);
                final int migrated = migrate.executeUpdate();
                AxCalendar.getInstance().getLogger().info("Migrated " + migrated + " legacy claims into the current calendar period");
            }
            try (Statement rename = connection.createStatement()) {
                rename.execute(LEGACY_RENAME);
            }
        } catch (SQLException exception) {
            AxCalendar.getInstance().getLogger().log(Level.SEVERE, "Failed to migrate the legacy axcalendar_data table", exception);
        }
    }

    @Override
    public boolean claim(@NotNull UUID uuid, @NotNull String period, int day, int ipKey) {
        try (Connection connection = getConnection(); PreparedStatement statement = connection.prepareStatement(CLAIM)) {
            statement.setString(1, uuid.toString());
            statement.setString(2, period);
            statement.setInt(3, day);
            statement.setInt(4, ipKey);
            if (statement.executeUpdate() != 1) return false;
            try (PreparedStatement pending = connection.prepareStatement(ADD_PENDING)) {
                pending.setString(1, uuid.toString());
                pending.setString(2, period);
                pending.setInt(3, day);
                pending.executeUpdate();
            } catch (SQLException exception) {
                AxCalendar.getInstance().getLogger().log(Level.WARNING, "Failed to mark a calendar reward as pending", exception);
            }
            return true;
        } catch (SQLException exception) {
            final String state = exception.getSQLState();
            if (state == null || !state.startsWith("23")) {
                AxCalendar.getInstance().getLogger().log(Level.SEVERE, "Failed to store a calendar claim", exception);
            }
            return false;
        }
    }

    @Override
    @Nullable
    public IntSet claimedDays(@NotNull UUID uuid, @NotNull String period) {
        try (Connection connection = getConnection(); PreparedStatement statement = connection.prepareStatement(CLAIMED_DAYS)) {
            statement.setString(1, uuid.toString());
            statement.setString(2, period);
            final IntSet days = new IntOpenHashSet();
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) days.add(resultSet.getInt(1));
            }
            return days;
        } catch (SQLException exception) {
            AxCalendar.getInstance().getLogger().log(Level.SEVERE, "Failed to load calendar claims", exception);
            return null;
        }
    }

    @Override
    public int countIps(@NotNull String period, int day, int ipKey) {
        try (Connection connection = getConnection(); PreparedStatement statement = connection.prepareStatement(COUNT_IP)) {
            statement.setString(1, period);
            statement.setInt(2, day);
            statement.setInt(3, ipKey);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getInt(1) : 0;
            }
        } catch (SQLException exception) {
            AxCalendar.getInstance().getLogger().log(Level.SEVERE, "Failed to count calendar claims per ip", exception);
            return -1;
        }
    }

    @Override
    public boolean reset(@NotNull UUID uuid) {
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(DELETE_USER);
             PreparedStatement pending = connection.prepareStatement(DELETE_USER_PENDING)) {
            statement.setString(1, uuid.toString());
            statement.executeUpdate();
            pending.setString(1, uuid.toString());
            pending.executeUpdate();
            return true;
        } catch (SQLException exception) {
            AxCalendar.getInstance().getLogger().log(Level.SEVERE, "Failed to reset calendar claims", exception);
            return false;
        }
    }

    @Override
    @NotNull
    public List<PendingReward> pendingRewards(@NotNull UUID uuid) {
        try (Connection connection = getConnection(); PreparedStatement statement = connection.prepareStatement(LIST_PENDING)) {
            statement.setString(1, uuid.toString());
            final List<PendingReward> rewards = new ArrayList<>();
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) rewards.add(new PendingReward(resultSet.getString(1), resultSet.getInt(2)));
            }
            return rewards;
        } catch (SQLException exception) {
            AxCalendar.getInstance().getLogger().log(Level.SEVERE, "Failed to load pending calendar rewards", exception);
            return List.of();
        }
    }

    @Override
    public void removePendingReward(@NotNull UUID uuid, @NotNull PendingReward reward) {
        try (Connection connection = getConnection(); PreparedStatement statement = connection.prepareStatement(REMOVE_PENDING)) {
            statement.setString(1, uuid.toString());
            statement.setString(2, reward.period());
            statement.setInt(3, reward.day());
            statement.executeUpdate();
        } catch (SQLException exception) {
            AxCalendar.getInstance().getLogger().log(Level.SEVERE, "Failed to clear a delivered calendar reward, it may be given again on next join", exception);
        }
    }
}
