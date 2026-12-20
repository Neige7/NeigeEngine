# NPC appearances and skill integrations

Server actions can change NPC appearance per viewer or ask a skill plugin to cast once as the current player. Both are optional. Citizens and MythicMobs are distributed separately. Other features work without them.

| Server Action | Required permission | Conditions |
| --- | --- | --- |
| `npc-model: citizens 42 set guardian` | `neigeengine.npc.citizens.42` | NPC 42 in the default registry has spawned. The viewer sees and tracks it. `guardian` is a valid model preset |
| `npc-model: citizens 42 restore` | `neigeengine.npc.citizens.42` | Restore the appearance set for this viewer by the current provider |
| `npc-model: mythicmobs <UUID> set guardian` | `neigeengine.npc.mythicmobs.<uuid>` | Identify a mob registered by the plugin by full UUID. Ordinary entities are excluded. Use `npc-model: mythicmobs <UUID> restore` to revert |
| `cast-skill: mythicmobs FlameStrike` | `neigeengine.skill.mythicmobs.flamestrike` | The plugin is enabled and its cast method returns true. Substitute a real skill on your server |

Add these to server key or GUI actions. Preserve skill name case. Permission nodes are lowercase. Provider IDs take 1–48 lowercase ASCII letters, digits, underscores or hyphens. NPC and skill IDs allow 1–64 ASCII letters of either case, digits, underscores or hyphens. Keep client-submitted text out of skill names, targets and presets. Enforce other cooldowns, quest checks and costs in server settings or the provider.

Calls require online players in ready sessions and a thread owning the player's region. NPCs must be live, in the same world and safely accessible on that thread. Appearance changes are viewer-specific and preserve server collision. Skill acceptance alone proves neither damage nor a hit. Denied permissions, invalid names or targets, missing providers, false results or callback exceptions stop the action list. Put success feedback immediately after the call.

## Custom integrations

When enabling a dependent plugin get `NeigeEnginePlugin#getIntegrations()`. Implement `resolveNpc` to return a Bukkit LivingEntity or null for the viewer and NPC ID. `cast` returns a synchronous boolean for the caster and skill name.

```java
var integrations = engine.getIntegrations();
if (integrations == null) return;
Runnable removeNpc = integrations.registerNpc(this, "quest", this::resolveNpc);
Runnable removeSkill = integrations.registerSkill(this, "quest", this::cast);
```

On the player's thread call `integrations.npcModel(player, "quest guide set guardian")` and `integrations.castSkill(player, "quest Echo")`. Both apply the same permissions and checks as actions. Duplicate providers of the same type and name fail. `citizens` and `mythicmobs` are reserved.

The returned Runnables unregister providers. Call `removeNpc.run()` or `removeSkill.run()` for early removal. Repeated calls are safe. Plugin disable removes its providers automatically. Model ownership tracks session, viewer, target and registration. Removal restores only models still owned by that registration. Tracking loss releases records. Old requests cannot change a new session after a server switch.

## Verify integrations

Confirm that the plugin supports the game and backend, including region scheduling on Folia. Install matching versions and restart before checking status.

- Verify NPC existence and viewer visibility before replacement. Restore should return vanilla rendering.
- Test denied, missing and successful skills. Handle missing providers, rejection and exceptions.
- Run unregister handles on disable. Verify subsequent requests no longer use withdrawn providers.
