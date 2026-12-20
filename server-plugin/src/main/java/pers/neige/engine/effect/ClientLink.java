package pers.neige.engine.effect;

import java.lang.module.ModuleDescriptor.Version;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtTag;
import pers.neige.engine.common.network.ClientCapabilities;

/** A client report describes presentation support only. It grants no gameplay permissions. */
public record ClientLink(@NonNull String status, @NonNull String clientVersion, int resourceVersion,
                         int capabilities) {
    // Listeners compare by identity to discard callbacks from earlier negotiations.
    static @NonNull ClientLink waiting() { return new ClientLink("waiting", "", 0, 0); }
    static @NonNull ClientLink timedOut() { return new ClientLink("no-response", "", 0, 0); }

    boolean isWaiting() { return status.equals("waiting"); }
    boolean isTimedOut() { return status.equals("no-response"); }

    public boolean ready() { return status.equals("ready"); }

    public boolean supports(int feature) {
        return (capabilities & feature) == feature;
    }

    int readExtra(@NonNull NbtCompound report) {
        val extra = report.get("capabilities-extra");
        if (!ready() || extra == null || extra.type() != NbtTag.Type.INT) return 0;
        val flags = extra.asInt(0);
        return flags > 0 ? flags & ClientCapabilities.SUPPORTED_EXTRA : 0;
    }

    boolean accepts(@NonNull String revision, @NonNull NbtCompound report) {
        return (isWaiting() || status.equals("resource-error") || status.equals("resource-outdated"))
            && revision.equals(report.getString("revision", ""));
    }

    static @NonNull Version version(@NonNull String text) {
        if (!text.matches("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}")) {
            throw new IllegalArgumentException("Invalid client version");
        }
        return Version.parse(text);
    }

    static @NonNull ClientLink check(@NonNull NbtCompound report, @NonNull String expected,
                                      @NonNull Version minimum, int resources) {
        val text = report.getString("client-version", "");
        val pack = report.getInt("resource-version", -1);
        val flags = report.getInt("capabilities", 0) & ClientCapabilities.SUPPORTED;
        final Version version;
        try {
            version = version(text);
        } catch (IllegalArgumentException error) {
            return new ClientLink("invalid-version", "", 0, 0);
        }
        String status;
        if (report.getInt("protocol", 0) != ClientCapabilities.PROTOCOL) status = "protocol-mismatch";
        else if (version.compareTo(minimum) < 0) status = "client-outdated";
        else if ((flags & (ClientCapabilities.KEYS | ClientCapabilities.SCENES))
            != (ClientCapabilities.KEYS | ClientCapabilities.SCENES)) status = "missing-features";
        else if (report.getBoolean("failed", false)) status = "resource-error";
        else if (!expected.equals(report.getString("manifest", ""))) status = "manifest-mismatch";
        else if (pack < resources) status = "resource-outdated";
        else status = "ready";
        return new ClientLink(status, text, pack, flags);
    }
}
