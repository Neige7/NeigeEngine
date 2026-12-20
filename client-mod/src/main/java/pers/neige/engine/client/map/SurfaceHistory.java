package pers.neige.engine.client.map;

import com.google.gson.JsonObject;
import java.util.concurrent.CompletableFuture;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** All atlas updates happen on the game thread. Only detached snapshots cross the I/O queue. */
final class SurfaceHistory {
    private @Nullable MapArchive archive;
    private @Nullable SurfaceAtlas atlas;
    private @Nullable CompletableFuture<MapArchive.Loaded> read;
    private @Nullable CompletableFuture<Boolean> write, purge;
    private @NonNull String status = "disabled";
    private int loaded;

    void configure(@Nullable MapArchive source, boolean allowed) {
        archive = allowed ? source : null;
        purge = source != null && !allowed ? source.purge() : null;
    }

    void start(int zoomLimit) {
        if (archive != null) {
            read = archive.load();
            status = "loading";
        } else if (zoomLimit > 1) {
            atlas = new SurfaceAtlas();
        }
    }

    boolean tick(int ticks) {
        if (read != null && read.isDone()) {
            val result = read.join();
            read = null;
            status = result.status();
            atlas = result.atlas();
            loaded = atlas.columns;
            return true;
        }
        if (ticks % 200 == 0 && (write == null || write.isDone())) save();
        return false;
    }

    private void save() {
        if (archive != null && atlas != null && (atlas.dirty || (write != null && !write.getNow(true)))) {
            write = archive.save(atlas);
            atlas.dirty = false;
        }
    }

    /** Retain a memory-only atlas with its world. Disk-backed maps reload on the next show. */
    boolean hide() {
        if (archive != null) stop();
        return atlas != null;
    }

    void stop() {
        save();
        atlas = null;
        read = null;
        write = null;
        loaded = 0;
        status = "disabled";
    }

    boolean record(int x, int z, int color) {
        return atlas != null && atlas.record(x, z, color);
    }

    int color(int x, int z) {
        return atlas == null ? 0 : atlas.color(x, z);
    }

    private static @NonNull String result(@Nullable CompletableFuture<Boolean> work) {
        if (work == null) return "idle";
        if (!work.isDone()) return "pending";
        return work.join() ? "ok" : "failed";
    }

    void state(@NonNull JsonObject result) {
        result.addProperty("cache-status", status);
        result.addProperty("cache-file", archive == null ? "" : archive.file().getFileName().toString());
        result.addProperty("cache-write", result(write));
        result.addProperty("cache-purge", result(purge));
        result.addProperty("loaded-columns", loaded);
        result.addProperty("history-columns", atlas == null ? 0 : atlas.columns);
    }
}
