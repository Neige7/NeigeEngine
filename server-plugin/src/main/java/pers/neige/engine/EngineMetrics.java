package pers.neige.engine;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import pers.neige.neigeitems.NeigeItems;
import pers.neige.neigeitems.utils.SchedulerUtils;

final class EngineMetrics {
    private static final int SERVICE_ID = 36170;
    private static final @NonNull String LIBRARY = "pers.neige.neigeitems.libs.bstats.";

    private EngineMetrics() {}

    static @Nullable AutoCloseable start(@NonNull JavaPlugin plugin) {
        try {
            // NeigeItems 的 Maven API 包不含运行时重定位的 bStats。
            val loader = NeigeItems.class.getClassLoader();
            if (SchedulerUtils.isFoliaServer()) return startFolia(plugin, loader);
            val type = loader.loadClass(LIBRARY + "bukkit.Metrics");
            val shutdown = type.getMethod("shutdown");
            val metrics = type.getConstructor(JavaPlugin.class, int.class).newInstance(plugin, SERVICE_ID);
            return () -> shutdown.invoke(metrics);
        } catch (ReflectiveOperationException | IOException | InvalidConfigurationException | RuntimeException | LinkageError error) {
            plugin.getLogger().warning("未能启动 NeigeEngine bStats 统计，已跳过：" + error.getClass().getSimpleName());
            return null;
        }
    }

    // bStats 3.0.2 的 Bukkit 入口固定调用 BukkitScheduler.runTask，Folia 需要全局区域调度器。
    private static @Nullable AutoCloseable startFolia(@NonNull JavaPlugin plugin, @NonNull ClassLoader loader)
        throws IOException, InvalidConfigurationException, ReflectiveOperationException {
        // 前置 NeigeItems 已初始化 Bukkit 版 bStats 共享配置。只读，不能替服主开启统计。
        val config = new YamlConfiguration();
        config.load(plugin.getDataFolder().toPath().resolveSibling("bStats/config.yml").toFile());
        val uuid = config.getString("serverUuid");
        if (!config.getBoolean("enabled", true) || uuid == null || uuid.isBlank()) return null;

        val base = loader.loadClass(LIBRARY + "MetricsBase");
        val shutdown = base.getMethod("shutdown");
        val builder = loader.loadClass(LIBRARY + "json.JsonObjectBuilder");
        val number = builder.getMethod("appendField", String.class, int.class);
        val text = builder.getMethod("appendField", String.class, String.class);
        val server = plugin.getServer();
        val logger = plugin.getLogger();
        Consumer<Object> platform = json -> {
            append(number, json, "playerAmount", server.getOnlinePlayers().size());
            append(number, json, "onlineMode", server.getOnlineMode() ? 1 : 0);
            append(text, json, "bukkitVersion", server.getVersion());
            append(text, json, "bukkitName", server.getName());
            append(text, json, "javaVersion", System.getProperty("java.version"));
            append(text, json, "osName", System.getProperty("os.name"));
            append(text, json, "osArch", System.getProperty("os.arch"));
            append(text, json, "osVersion", System.getProperty("os.version"));
            append(number, json, "coreCount", Runtime.getRuntime().availableProcessors());
        };
        Consumer<Object> service = json -> append(text, json, "pluginVersion", plugin.getPluginMeta().getVersion());
        Consumer<Runnable> schedule = task -> server.getGlobalRegionScheduler().execute(plugin, task);
        val metrics = base.getConstructor(String.class, String.class, int.class, boolean.class,
            Consumer.class, Consumer.class, Consumer.class, Supplier.class, BiConsumer.class, Consumer.class,
            boolean.class, boolean.class, boolean.class).newInstance(
                "bukkit", uuid, SERVICE_ID, true, platform, service, schedule, (Supplier<Boolean>) plugin::isEnabled,
                (BiConsumer<String, Throwable>) (message, cause) -> logger.log(Level.WARNING, message, cause),
                (Consumer<String>) logger::info, config.getBoolean("logFailedRequests"),
                config.getBoolean("logSentData"), config.getBoolean("logResponseStatusText"));
        return () -> shutdown.invoke(metrics);
    }

    private static void append(@NonNull Method method, @NonNull Object json, @NonNull String key, @NonNull Object value) {
        try {
            method.invoke(json, key, value);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("无法写入 bStats 字段 " + key, error);
        }
    }
}
