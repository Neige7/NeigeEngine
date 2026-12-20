package pers.neige.engine.schedule;

import java.io.IOException;
import java.text.ParseException;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Date;
import java.util.TimeZone;
import lombok.NonNull;
import lombok.val;
import org.apache.logging.log4j.core.util.CronExpression;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

/** All timestamps and intervals here are milliseconds. The global scheduler owns the cursor. */
record Schedule(long interval, long delay, long start, int repeat, @Nullable CronExpression cron) {
    static @NonNull Schedule parse(@NonNull ConfigurationSection node) throws IOException {
        val type = node.getString("type", "");
        if ("cron".equalsIgnoreCase(type)) {
            if (!node.isString("expression") || node.contains("time-zone") && !node.isString("time-zone")
                || node.contains("interval") || node.contains("delay") || node.contains("start-time") || node.contains("repeat")) {
                throw new IOException("cron 需要 expression，可选 time-zone，不能混用 timer 字段");
            }
            try {
                val cron = new CronExpression(node.getString("expression", ""));
                val zone = ZoneId.of(node.getString("time-zone", ZoneId.systemDefault().getId()));
                cron.setTimeZone(TimeZone.getTimeZone(zone));
                return new Schedule(0, 0, -1, -1, cron);
            } catch (DateTimeException | ParseException error) {
                throw new IOException("无效的 cron 表达式或时区", error);
            }
        }
        if (!"timer".equalsIgnoreCase(type) || node.contains("expression") || node.contains("time-zone")) {
            throw new IOException("请指定 timer 或 cron，不可混用字段");
        }
        if (node.contains("start-time") && node.contains("delay")) throw new IOException("start-time 与 delay 互斥");
        long interval = millis(node, "interval", 1000);
        long delay = millis(node, "delay", interval);
        long start = millis(node, "start-time", -1);
        int repeat = node.getInt("repeat", -1);
        if (interval == 0 || node.contains("repeat") && !node.isInt("repeat") || repeat == 0 || repeat < -1) {
            throw new IOException("interval 必须为正，repeat 必须为正整数或 -1");
        }
        return new Schedule(interval, delay, start, repeat, null);
    }

    private static long millis(@NonNull ConfigurationSection node, @NonNull String key, long fallback) throws IOException {
        if (!node.contains(key)) return fallback;
        if ((!node.isInt(key) && !node.isLong(key)) || node.getLong(key) < 0) {
            throw new IOException(key + " 必须为非负毫秒整数");
        }
        return node.getLong(key);
    }

    long next(long now, long executed) {
        if (cron != null) {
            val next = cron.getNextValidTimeAfter(new Date(now));
            return next == null ? Long.MAX_VALUE : next.getTime();
        }
        if (start < 0) {
            if (repeat > 0 && executed >= repeat) return Long.MAX_VALUE;
            long delta = executed == 0 ? delay : interval;
            return delta >= Long.MAX_VALUE - now ? Long.MAX_VALUE : now + delta;
        }
        if (now < start) return start;
        // An anchored timer consumes missed slots, without running a burst on startup or after lag.
        long slot = (now - start) / interval;
        if (repeat > 0 && slot >= repeat - 1L || slot >= (Long.MAX_VALUE - start) / interval) return Long.MAX_VALUE;
        return start + (slot + 1) * interval;
    }
}
