package pers.neige.engine.client.network;

import lombok.NonNull;

public record GuiActionPayload(@NonNull String kind, @NonNull String guiId, @NonNull byte[] data) {}
