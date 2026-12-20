package pers.neige.engine.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.file.YamlConstructor;
import org.jetbrains.annotations.Nullable;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.DuplicateKeyException;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import pers.neige.engine.common.network.GifFacing;
import pers.neige.engine.common.network.NavigationStyle;

/** Ordered, whole-folder loads. Never publish a partial set of definitions. */
@RequiredArgsConstructor
public enum ConfigFolder {
    TEMPLATES("component-templates"), ITEMS("item-models"), KEYS("keys"), TOOLTIPS("tooltips"),
    EVENTS("events"), MAPS("maps"), WEAPONS("weapons"), REGIONS("regions"), VOICE_GROUPS("voice-groups"),
    HEALTH_BARS("health-bars"), CLIENT_NODES("client-nodes"), SCHEDULERS("schedulers"), CONDITIONS("item-conditions"),
    PAPI("papi"), SERVER_NODES("server-nodes"), ENTITY_CONDITIONS("entity-conditions"),
    ENTITY_MODELS("entity-models"), WEAPON_ANIMATIONS("weapon-animations"), CUSTOM_BLOCKS("custom-blocks"),
    NAVIGATIONS("navigations"), EFFECT_EXTENSIONS("effect-extensions"),
    CAMERAS("cameras", "camera"), MODELS("models", "model"), PARTICLES("particles", "particle"),
    SOUNDS("sounds", "sound"), SPRITES("sprites", "sprite"), TRAILS("trails", "trail"),
    SHOCKWAVES("shockwaves", "shockwave"), GIFS("gifs", "gif"),
    ENVIRONMENTS("environments", "environment"), SCREEN_EFFECTS("screen-effects", "screen");

    private final @NonNull String name;
    private final @Nullable String presetType;
    private static final @NonNull Map<String, List<String>> TOOLTIP_DEPENDENCIES = Map.of(
        "gems", List.of("diamond"), "rare-shard", List.of("rare-tag", "stone-custom"));

    ConfigFolder(@NonNull String name) {
        this(name, null);
    }

    public static void installGuiExamples(@NonNull Path root, @NonNull Consumer<String> save) {
        // Check before any GUI write. An existing file under any name may already use the input-form ID.
        if (Files.notExists(root.resolve("gui"), LinkOption.NOFOLLOW_LINKS)) save.accept("gui/input-form.yml");
        save.accept("gui/agent-test.yml");
        if (Files.notExists(root.resolve("component-templates")) && Files.notExists(root.resolve("component-templates.yml"))) {
            save.accept("gui/layout-test.yml");
        }
        save.accept("gui/overlay-test.yml");
        save.accept("gui/item-tooltip.yml");
    }

    public static void installAll(@NonNull Path root, @NonNull Logger logger) throws IOException {
        for (val folder : values()) folder.install(root, logger);
    }

    /** Only create examples for absent folders. Never merge a legacy file with a user's existing folder. */
    public void install(@NonNull Path root, @NonNull Logger logger) throws IOException {
        if (this == EFFECT_EXTENSIONS) return; // Only created by authors of third-party effect types.
        val directory = root.resolve(name);
        val old = root.resolve(name + ".yml");
        val hasLegacyFormat = switch (this) {
            case TEMPLATES, ITEMS, KEYS, TOOLTIPS -> true;
            default -> false;
        };
        if (Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) throw new IOException("需要配置目录 " + directory);
            if (hasLegacyFormat && Files.exists(old) && !Files.exists(directory.resolve("legacy.yml"))) {
                logger.warning("已存在 " + name + "/，仅加载目录内配置。旧文件 " + old + " 已保留，请核对是否需要合并。");
            }
            return;
        }
        if (this == TOOLTIPS && Files.notExists(old, LinkOption.NOFOLLOW_LINKS)
            && Files.isDirectory(root.resolve(CONDITIONS.name), LinkOption.NOFOLLOW_LINKS)) {
            val defined = CONDITIONS.load(root).getKeys(false);
            val missing = TOOLTIP_DEPENDENCIES.values().stream().flatMap(List::stream).filter(id -> !defined.contains(id)).sorted().toList();
            if (!missing.isEmpty()) {
                Files.createDirectory(directory);
                logger.warning("item-conditions/ 缺少默认提示所需的 " + String.join("、", missing)
                    + "。已创建空的 tooltips/，请按需添加提示。");
                return;
            }
        }
        if (this == HEALTH_BARS && Files.isDirectory(root.resolve(ENTITY_CONDITIONS.name), LinkOption.NOFOLLOW_LINKS)) {
            val defined = ENTITY_CONDITIONS.load(root).getKeys(false);
            val missing = java.util.stream.Stream.of("hostile-mob", "boss-types").filter(id -> !defined.contains(id)).toList();
            if (!missing.isEmpty()) {
                Files.createDirectory(directory);
                logger.warning("entity-conditions/ 缺少默认血条所需的 " + String.join("、", missing)
                    + "。已创建空的 health-bars/，请按需添加血条。");
                return;
            }
        }
        // An interrupted copy must never leave a half-written folder that suppresses the next migration.
        val staged = Files.createTempDirectory(root, "." + name + "-");
        val legacy = hasLegacyFormat && !Files.notExists(old, LinkOption.NOFOLLOW_LINKS);
        val target = staged.resolve(legacy ? "legacy.yml" : "example.yml");
        try {
            if (legacy) {
                if (!Files.isRegularFile(old, LinkOption.NOFOLLOW_LINKS)) throw new IOException("无法迁移 " + old);
                Files.copy(old, target);
            } else {
                try (val input = ConfigFolder.class.getResourceAsStream("/" + name + "/example.yml")) {
                    if (input == null) throw new IOException("缺少 " + name + "/example.yml");
                    Files.copy(input, target);
                }
            }
            Files.move(staged, directory);
            if (legacy) logger.info("已复制 " + name + ".yml 到 " + name + "/legacy.yml。保留旧文件，今后只加载目录。");
        } finally {
            Files.deleteIfExists(target);
            Files.deleteIfExists(staged);
        }
    }

    public static @NonNull ConfigurationSection loadPresets(@NonNull Path root) throws IOException {
        val result = new MemoryConfiguration();
        result.options().pathSeparator('\0');
        val sources = new HashMap<String, Path>();
        for (val folder : values()) {
            if (folder.presetType == null && folder != EFFECT_EXTENSIONS) continue;
            val path = root.resolve(folder.name);
            if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) continue;
            if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("需要配置目录 " + path);
            folder.readInto(path, result, sources, null);
        }
        return result;
    }

    public @NonNull ConfigurationSection load(@NonNull Path root) throws IOException {
        return loadDirectory(root.resolve(name));
    }

    public @NonNull ConfigurationSection loadDirectory(@NonNull Path directory) throws IOException {
        return loadDirectory(directory, new HashMap<>());
    }

    /** The source of an editable definition comes from this load, never a client-supplied path. */
    public @NonNull ConfigurationSection loadDirectory(@NonNull Path directory,
                                                        @NonNull Map<String, Path> sources) throws IOException {
        if (this == NAVIGATIONS && !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("需要导航配置目录 " + directory);
        }
        val result = new MemoryConfiguration();
        // These configuration IDs and component paths may contain literal dots.
        if (this == EFFECT_EXTENSIONS || presetType != null || this == KEYS || this == CONDITIONS || this == ITEMS
            || this == TOOLTIPS || this == WEAPONS || this == ENTITY_CONDITIONS
            || this == ENTITY_MODELS || this == WEAPON_ANIMATIONS || this == CUSTOM_BLOCKS || this == NAVIGATIONS) {
            result.options().pathSeparator('\0');
        }
        readInto(directory, result, sources, null);
        return result;
    }

    /** Keep old material keys separate from arbitrary rule IDs, including IDs with literal dots. */
    public static @NonNull ConfigurationSection tooltips(@NonNull Path root, @NonNull Set<String> legacy) throws IOException {
        val result = new MemoryConfiguration();
        result.options().pathSeparator('\0');
        TOOLTIPS.readInto(root.resolve(TOOLTIPS.name), result, new HashMap<>(), legacy);
        return result;
    }

    /** Only an untouched bundled file can safely lose an example whose dependency was removed. */
    public static @NonNull ConfigurationSection tooltips(@NonNull Path root, @NonNull Set<String> legacy,
                                                          @NonNull Set<String> conditions, @NonNull Logger logger) throws IOException {
        val result = tooltips(root, legacy);
        val missing = TOOLTIP_DEPENDENCIES.entrySet().stream()
            .filter(entry -> result.contains(entry.getKey()) && !conditions.containsAll(entry.getValue()))
            .map(Map.Entry::getKey).sorted().toList();
        val file = root.resolve("tooltips/example.yml");
        if (missing.isEmpty() || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return result;
        try (val bundled = ConfigFolder.class.getResourceAsStream("/tooltips/example.yml")) {
            if (bundled == null) return result;
            val expected = bundled.readAllBytes();
            if (Files.size(file) != expected.length || !Arrays.equals(expected, Files.readAllBytes(file))) return result;
        }
        for (val id : missing) result.set(id, null);
        logger.warning("tooltips/example.yml 缺少所引用的命名物品条件，已跳过内置提示 " + String.join("、", missing));
        return result;
    }

    private static @NonNull Yaml reader() {
        val options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        return new Yaml(new YamlConstructor(options));
    }

    /** Check post guards before Bukkit removes explicit YAML nulls. */
    public static @NonNull YamlConfiguration gui(@NonNull Path file) throws IOException {
        val source = Path.of("gui").resolve(file.getFileName());
        val values = read(reader(), file, source);
        checkPosts(source, values);
        val result = new YamlConfiguration();
        values.forEach((key, value) -> {
            if (value instanceof Map<?, ?> map) result.createSection(String.valueOf(key), map);
            else result.set(String.valueOf(key), value);
        });
        return result;
    }

    private void readInto(@NonNull Path directory, @NonNull MemoryConfiguration result,
                          @NonNull Map<String, Path> sources, @Nullable Set<String> legacy) throws IOException {
        val yaml = reader();
        val presets = this == EFFECT_EXTENSIONS || presetType != null;
        try (val files = Files.walk(directory)) {
            for (val file : files.filter(ConfigFolder::isYaml).sorted().toList()) {
                val source = directory.getFileName().resolve(directory.relativize(file));
                var values = read(yaml, file, source);
                val wrapped = this == TOOLTIPS && values.containsKey("mappings")
                    && !(values.get("mappings") instanceof Map<?, ?> definition && definition.containsKey("gui"));
                if (wrapped) {
                    if (values.size() != 1) throw new IOException(source + " 不能混写旧 mappings 与新提示规则");
                    if (values.get("mappings") == null) continue;
                    if (!(values.get("mappings") instanceof Map<?, ?> old)) throw new IOException(source + " 的 mappings 需要配置节");
                    values = old;
                }
                for (val entry : values.entrySet()) {
                    val rawId = String.valueOf(entry.getKey());
                    if (this == NAVIGATIONS && (!(entry.getKey() instanceof String) || !NavigationStyle.validId(rawId))) {
                        throw new IOException(source + " 中导航标识应为 1 至 128 个字符的字符串，不能含空白或控制符");
                    }
                    if (rawId.isBlank() || entry.getKey() == null && (presets || this == KEYS || this == CONDITIONS || this == ENTITY_CONDITIONS
                        || this == HEALTH_BARS || this == ENTITY_MODELS || this == WEAPON_ANIMATIONS || this == CUSTOM_BLOCKS)) {
                        throw new IOException(source + " 存在空标识");
                    }
                    if (this == CUSTOM_BLOCKS && rawId.indexOf('\0') >= 0) throw new IOException(source + " 中方块标识含控制符");
                    if (this == KEYS && rawId.indexOf('\0') >= 0) throw new IOException(source + " 中按键标识含控制符");
                    if (presets && rawId.indexOf('\0') >= 0) throw new IOException(source + " 中场景预设标识含控制符");
                    if (this == HEALTH_BARS && !rawId.matches("[a-zA-Z0-9_-]{1,64}")) {
                        throw new IOException(source + " 中血条标识不正确 " + rawId);
                    }
                    if ((this == PAPI && !rawId.matches("[a-z0-9-]+"))
                        || (this == SERVER_NODES && !rawId.matches("[a-z0-9_-]+"))) {
                        throw new IOException(source + " 中变量标识不正确 " + rawId);
                    }
                    val old = wrapped || this == TOOLTIPS && entry.getValue() instanceof String;
                    val id = old ? itemId(rawId) : rawId;
                    if (old && legacy != null) legacy.add(id);
                    val previous = sources.putIfAbsent(id, source);
                    if (previous != null) throw new IOException("重复配置标识 " + id + "，请核对 " + previous + " 和 " + source);
                    if (entry.getValue() instanceof Map<?, ?> map) {
                        if (this == NAVIGATIONS) {
                            for (val field : map.entrySet()) {
                                if (!(field.getKey() instanceof String key) || !NavigationStyle.validId(key)) {
                                    throw new IOException(source + " 中 " + id + " 的字段名无效");
                                }
                                if (!(field.getValue() instanceof Boolean || field.getValue() instanceof String)) {
                                    throw new IOException(source + " 中 " + id + " 的 " + key + " 需要布尔值或字符串");
                                }
                            }
                        }
                        // Check the raw value before Bukkit drops nulls or getBoolean falls back to true.
                        if ((this == KEYS || this == PAPI || this == SERVER_NODES || this == CLIENT_NODES)
                            && map.containsKey("enabled") && !(map.get("enabled") instanceof Boolean)) {
                            throw new IOException(source + " 中 " + id + " 的 enabled 应为布尔值");
                        }
                        val active = !Boolean.FALSE.equals(map.get("enabled"));
                        if (this == CONDITIONS || this == ENTITY_CONDITIONS) checkSelector(source, id, map, this == ENTITY_CONDITIONS);
                        if (active && (this == HEALTH_BARS || this == ENTITY_MODELS)) {
                            checkFields(source, id, map);
                            if (map.containsKey("entity-condition")) checkSelector(source, id, map.get("entity-condition"), true);
                            if (this == HEALTH_BARS && map.get("gui") instanceof Map<?, ?> gui) checkPosts(source, gui);
                        }
                        if (active && this == WEAPON_ANIMATIONS) checkFields(source, id, map);
                        if (active && this == CUSTOM_BLOCKS) {
                            checkFields(source, id, map);
                            for (val key : List.of("place", "break")) {
                                if (!(map.get(key) instanceof Map<?, ?> gate)) continue;
                                checkFields(source, id + "." + key, gate);
                                if (gate.containsKey("item-condition")) {
                                    checkSelector(source, id + "." + key + ".item-condition", gate.get("item-condition"), false);
                                }
                            }
                        }
                        if (this == GIFS) {
                            try {
                                GifFacing.parse(map);
                            } catch (IllegalArgumentException error) {
                                throw new IOException(source + " 中 " + id + " 的 " + error.getMessage(), error);
                            }
                        }
                        if (this == TRAILS
                            && map.containsKey("locator") && map.get("locator") == null) {
                            throw new IOException(source + " 中 " + id + " 的 locator 不能为空");
                        }
                        if (presets) {
                            result.set(id, preset(source, id, map));
                            continue;
                        }
                        if (this == KEYS) {
                            result.set(id, binding(source, id, map, active));
                            continue;
                        }
                        if (active && this == REGIONS) {
                            checkGuard(source, id, map, "enter-condition");
                            checkGuard(source, id, map, "leave-condition");
                            if (map.get("tasks") instanceof Map<?, ?> tasks) {
                                for (val task : tasks.entrySet()) {
                                    if (task.getValue() instanceof Map<?, ?> fields) {
                                        checkGuard(source, id + ".tasks." + task.getKey(), fields, "condition");
                                    }
                                }
                            }
                        }
                        // Bukkit drops null fields during createSection. Reject them before another rule can take over.
                        if (this == TOOLTIPS && !wrapped || active && (this == WEAPONS || this == ITEMS && !map.containsKey("material"))) {
                            for (val key : List.of("item-condition", "rule")) {
                                if (map.containsKey(key) && map.get(key) == null) {
                                    throw new IOException(source + " 中 " + id + " 的 " + key + " 不能为空");
                                }
                            }
                        }
                        if ((this == TOOLTIPS || active && (this == ITEMS || this == WEAPONS || this == WEAPON_ANIMATIONS))
                            && map.get("item-condition") instanceof Map<?, ?> inline) checkSelector(source, id, inline, false);
                        val section = result.createSection(id, map);
                        // Bukkit drops YAML nulls. Keep them as blanks for the active rule's own validation.
                        if (this == MAPS || this == WEAPONS || this == VOICE_GROUPS) {
                            if (map.containsKey("condition") && map.get("condition") == null) section.set("condition", "");
                            if (map.containsKey("permission") && map.get("permission") == null) section.set("permission", "");
                        }
                        // Registry IDs and NBT field names may contain literal dots that Bukkit treats as paths.
                        if (this == CONDITIONS && map.get("components") instanceof Map<?, ?> components) {
                            section.set("components", components);
                        } else if ((this == ITEMS || this == TOOLTIPS || this == WEAPONS || this == WEAPON_ANIMATIONS)
                            && map.get("item-condition") instanceof Map<?, ?> inline
                            && inline.get("components") instanceof Map<?, ?> components) {
                            section.getConfigurationSection("item-condition").set("components", components);
                        }
                    } else if (this == TOOLTIPS && entry.getValue() instanceof String gui && !gui.isBlank()) {
                        result.set(id, gui);
                    } else {
                        throw new IOException(source + " 中 " + id + " 的配置格式不正确");
                    }
                }
            }
        } catch (UncheckedIOException error) {
            throw error.getCause();
        }
    }

    private @NonNull ConfigurationSection preset(@NonNull Path source, @NonNull String id,
                                                  @NonNull Map<?, ?> map) throws IOException {
        if (this == EFFECT_EXTENSIONS) {
            if (!(map.get("type") instanceof String type) || type.isBlank()) {
                throw new IOException(source + " 中 " + id + " 缺少扩展 type");
            }
            for (val folder : values()) {
                if (type.equals(folder.presetType)) throw new IOException(source + " 中 " + id + " 应放在 " + folder.name + "/");
            }
        }
        if (presetType != null && map.containsKey("type") && !presetType.equals(map.get("type"))) {
            throw new IOException(source + " 中 " + id + " 的 type 应为 " + presetType);
        }
        // The public catalog uses literal IDs. Inside each preset, Bukkit paths still describe nested fields.
        val section = new MemoryConfiguration().createSection("preset", map);
        if (!Objects.equals(map.get("type"), section.get("type"))) {
            throw new IOException(source + " 中 " + id + " 的 type 被字段路径覆盖");
        }
        if (presetType != null) section.set("type", presetType);
        if ("environment".equals(section.get("type")) || "screen".equals(section.get("type"))) {
            for (val field : List.of("condition", "permission")) {
                if (!Objects.equals(map.get(field), section.get(field))) {
                    throw new IOException(source + " 中 " + id + " 的 " + field + " 被字段路径覆盖");
                }
                // Preserve an explicit YAML null so PlayerAccess can reject it.
                if (map.containsKey(field) && map.get(field) == null) section.set(field, "");
            }
        }
        return section;
    }

    private static @NonNull ConfigurationSection binding(@NonNull Path source, @NonNull String id,
                                                         @NonNull Map<?, ?> map, boolean active) throws IOException {
        if (active) {
            checkGuard(source, id, map, "condition");
            for (val field : List.of("key", "modifiers", "chord", "sequence", "sequence-ticks")) {
                if (map.containsKey(field) && map.get(field) == null) {
                    throw new IOException(source + " 中 " + id + " 的 " + field + " 不能为空");
                }
            }
        }
        // Bukkit shares the separator with the root. Only IDs are literal, actions.server.press remains a path.
        val entry = new MemoryConfiguration().createSection("binding", map);
        if (!Objects.equals(map.get("enabled"), entry.get("enabled"))) {
            throw new IOException(source + " 中 " + id + " 的 enabled 被字段路径覆盖");
        }
        return entry;
    }

    private static void checkFields(@NonNull Path source, @NonNull String id, @NonNull Map<?, ?> fields) throws IOException {
        for (val field : fields.entrySet()) {
            if (!(field.getKey() instanceof String name) || name.isBlank() || name.contains(".") || field.getValue() == null) {
                throw new IOException(source + " 中 " + id + " 的字段名无效或字段未填写");
            }
        }
    }

    private static void checkSelector(@NonNull Path source, @NonNull String id, @Nullable Object value, boolean entity)
        throws IOException {
        if (value == null) throw new IOException(source + " 中 " + id + " 的条件值未填写");
        if (value instanceof Map<?, ?> map) {
            if (entity) checkFields(source, id, map);
            val keys = new HashSet<String>();
            for (val field : map.entrySet()) {
                if (field.getKey() == null || field.getKey().toString().isBlank()) {
                    throw new IOException(source + " 中 " + id + " 的条件字段名为空");
                }
                if (!keys.add(field.getKey().toString())) throw new IOException(source + " 中 " + id + " 的条件字段重复");
                checkSelector(source, id, field.getValue(), entity);
            }
        } else if (value instanceof List<?> list) {
            for (val child : list) checkSelector(source, id, child, entity);
        }
    }

    private static void checkPosts(@NonNull Path source, @NonNull Map<?, ?> gui) throws IOException {
        val name = gui.get("post") instanceof Map<?, ?> ? "post" : "handlers";
        if (!(gui.get(name) instanceof Map<?, ?> handlers)) return;
        for (val entry : handlers.entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> handler) checkGuard(source, name + "." + entry.getKey(), handler, "condition");
        }
    }

    private static void checkGuard(@NonNull Path source, @NonNull String id, @NonNull Map<?, ?> node,
                                   @NonNull String key) throws IOException {
        if (node.containsKey(key) && (!(node.get(key) instanceof String script) || script.isBlank())) {
            throw new IOException(source + " 中 " + id + " 的 " + key + " 应为非空脚本字符串");
        }
    }

    private static @NonNull Map<?, ?> read(@NonNull Yaml yaml, @NonNull Path file, @NonNull Path source) throws IOException {
        try (val input = Files.newInputStream(file)) {
            Object raw = yaml.load(input);
            if (raw == null) return Map.of();
            if (raw instanceof Map<?, ?> values) return values;
            throw new IOException(source + " 需要 YAML 映射");
        } catch (MarkedYAMLException error) {
            val mark = error.getProblemMark();
            val line = mark == null ? "" : " 第 " + (mark.getLine() + 1) + " 行";
            throw new IOException(source + line + (error instanceof DuplicateKeyException ? " 存在重复键" : " 的 YAML 格式不正确"));
        } catch (RuntimeException error) {
            throw new IOException(source + " 无法解析配置");
        }
    }

    private static boolean isYaml(@NonNull Path path) {
        val file = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return (file.endsWith(".yml") || file.endsWith(".yaml")) && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS);
    }

    private static @NonNull String itemId(@NonNull String value) {
        val id = value.trim().toLowerCase(Locale.ROOT);
        return id.contains(":") || "*".equals(id) ? id : "minecraft:" + id;
    }
}
