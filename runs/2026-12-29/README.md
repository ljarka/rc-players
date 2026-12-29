# Conformance run — 2026-12-29

Results for the selected players against the AndroidX RemoteCompose conformance corpus. The corpus comes from an unmerged AOSP Gerrit change and is held on `vendor/androidx-rc-conformance`; it is deliberately not in the main line.

Measured at `a3aa89d52e082a9ebd1d0a9cd38c64d0c74f6679` on `main`.

## Lanes

| lane | core golds | pass rate | extended | raster disagreements | errored |
| --- | ---: | ---: | ---: | ---: | ---: |
| `cmp` | 314 / 353 | 89.0% | 7 / 8 | 175 | 1 |
| `native-appkit` | 316 / 353 | 89.5% | 7 / 8 | 239 | 0 |
| `gpui` | 328 / 353 | 92.9% | 7 / 8 | 251 | 0 |
| `typescript` | 352 / 353 | 99.7% | 8 / 8 | 174 | 0 |

## Cross-lane comparison

Scored above but not compared here: `native-appkit`, `gpui`.

Golds are matched by name. A reference can cover an older corpus or use different expectations. Check the underlying observations and documented divergences before attributing a failure to a player.

### Golds, against `typescript`

| outcome | golds | what it means |
| --- | ---: | --- |
| both pass | 321 | Both lanes passed their checks. |
| only `typescript` passes | **39** | Inspect the differences below. |
| only `cmp` passes | 0 | Check the reference observations. |
| both fail | 1 | The causes may differ. |
| no scored reference | 0 | 0 failed or errored, with 0 failed binding checks. |

**Results to investigate (38)**

- `animation_box_offset` — tree ×12, raster ×2
- `animation_measure_transition` — tree ×6, raster ×2
- `animation_state_3_states` — tree ×48, raster ×3
- `animation_state_row_to_column` — tree ×62, raster ×3
- `animation_state_transition` — tree ×14, raster ×3
- `canvas_draw_text_run_and_content` — ops:present ×1
- `conditional_skip_api_gate` — ops:present ×1, ops:absent ×1, ops:counts ×2
- `expr_integer_bitwise_ops` — int ×8
- `fitbox_child_visibility` — tree ×24, raster ×3
- `image_layout_sizing_options` — tree ×9, raster ×3
- `interaction_click_button` — raster ×3, tree ×2
- `interaction_click_toggle_visibility` — tree ×2
- `interaction_swipe_scroll_decay` — raster ×5, tree ×4
- `interaction_touch_down_up_press` — tree ×2
- `interactivity_hit_testing_bounds` — trace:handled ×2
- `interactivity_touch_down_up_cancel` — ops:present ×3
- `modifier_constraints_in` — tree ×9, raster ×3
- `modifier_marquee_ticker` — raster ×8, tree ×5
- `modifier_multi_click` — raster ×7, tree ×10
- `modifier_scroll` — tree ×2
- `particle_attractor_radial_field` — ops:present ×1
- `particle_boundary_bounce` — particles ×108, raster ×9
- `particle_compare_conditional_respawn` — ops:present ×1
- `particle_deterministic_seeding` — particles ×48, raster ×3
- `particle_drag_damping` — particles ×160, raster ×8
- `particle_gravity_fountain` — particles ×126, raster ×9
- `particle_lifetime_decay` — particles ×126, raster ×5
- `particle_linear_drift` — particles ×72, raster ×6
- `particle_radial_burst` — particles ×84, raster ×7
- `particle_restart_threshold` — particles ×56, raster ×9
- `state_layout_expandable_card` — tree ×14
- `state_layout_nested_boxes_control` — tree ×8
- `state_layout_row_to_column` — tree ×24
- `state_layout_shared_element_across_states` — tree ×10
- `state_layout_state_switch` — raster ×7, tree ×6
- `state_layout_switch_visibility` — tree ×10
- `text_on_circle_stream_alignment` — records:glyph_runs ×1, ops:present ×1, ops:total_glyphs ×1
- `wire_component_value_and_custom_layout` — ops:present ×3

**Missing or failed probes and steps (1)**

- `expr_rpn_comprehensive_float_operators` — ops:present ×1, float ×1

### Frames

Frames require matching reference images and tolerances at the same step.

| compared against | shared failures | unique to `cmp` | unmatched |
| --- | ---: | ---: | ---: |
| `typescript` | 140 | 35 | 0 |

35 frames are unique to `cmp` — see the results JSON.

## `cmp` by subsystem

| subsystem |  | passed | pass rate |
| --- | --- | ---: | ---: |
| layout | `██████████████████··` | 157 / 179 | 87.7% |
| particles | `····················` | 0 / 10 | 0.0% |
| canvas | `█████████████████···` | 10 / 12 | 83.3% |
| expressions | `██████████████████··` | 14 / 16 | 87.5% |
| interactivity | `█████████████████···` | 10 / 12 | 83.3% |
| conditionals | `██████████████████··` | 9 / 10 | 90.0% |
| wire | `██████████████████··` | 9 / 10 | 90.0% |
| animationspec | `████████████████████` | 11 / 11 | 100.0% |
| clock | `████████████████████` | 10 / 10 | 100.0% |
| colortheme | `████████████████████` | 10 / 10 | 100.0% |
| dataoperations | `████████████████████` | 10 / 10 | 100.0% |
| loom | `████████████████████` | 10 / 10 | 100.0% |
| matrixmath | `████████████████████` | 11 / 11 | 100.0% |
| pathoperations | `████████████████████` | 10 / 10 | 100.0% |
| scheduling | `████████████████████` | 10 / 10 | 100.0% |
| semantics | `████████████████████` | 10 / 10 | 100.0% |
| shaders | `████████████████████` | 10 / 10 | 100.0% |
| textoperations | `████████████████████` | 10 / 10 | 100.0% |

## `cmp` by probe

Counted as **diffs**, not checks: one `particles` check compares a whole emitter and can produce dozens. The last column is the runner admitting it has no seam for that channel — reported as a failure on purpose, so a player cannot score well by declining to look.

| probe | diffs | of which the lane cannot observe |
| --- | ---: | ---: |
| `particles` | 780 | — |
| `tree` | 337 | — |
| `raster` | 175 | — |
| `ops:present` | 12 | — |
| `int` | 8 | — |
| `ops:counts` | 2 | — |
| `trace:handled` | 2 | — |
| `float` | 1 | — |
| `ops:absent` | 1 | — |
| `ops:total_glyphs` | 1 | — |
| `records:glyph_runs` | 1 | — |

## Errors

Check the document, supported profile and runner before attributing a load or playback error.

- `expr_rpn_comprehensive_float_operators` — ee.schimke.composeai.rcplayer.protocol.RcWireException: Float expression too long at byte 42, opcode=81 (FloatExpression), field=expression.count

## Excluded as suspicious

Tagged by the corpus itself as disputed reference behaviour. Left out of the rate rather than counted as failures.

- `collapsible_column_scroll`
- `collapsible_row_scroll`
- `flow_max_lines`
