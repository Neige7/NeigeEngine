# Mouse buttons, chords, sequences and remapping

Each top-level ID under `keys/` defines a binding. Enable selected [examples](../../../../../server-plugin/src/main/resources/keys/example.yml) and reload. Players use `/neigeengine keys open` for the editor or `/neigeengine keys` for the text list.

Dots are literal. `combat`, `combat.one`, `combat.two` and `combat.enabled` can coexist with individual categories, captions and defaults. IDs are unique across the tree. Nest fields like `actions.server.press` normally. Use the full enabled ID in combos, for example `key:combat.one:press`.

Omitted `enabled` means true. Disable with `enabled: false`. Quoted booleans such as `'false'` and `'true'`, empty values and numbers reject the batch. Correct the reported file and ID and reload. The last valid definitions remain active.

| Binding | Configuration | Trigger |
| --- | --- | --- |
| Keyboard or mouse | `key` such as `key.keyboard.k`, `key.mouse.left`, `key.mouse.right`, `key.mouse.middle` or `key.mouse.4` to `key.mouse.8` | Press and release once without consuming vanilla input |
| Chord | Add `chord: [key.keyboard.g, key.mouse.4]` to the main key | Hold all 1–8 unique prerequisites in any order before pressing the main key. Exclude the main key. Releasing any member ends it. |
| Double tap | `sequence: [key.keyboard.r, key.keyboard.r]` | Press, release and press again. Auto-repeat is ignored. |
| Timed sequence | `sequence: [key.keyboard.g, key.mouse.right, key.keyboard.t]` with optional `sequence-ticks: 12` | 2–16 presses within 1–1200 ticks from first to last, default 12. An extra press breaks the sequence and can start another. |

Use either `sequence` or `key` with optional `chord`. `modifiers: [control, shift]` applies to the main or final key. Choices include `shift`, `control`, `alt`, `super`. Prefer the longest completed sequence, then the largest chord, then a single key. Ties favor exact modifiers, then unmodified rules, then first loaded. Changing a timeout cannot distinguish duplicate bindings.

A match consumes the sequence. The last key still sends `press` and `release` with `threshold-ticks` distinguishing `short` and `long`. Single R fires immediately even if a second press can complete a double tap. A completed short sequence consumes its prefix. Avoid using it to start a longer one.

## Remap

Navigate categories with arrows and scroll. Click an editable entry and record a key, mouse button or sequence of the same length. Esc cancels recording, then closes. Reset restores the server default. Try `/neigeengine keys bind mouse-preview key.mouse.5`, `/neigeengine keys bind double-preview t t` or `/neigeengine keys reset double-preview`.

Set `category` and `display-name`. `remappable` defaults off. Players can change only the main key or sequence. All default combinations remain reserved. Fixed bindings, conflicts and save errors keep previous settings.

Local files use connection address and `client.key-profile`. Choose different profiles for independent backends behind one proxy. Full IDs isolate changes. Binding `combat.one` via `/neigeengine keys bind combat.one t` and resetting via `/neigeengine keys reset combat.one` leaves `combat.two` intact.

## Compatibility and cleanup

Opening a screen or losing focus releases held functions and clears chords and partial sequences. Remapping, reload, transfer and disconnect discard old input. The server receives only ID, session and press or release. It validates session, rules, `condition` and `cooldown-ticks`. Never use local input order as authorization.

Without `KEY_SEQUENCES` clients receive only keyboard and modifier rules. Mouse, chord and sequence IDs are also rejected server-side.
