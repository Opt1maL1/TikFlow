package dev.tikflow;

import android.content.Context;

import java.util.Calendar;
import java.util.Locale;

/** A local account schedule. Sending always runs while TikTok is open. */
final class StreakSchedule {

    static final String KEY = "streak_send_minute";

    static int minute() {
        try {
            int v = AccountAppearance.prefs(TikFlow.context()).getInt(KEY, -1);
            return v >= 0 && v < 1440 ? v : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    static boolean due(long now, int minute) {
        if (minute < 0) return true;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) >= minute;
    }

    static long delay(long now, long cadence) {
        int minute = minute();
        if (minute < 0) return cadence;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, minute / 60);
        c.set(Calendar.MINUTE, minute % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long until = c.getTimeInMillis() - now;
        return until > 0 ? Math.max(1000L, Math.min(cadence, until)) : cadence;
    }

    static boolean sameDay(long a, long b) {
        if (b <= 0) return false;
        Calendar x = Calendar.getInstance();
        Calendar y = Calendar.getInstance();
        x.setTimeInMillis(a);
        y.setTimeInMillis(b);
        return x.get(Calendar.ERA) == y.get(Calendar.ERA)
                && x.get(Calendar.YEAR) == y.get(Calendar.YEAR)
                && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR);
    }

    static int parse(String value) {
        if (value == null || !value.matches("[0-9]{1,2}:[0-9]{2}")) return -2;
        String[] p = value.split(":");
        int h = Integer.parseInt(p[0]);
        int m = Integer.parseInt(p[1]);
        return h < 24 && m < 60 ? h * 60 + m : -2;
    }

    static String label() {
        int m = minute();
        return m < 0
                ? Local.of("При сером огоньке")
                : String.format(Locale.ROOT, "%02d:%02d", m / 60, m % 60);
    }

    static void choose(Context c, Runnable changed) {
        Skin skin = Skin.remembered(c);
        Panel p = Panel.with(c, skin, Local.of("Время автопродления"));
        p.text(Local.of("Отправка один раз в день после выбранного времени, пока открыт TikTok."));
        int m = minute();
        TimeWheel wheel = new TimeWheel(c, skin, m < 0 ? 1200 : m);
        p.view(wheel);
        p.primaryKeepOpen(Local.of("Сохранить"), () -> {
            set(wheel.minuteOfDay());
            Streaks.setEnabled(true);
            p.close();
            if (changed != null) changed.run();
        });
        p.quiet(Local.of("Без расписания"), () -> {
            set(-1);
            if (changed != null) changed.run();
        });
        p.quiet(Text.CLOSE, null);
        p.show();
    }

    static void set(int minute) {
        AccountAppearance.prefs(TikFlow.context()).edit().putInt(KEY, minute).apply();
        Context c = TikFlow.context();
        if (c != null) Streaks.onScheduleChanged(c);
    }
}
