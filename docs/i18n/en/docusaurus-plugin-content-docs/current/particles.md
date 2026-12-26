# Bedrock particles

A particle ring uses two data sources. Server `particles/` defines IDs and playback. Client resource pack JSON defines emission, motion and appearance. Supported Bedrock fields are listed below. Selected fields accept the arithmetic listed below. The client does not execute scripts.

![Ring emitter on Forge 1.20.1](../../../../images/forge-particles.png)

## Quick start

Save the example in `plugins/NeigeEngine/particles/particles.yml`. Both JSON files ship in the mod and use vanilla textures. Run `neigeengine reload` on the server and trigger via [key or GUI actions](effects.md#presets-and-playback).

```yaml
# Loop a ring of fire in front of the player.
fire-ring:
  # Ring curves and flipbook.
  particle: neigeengine:particles/embers.particle.json
  # Initial viewing distance in blocks.
  distance: 2.2
  # Display for up to ten seconds.
  duration-ticks: 200
# Emit drops from a box following the entity.
rain:
  # Drops keep world positions after emission.
  particle: neigeengine:particles/drizzle.particle.json
  # Emitter height above the entity's feet.
  offset-y: 2.1
  # Display for up to fifteen seconds.
  duration-ticks: 300
```

| Action on either side | Result |
| --- | --- |
| `play-effect: fire-ring` | Spawn the ring ahead. Replaying the ID restarts it |
| `play-effect-at: fire-ring 1 64 3` | Play at the given world position |
| `attach-effect: rain` | Attach to the player or append a loaded target UUID |
| `stop-effect: rain` | Immediately remove the emitter and live particles |

Model animation `particle_effects` events can specify `effect` and `locator`. Store files in `plugins/NeigeEngine/resources/assets/neigeengine/particles/` and reference `neigeengine:particles/name.particle.json`. Run `neigeengine resources reload` after edits. Keep preset selection, authorization and timing in NeigeItems or client actions, optionally with Nashorn. Particle assets execute no external scripts.

## Supported data

Use the original `minecraft:` fields under `particle_effect.components`. Units are seconds, blocks and degrees. See [fire ring](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/embers.particle.json) and [raindrops](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/drizzle.particle.json).

| Feature | Fields and limits |
| --- | --- |
| Emission | Choose `emitter_rate_instant.num_particles` or `emitter_rate_steady` with `spawn_rate` and `max_particles`. Steady emission allows 512 per second and starts after one interval |
| Cycle | `emitter_lifetime_once.active_time` or `emitter_lifetime_looping` with `active_time` and `sleep_time`, each up to 3600 seconds. Defaults to one active second, once. Minimum cycle 0.05 seconds. Steady counts round down per cycle to at least one. Existing particles move during sleep |
| Shape | Use `emitter_shape_point`, `emitter_shape_sphere`, `emitter_shape_disc` or `emitter_shape_box`. Options include `offset`, `direction` (vector, `inwards` or `outwards`) and `surface_only`. Spheres and discs take `radius`. Disc `plane_normal` takes x, y, z or a 3D vector. Boxes use `half_dimensions`. Radius, offset length and half-dimension vector length are capped at 128 |
| Space | `emitter_local_space.position` follows translation. `rotation` follows entity yaw or bone rotation. `velocity` inherits emitter velocity when a previous sample exists. Without this component ordinary particles use local space and colliding particles world space. Colliding particles sample direction only at birth and can follow translation afterwards |
| Motion | `particle_initial_speed` accepts a scalar or vector. `particle_initial_spin` uses `rotation` and `rotation_rate`. `particle_motion_dynamic` uses `linear_acceleration` and `linear_drag_coefficient`. Speed up to 80, acceleration magnitude up to 160, drag 0–100. `particle_lifetime_expression.max_lifetime` must be positive and at most 120 seconds |
| Collision | [Bounce](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/bounce.particle.json) and [expire on contact](../../../../../client-mod/src/main/resources/assets/neigeengine/particles/expire.particle.json) use `particle_motion_collision` with loaded block shapes only. Unknown chunks and entities are excluded. See [collision fields](effects.md#terrain-collision) |
| Appearance | `particle_appearance_billboard.size` gives half-width and half-height, each 0–16. `facing_camera_mode` defaults to `rotate_xyz`. `particle_appearance_tinting.color` accepts four RGBA channels from 0 to 1, hex colors or gradients. Sizes and channels take numbers, curve names or arithmetic expressions |
| Texture | Preset `texture` overrides `description.basic_render_parameters.texture`. Missing namespace defaults to `neigeengine`. Missing `.png` is appended. Use the whole image or set `texture_width`, `texture_height`, pixel `uv` and `uv_size` in billboard `uv` |
| Flipbook | `uv.flipbook` takes pixel pairs `base_UV`, `size_UV` and `step_UV`, `max_frame` (1–256 frames), `frames_per_second` (positive, up to 120) and `loop`. `stretch_to_lifetime` plays once over the lifetime. Out-of-bounds frames fail loading |

Define up to 16 `variable.name` curves in `particle_effect.curves` with 1–64 ASCII letters, digits or underscores in the name. Numeric `nodes` have magnitude at most 1024. `linear` takes 2–64 points, `catmull_rom` 4–64 with outer control points for tangents, and `bezier` exactly 4. `input` accepts `variable.particle_age`, `variable.emitter_age` or age divided by the corresponding `variable.particle_lifetime` or `variable.emitter_lifetime` in the supported fixed form. `horizontal_range` takes a positive number or matching lifetime and defaults to 1. Normalized input is clamped to 0–1. Arbitrary expressions, script events, other materials or orientations, manual emission and inter-particle collision are unsupported.

![Particles on NeoForge 26.3](../../../../images/particles.png)

## Performance and cleanup

Each JSON is limited to 128 KiB. Since 1.7.0 each PNG is limited to 1 MiB, 2048 pixels per side and 1,048,576 pixels in total. Each client allows 48 dynamic particle texture IDs and 2,097,152 pixels. Presets using the same path count once. Bad paths, missing textures or exceeded budgets fall back to the entire vanilla `glow` texture. Missing or invalid JSON prevents creation and records `neige-effects.error`. Refresh rereads assets and restarts emission at frame one, preserving attachment and expiry. Groups containing invalid particles stop.

Emitters keep the latest 256 particles or 64 with collision. Ordinary local particles derive positions from age. Collision uses 20 steps per second with interpolation, 512 steps per frame across all emitters and up to four catch-up steps per particle. Excess or unloaded-chunk crossings discard particles. Emitters beyond 128 blocks skip rendering and collision. Stop, expiry, entity loss, invisibility or disconnect release references. The final reference releases the texture. Entity spawn packets may arrive up to 20 ticks late.

## Numeric expressions and paths

This example in `components` moves each particle around its emitter once per second. Parametric motion excludes dynamic motion and collision.

```json
{
  "minecraft:particle_motion_parametric": {
    "relative_position": ["math.cos(360*v.particle_age)", 0, "math.sin(360*v.particle_age)"],
    "rotation": "90*v.particle_age"
  }
}
```

- `relative_position` is limited to ±128 per axis. Optional `direction` takes a vector and `rotation` takes degrees. Set `locator-block-units: true` in the particle preset to use blocks for motion at a locator while retaining the model scale. The default keeps model pixel units.
- Scalars accept arithmetic, parentheses and these `math.` functions — `sin`, `cos`, `abs`, `floor`, `min`, `max`, `pow`, `mod`, `clamp`, `lerp` and `random`. Trigonometric functions use degrees. Inputs are `v.particle_age`, `v.particle_lifetime`, `v.emitter_age` and `v.particle_random_1` through `v.particle_random_4`. The prefix `variable.` also works.
- Lifetime, initial velocity, initial spin, direction at emission and acceleration are computed per particle slot. Random values repeat when slots are reused. Size, color, paths and UV origins are sampled each frame. Each expression is limited to 512 characters, 96 terms and 16 levels of nesting. Assignments, statements and unlisted functions are rejected. Division by zero and non-finite final results return zero.
- Colors accept RGBA arrays, `#RRGGBB`, `#AARRGGBB` or objects with `interpolant` and `gradient`. Use up to 64 stops from 0 to 1. Active emitters sharing a texture path use one allocation. Reloads read the new resource.
- Supported facing modes include `rotate_xyz`, `rotate_y`, `lookat_xyz`, `lookat_y` and `lookat_direction`. The last aligns the horizontal texture axis with the velocity or custom direction projected onto the camera plane.

## Verification

Inspect `vertices`, `particle-frame`, `particle-width`, `particle-color`, `emitter-cycle`, `particle-dx`, `collisions`, `motion-steps` and `particle-fallback` under `neige-effects.world.<preset>`. Offsets and frame numbers describe the first drawn particle. Verify `particle-textures` and `particle-pixels` return to zero. Check point, sphere, bone locator and collision separately.

Observe ring vertices, emission cycles, drops relative to moving entities, terrain bounce and expiry on contact. Verify particle and texture counts after asset withdrawal and world exit. See [in-game examples](gallery.md).
