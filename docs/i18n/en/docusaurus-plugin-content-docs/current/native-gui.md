# Custom rendering for vanilla screens

Copy selected files from `gui/` in the plugin JAR to `plugins/NeigeEngine/gui/` and reload. Missing definitions leave vanilla behavior intact. Existing `interface-*-test.yml` files can continue as decorations.

![Custom 26.3 furnace with input, fuel, output and inventory](../../../../images/native-furnace.png)

## Configuration

In the [furnace example](../../../../../server-plugin/src/main/resources/gui/native-furnace.yml) retain the four slot regions under `components`. Adjust `x`, `y`, `width`, `height` and `fill`. Enable replacement only for intended screens.

```yaml
# Change this target only.
target:
  # Match a furnace.
  type: furnace
  # Take over drawing and slot input.
  replace: true
  # Highest priority wins.
  priority: 60
```

| File | Required regions and minimum size | Behavior |
| --- | --- | --- |
| [native-chat.yml](../../../../../server-plugin/src/main/resources/gui/native-chat.yml) | `native-chat-input` 32×10 | Reposition and resize vanilla input. Preserve history, typing, suggestions and focus after Help. |
| [native-furnace.yml](../../../../../server-plugin/src/main/resources/gui/native-furnace.yml) | `native-input`, `native-fuel`, `native-output` each 16×16 and `native-inventory` 144×64 | Map the three slots and divide inventory into nine columns and four rows, hotbar last. Forward clicks and drags to vanilla for server validation. |
| [native-death.yml](../../../../../server-plugin/src/main/resources/gui/native-death.yml) | `native-respawn`, `native-quit` each 16×12 | Dim during cooldown. Left clicks wait for native activation. Missing standard buttons restore vanilla. |
| [native-loading.yml](../../../../../server-plugin/src/main/resources/gui/native-loading.yml) | `native-progress` 1×1 | `<original-screen::progress>` gives 0–100. The game controls entry and completion. |
| [native-hotbar.yml](../../../../../server-plugin/src/main/resources/gui/native-hotbar.yml) | `native-hotbar` 144×16 and optional `native-offhand` 16×16 | Nine columns, actual counts, number keys and wheel selection. Spectators retain vanilla. |

Chat and hotbar center at the bottom. Other panels center on screen. Sizes use scaled GUI pixels. Keep required regions fully visible. Avoid overlaps among furnace slots and inventory or between death buttons. Use layout fields. Missing, small, oversized, clipped or transformed regions (including parent transforms) restore vanilla rendering and input for that frame. Fix scale or reload valid settings to resume. Removing chat configuration restores the original position and width.

![Replacement hotbar on 26.3](../../../../images/native-hotbar.png)

## Boundaries

- Native chat input, furnace slots and death buttons take precedence. Other buttons and checkboxes can use `actions.client`, including `client-set-variable`. Without an independent server GUI session, furnace transactions must use vanilla handling.
- Read integer `<original-screen::cook-percent>` and `<original-screen::fuel-percent>`. An open recipe book restores vanilla until closed. The sample has no book button. Keep decoration mode if needed. Replacing the hotbar layer omits its attack cooldown indicator.
- Mappings require a connected session. Startup and initial connection lack server definitions. Loading replacement targets `LevelLoadingScreen` and `ProgressScreen`. Pack downloads and disconnect screens retain their own flow.
- Dimension loading may last one frame or report 0 throughout. Set `native-progress` text to “Loading…” while keeping its ID and region. The game decides when to close.
- Older clients ignore new replacements. Keep a lower-priority read-only definition if needed. Remove the sample and reload to undo.

## Verification

Capture vanilla first, then compare decoration, replacement, removal and recovery.

| Target | Expected behavior |
| --- | --- |
| General | Explicit opt-in and valid controls required. Invalid layouts restore vanilla drawing and input. |
| Chat | Keep ChatScreen, input and focus. Verify custom clicks, position recovery, typing and Backspace without reading drafts or sending messages. |
| Furnace | Press and release at new positions. Check both ends for pickup, return, right-click split and merge. Release mappings on close. |
| Death | A sample DeathScreen on a live player follows the native button delay. Send no respawn or quit request. |
| Loading | Real progress and completion. Custom buttons cannot finish early. |
| Hotbar | Only the bar layer changes. Keep items, counts, selection and controls. Spectators retain vanilla. |

Check `native` and `native-hotbar` under `neige-interfaces` for `active`, `frames`, `fallback-frames` and `clicks`. Decoration frames should be zero during replacement. Isolated sample screens do not verify real respawn, exit, transfer or chat.

## Dimension and interaction checks

1. Travel between dimensions on the same backend. Verify automatic close, decoration release, hotbar restoration and fallback without a progress region.
2. Toggle chat replacement. Check focus, typing and Backspace without sending.
3. Right-click split in a furnace. Reopen and compare counts on both ends.

## Real death and respawn

Use an isolated loopback replica, empty database and disposable first-login player. Preserve existing characters, inventories and statistics.

1. Confirm server death and native `DeathScreen`. During the delay the custom click must leave the native button inactive and player object unchanged.
2. After activation submit one virtual click inside the drawn region. The vanilla client requests respawn. NeoForge replaces the player once. On the owning region check restored health, one additional death and release of screen and controls.
3. Repeat without the required respawn region. Vanilla fallback must allow respawn. Restore settings and exit.

### Version differences

Both loaders follow native state. Forge 1.20.1 `ReceivingLevelScreen` reports only start and finish without interpolating percentages. Verify death statistics, player replacement, inventory and menu session on actual respawn.
