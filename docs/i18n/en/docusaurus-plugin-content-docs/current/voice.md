# Proximity voice and optional channels

Both server and client need `VOICE` support. Voice defaults off on both sides. When enabled, nearby mode relays joined players in the same world within the configured distance. Owners can add channels gated by player state and permissions. Voice travels over the existing Minecraft connection. The server has access to audio and there is no end-to-end encryption. Grant access only on trusted servers. The engine saves no audio files.

## Server owners

Set the global switch in `plugins/NeigeEngine/config.yml` and run `neigeengine reload`. A missing section keeps voice off. Disabling disconnects active voice sessions. Higher values may increase forwarding bandwidth.

```yaml
# Proximity voice on one backend.
voice:
  # Allow opt-in, disabled by default.
  enabled: true
  # Audible radius from 1 to 128 blocks.
  nearby-distance: 32
  # Maximum recipients per speaker per frame, from 1 to 16.
  max-receivers: 8
```

## Optional channels

Add YAML files or subdirectories under `plugins/NeigeEngine/voice-groups/`. Top-level IDs must be unique across the directory, with 1–32 lowercase ASCII letters, digits, underscores or hyphens. `nearby` is reserved. Enable at most 32 optional channels. Each requires a [player condition](server-configuration.md#player-conditions). Legacy `permission` is also enforced. Both must pass when present.

```yaml
# Dungeon party on one backend, including across worlds.
raid:
  # Enable this channel. Defaults to enabled.
  enabled: true
  # Joining, receiving and sending require permission and level 10.
  condition: "perm('neigeengine.voice.raid') && player.getLevel() >= 10"
  # Total membership including the speaker, at least two.
  max-members: 4
```

Membership defaults to and cannot exceed global `max-receivers` plus one. Players who explicitly join the same channel on one backend can hear each other across worlds and distances. Channels are isolated from proximity voice. Run `neigeengine reload` after adding channels. Reload clears voice consent for everyone. The visible list refreshes every 20 player ticks for [permission and state changes](dynamic-access.md). Older clients need reconnect or reload to refresh.

The server checks the join condition on the player's owning thread and rechecks every tick while joined. Use `player` and `voiceGroupId`. For level alone use `condition: "player.getLevel() >= 10"`. Failed checks revoke membership, discard pending audio and tell the client to close devices. Full, removed or unauthorized channels reject requests without joining nearby mode automatically.

Without custom channels, use proximity voice. First directory creation supplies a [disabled example](../../../../../server-plugin/src/main/resources/voice-groups/example.yml). Existing directories are preserved. Clients supporting only original `VOICE` keep nearby mode.

## Players

26.3 uses SDL confirmation dialogs and 1.20.1 uses native system dialogs. Button text follows system language. Closing or accepting the default denies access. Confirm only prompts you initiated.

1. Nearby is selected in the world by default. Cycle available channels with Ctrl+Alt+H. Switching first exits voice and clears listening and microphone consent. Selection alone starts no device.
2. Press Ctrl+Alt+J, read the local listening prompt and check channel and range. No leaves devices closed. Yes opens only playback. Press Ctrl+Alt+J again to leave.
3. After join confirmation, press Ctrl+Alt+M to authorize the microphone separately. It opens only while holding V with game focus and no screen open. Releasing V, losing focus or opening a screen stops capture. Press Ctrl+Alt+M again to revoke microphone access and keep listening.
4. Reload, world or server change, disconnect or over five seconds without server confirmation ends voice. Consent is temporary. Choose again next time. Unavailable microphone or playback devices remain closed.

The module uses physical keyboard state and default-deny local dialogs. Chat, Action, JS and server voice packets cannot grant device access through the module. Existing Nashorn trust requirements still apply. Voice cannot isolate arbitrary JVM code. System default audio devices are used.

## Transport and limits

- Capability bit 1024. Backend and session scope reject stale versions, prior join IDs and duplicate packets. PCM is 16 kHz, 16-bit little-endian mono, 50 ms and 1600 bytes per frame. Continuous speech uses about 32 KB/s per speaker plus protocol overhead.
- Per player per second allow 24 audio packets and 8 ordinary controls. Leaving is unlimited. Keep the latest speaker frame per tick and mix up to four frames per receiver. Discard queued audio older than 200 ms and stale positions. Sample positions on each player's region thread and check range before forwarding and playback.
- Optional channels require bit 65536. Each recipient receives at most one mixed frame per tick. One continuous speaker in a full channel costs about `32 KB × receiver count` per second plus overhead. Excess audio drops. Channel changes retain rate windows.
- Channels use owner settings and NeigeItems conditions. There is no automatic scoreboard team synchronization, cross-server relay, gain, moderation or recording.

## Integration checks

Use synthetic audio in isolation first. Test two players near, far, in separate worlds and then on one channel. Check range and mute independently. Unauthorized joins should fail. After revocation or server changes require renewed selection and consent. Leaving must release devices and stop delivery.

## Manual device checks by players

Use two consenting players with headphones, no bystander speech and two ordinary clients without test mods. Check comfortable volume. Keep real-device checks manual.

1. Join a trusted test server and confirm devices are idle. Change channel, deny listening and verify they stay off.
2. Choose the same channel and allow listening independently. The first player denies microphone access and holds V. The second should hear nothing.
3. The first player explicitly authorizes the microphone and holds V to speak a test phrase. The second should hear only while held. Release V, open inventory and switch windows separately. Confirm the system microphone indicator clears.
4. Change channels and verify renewed listening and speaking prompts. The previous channel should hear no later phrases. Have the owner revoke test permission and verify exit. Both players disconnect and verify device release. Keep no recordings or test phrases.
