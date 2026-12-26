package pers.neige.engine.client.effect;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.network.GuiActionPayload;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ScenePlacement;
import pers.neige.engine.common.network.ClientCapabilities;

/** Only report after the requested pack has reached a terminal state on the client thread. */
final class ClientNegotiation {
    final @NonNull String revision;
    private final @NonNull String expected;
    @NonNull String status = "waiting";
    private long reportedPack = -1;
    private boolean reportedFailure;
    int resourceVersion;

    ClientNegotiation(@NonNull NbtCompound request) {
        revision = request.getString("revision", "");
        expected = request.getString("manifest", "");
        val resources = NeigeEngineMod.resources();
        if (!expected.equals(resources.getManifestFingerprint())) resources.resetManifest();
    }

    void tick() {
        if (!status.equals("waiting") && !status.equals("resource-error") && !status.equals("resource-outdated")) return;
        val resources = NeigeEngineMod.resources();
        val mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.overlay() != null || resources.isReloadInProgress()) return;
        val manual = expected.isEmpty();
        if (!manual && (!expected.equals(resources.getManifestFingerprint()) || resources.getPendingRequests() != 0)) return;
        boolean failed = !manual && !resources.getLastError().isEmpty();
        if (!manual && !failed && !resources.isApplied()) return;
        val pack = resources.getPackRevision();
        if (reportedPack == pack && reportedFailure == failed) return;
        resourceVersion = failed ? 0 : readVersion(mc);
        val version = ModList.get().getModContainerById(NeigeEngineMod.MOD_ID).orElseThrow().getModInfo().getVersion();
        val report = new NbtCompound().putBoolean(ScenePlacement.FEATURE, true).putString("revision", revision).putInt("protocol", ClientCapabilities.PROTOCOL)
            .putString("client-version", version.toString()).putInt("resource-version", resourceVersion)
            .putInt("capabilities", ClientCapabilities.SUPPORTED).putInt("capabilities-extra", ClientCapabilities.SUPPORTED_EXTRA)
            .putBoolean("failed", failed || resourceVersion < 0)
            .putString("manifest", manual ? "" : resources.getManifestFingerprint());
        if (NeigeEngineMod.queueResourceAction(new GuiActionPayload("client-report", "effects", NbtCodec.encode(report)))) {
            status = "reported";
            reportedPack = pack;
            reportedFailure = failed;
        }
    }

    private static int readVersion(@NonNull Minecraft mc) {
        try (val input = mc.getResourceManager().open(Identifier.parse("neigeengine:resource-version.txt"))) {
            val bytes = input.readNBytes(33);
            if (bytes.length > 32) return -1;
            val value = new String(bytes, StandardCharsets.US_ASCII).trim();
            return value.matches("[0-9]{1,10}") ? Integer.parseInt(value) : -1;
        } catch (IOException | NumberFormatException invalid) {
            return -1;
        }
    }
}
