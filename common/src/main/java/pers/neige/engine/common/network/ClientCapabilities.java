package pers.neige.engine.common.network;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClientCapabilities {
    public static final int PROTOCOL = 1;
    public static final int KEYS = 1;
    public static final int SCENES = 2;
    public static final int REMAP = 4;
    public static final int ENTITY_MODEL = 8;
    public static final int ITEM_MODELS = 16;
    public static final int NAVIGATION = 32;
    public static final int CAMERA = 64;
    public static final int WORLD_MOTION = 128;
    public static final int EVENTS = 256;
    public static final int WORLD_MAP = 512;
    public static final int VOICE = 1024;
    public static final int ENVIRONMENT = 2048;
    public static final int SCREEN_EFFECTS = 4096;
    public static final int ANIMATION_LAYERS = 8192;
    public static final int BLOCK_REPLACEMENT = 16384;
    public static final int SKY_RENDER = 32768;
    public static final int VOICE_GROUPS = 65536;
    public static final int IMAGE_MAP = 131072;
    public static final int HEALTH_GUI = 262144;
    public static final int ITEM_COMPONENTS = 524288;
    public static final int CLIENT_NODES = 1048576;
    public static final int ITEM_RULES = 2097152;
    public static final int ENTITY_RULES = 4194304;
    public static final int ENTITY_PREDICATES = 8388608;
    public static final int ENTITY_MODELS_AUTO = 16777216;
    public static final int WEAPON_ANIMATIONS = 33554432;
    public static final int LOCATOR_TRAILS = 67108864;
    public static final int GUI_INPUTS = 134217728;
    public static final int KEY_SEQUENCES = 268435456;
    public static final int EVENT_UNLOAD = 536870912;
    public static final int VOICE_GROUP_UPDATES = 1073741824;
    public static final int SUPPORTED = KEYS | SCENES | REMAP | ENTITY_MODEL | ITEM_MODELS | NAVIGATION | CAMERA
        | WORLD_MOTION | EVENTS | WORLD_MAP | VOICE | ENVIRONMENT | SCREEN_EFFECTS | ANIMATION_LAYERS | BLOCK_REPLACEMENT
        | SKY_RENDER | VOICE_GROUPS | IMAGE_MAP | HEALTH_GUI | ITEM_COMPONENTS | CLIENT_NODES | ITEM_RULES | ENTITY_RULES
        | ENTITY_PREDICATES | ENTITY_MODELS_AUTO | WEAPON_ANIMATIONS | LOCATOR_TRAILS | GUI_INPUTS | KEY_SEQUENCES
        | EVENT_UNLOAD | VOICE_GROUP_UPDATES;

    /** First bit in the independent capabilities-extra word. Query with EffectManager.supportsExtra. */
    public static final int WORLD_GIF_FACING = 1;
    public static final int BLOCK_ANIMATION = 2;
    /** Requires ITEM_MODELS in the base word, plus BLOCK_REPLACEMENT for masking vanilla geometry. */
    public static final int CUSTOM_BLOCK_MODELS = 4;
    /** Mining a marked carrier is independent of its visual model and replacement mode. */
    public static final int CUSTOM_BLOCK_SPEED = 8;
    /** Style references require NAVIGATION in the base word. */
    public static final int NAVIGATION_STYLES = 16;
    /** Named costume layers and per-bone colors. Requires ITEM_MODELS. */
    public static final int COSTUME_LAYERS = 32;
    /** Opt-in emotes and remote flight snapshots. Requires ENTITY_MODEL. */
    public static final int PLAYER_CONTROLLERS = 64;
    /** Per-observer, revision-scoped one-shot weapon phases. Requires ENTITY_MODEL. */
    public static final int PLAYER_WEAPON_ACTIONS = 128;
    public static final int SUPPORTED_EXTRA = WORLD_GIF_FACING | BLOCK_ANIMATION | CUSTOM_BLOCK_MODELS | CUSTOM_BLOCK_SPEED
        | NAVIGATION_STYLES | COSTUME_LAYERS | PLAYER_CONTROLLERS | PLAYER_WEAPON_ACTIONS;

    /** All requested extension bits must be known and set. Zero and negative masks are invalid. */
    public static boolean supportsExtra(int available, int features) {
        return available > 0 && features > 0 && (available & SUPPORTED_EXTRA & features) == features;
    }
}
