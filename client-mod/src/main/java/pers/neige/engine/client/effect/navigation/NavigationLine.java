package pers.neige.engine.client.effect.navigation;

import com.google.gson.JsonArray;
import com.mojang.blaze3d.vertex.VertexConsumer;
import pers.neige.engine.client.effect.Vertices;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fc;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;

/** The debugQuads position/color shader ignores lighting but still tests world depth. */
final class NavigationLine {
    static final int COLOR = 0xFF20D6FF;
    private static final double HALF_WIDTH = 0.08;
    private static final double OFFSET = 0.025;

    record Section(double leftX, double leftZ, double rightX, double rightZ, double y) {}

    private final @NonNull List<Cell> path;
    final @NonNull List<Section> sections;

    static @NonNull NavigationLine of(@NonNull List<Cell> path, @Nullable NavigationLine previous) {
        // NavigationRoute only publishes immutable lists. Trimming or replanning replaces the list.
        return previous != null && previous.path == path ? previous : new NavigationLine(path);
    }

    private NavigationLine(@NonNull List<Cell> path) {
        this.path = path;
        if (path.size() < 2) {
            sections = List.of();
            return;
        }
        val strip = new ArrayList<Section>(path.size());
        for (int i = 0; i < path.size(); i++) {
            val from = path.get(Math.max(0, i - 1));
            val here = path.get(i);
            val to = path.get(Math.min(i + 1, path.size() - 1));
            if (from.y() != here.y()) {
                int dx = here.x() - from.x(), dz = here.z() - from.z();
                // Fold over the lip. Keep the vertical face just outside the higher block.
                double distance = 0.5 - (here.y() - from.y()) * OFFSET;
                double x = from.x() + 0.5 + dx * distance, z = from.z() + 0.5 + dz * distance;
                strip.add(section(x, from.y(), z, dx, dz));
                strip.add(section(x, here.y(), z, dx, dz));
            }
            // Four-way paths turn by 90 degrees. Sharing the diagonal at a corner joins both
            // strips at full width without coplanar overlap or a gap on the outside.
            strip.add(section(here.x() + 0.5, here.y(), here.z() + 0.5,
                Integer.signum(to.x() - from.x()), Integer.signum(to.z() - from.z())));
        }
        sections = List.copyOf(strip);
    }

    private static @NonNull Section section(double x, int y, double z, int dx, int dz) {
        double sx = -dz * HALF_WIDTH, sz = dx * HALF_WIDTH;
        return new Section(x + sx, z + sz, x - sx, z - sz, y + OFFSET);
    }

    int draw(@NonNull Vec3 camera, @NonNull Matrix4fc matrix, @NonNull VertexConsumer out) {
        int count = 0;
        for (int i = 1; i < sections.size(); i++) {
            val a = sections.get(i - 1);
            val b = sections.get(i);
            float ay = (float) (a.y - camera.y), by = (float) (b.y - camera.y);
            Vertices.color(out, matrix, (float) (a.leftX - camera.x), ay, (float) (a.leftZ - camera.z), COLOR);
            Vertices.color(out, matrix, (float) (b.leftX - camera.x), by, (float) (b.leftZ - camera.z), COLOR);
            Vertices.color(out, matrix, (float) (b.rightX - camera.x), by, (float) (b.rightZ - camera.z), COLOR);
            Vertices.color(out, matrix, (float) (a.rightX - camera.x), ay, (float) (a.rightZ - camera.z), COLOR);
            count += 4;
        }
        return count;
    }

    @NonNull JsonArray points() {
        val result = new JsonArray(sections.size());
        for (val section : sections) {
            val point = new JsonArray(3);
            point.add((section.leftX + section.rightX) * 0.5);
            point.add(section.y);
            point.add((section.leftZ + section.rightZ) * 0.5);
            result.add(point);
        }
        return result;
    }
}
