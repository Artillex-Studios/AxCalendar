package com.artillexstudios.axcalendar.gui;

import com.artillexstudios.axcalendar.AxCalendar;
import com.artillexstudios.axcalendar.gui.impl.CalendarGui;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

import static com.artillexstudios.axcalendar.AxCalendar.CONFIG;

public class GuiUpdater {
    private static ScheduledExecutorService service;

    public static synchronized void start() {
        stop();
        final int ticks = CONFIG.getInt("update-gui", 20);
        if (ticks <= 0) return;

        final long periodMillis = Math.max(50L, ticks * 50L);
        service = Executors.newSingleThreadScheduledExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "AxCalendar-GuiUpdater");
            thread.setDaemon(true);
            return thread;
        });
        service.scheduleWithFixedDelay(() -> {
            try {
                for (CalendarGui gui : CalendarGui.getOpenMenus()) {
                    gui.open();
                }
            } catch (RuntimeException exception) {
                AxCalendar.getInstance().getLogger().log(Level.WARNING, "Failed to refresh calendar menus", exception);
            }
        }, periodMillis, periodMillis, TimeUnit.MILLISECONDS);
    }

    public static synchronized void stop() {
        if (service == null) return;
        service.shutdownNow();
        service = null;
    }
}
