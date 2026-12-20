# Revoke and restore access while stationary

Region tasks and optional voice channels evaluate [NeigeItems conditions](server-configuration.md#player-conditions) using current player state even without movement or reconnection. Scripts compile on configuration load and run on the player's thread. Return booleans and avoid rewards or state changes inside checks.

## Region tasks

Add `condition` to each restricted task in [regions/](regions.md). `enter-condition` and `leave-condition` gate only their respective actions. For members-only greetings and training rewards, apply separate conditions to entry and reward tasks.

Insert this section in an existing region.

```yaml
# Per-player tasks while inside the region.
tasks:
  # Member training reward.
  reward:
    # Wait 20 player ticks after entry.
    initial-delay: 20
    # Recheck every 100 player ticks.
    period: 100
    # Require permission and no sneaking.
    condition: "perm('training.reward') && !player.isSneaking()"
    # Restore one health point on success.
    actions: "heal: 1"
```

This task runs at ticks 20, 120 and 220. If permission fails at 120 and returns at 150, the next run is 220. A failed one-shot waits until a new visit. A `scheduler` task resumes on the next global refresh. Membership stays unchanged and entry and exit actions do not repeat.

Conditions and actions share `player`, `regionId`, `regionWorld`, `regionAction` (`task`) and `regionTaskId`. Shared clocks add `schedulerId`. Omitting `condition` runs normally. Empty, mistyped or uncompilable conditions in enabled regions reject reload and preserve rules and timing. Runtime failure skips that occurrence only. Started actions follow their original rules.

## Optional voice channels

After enabling [voice](voice.md), both `condition` and legacy `permission` in `voice-groups/` must pass when supplied. Check each player independently on joining and every joined tick. Revocation removes membership, stops sending and receiving and closes voice devices. Players stay out of proximity voice until they join.

For newer clients the server rechecks visibility every 20 player ticks even before joining. Only changes send that player's eligible channel IDs. A still-valid selection keeps consent. If it disappears, selection returns to nearby with devices off. Restoring permission merely returns the channel to the list. Use Ctrl+Alt+H to select, Ctrl+Alt+J to confirm listening and authorize the microphone separately.

Static-group clients keep their initial list. Stale selections can still be denied by the server. Reconnect or reload to refresh. Nearby-only clients keep proximity mode.

## Check permission changes

- Keep the player stationary and revoke access. Check skipped tasks, channel list changes and device release. Restore access and repeat.
- Verify independent consent and synthetic audio frame by frame for two viewers in one channel. Check leaving, stale selection rejection and nearby mode.
- Automation uses loopback and simulated devices only. Players verify real playback, microphones and system prompts manually.
