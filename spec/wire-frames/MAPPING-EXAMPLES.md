Yes — **exactly like this.** The Orbit tracker is the Rosetta stone: it proves CUI 1.5.0 is an **immediate-mode C DSL** where every component is `cui_<snake_case>(ui, .option = value, ...) { children }`, state is a plain mutable C struct passed as `void *user`, and controls bind in one of three ways. The XML wireframes I wrote are a semantic layer; below is the mechanical lowering from each tag to the actual C symbols, plus the rules, the gaps you must verify in `cui.h`, and worked translations.

---

## 1. The three binding styles (how `bind` / `on` lower to C)

The Orbit sample uses all three:

| XML | CUI mechanism | Example from Orbit |
|---|---|---|
| `bind=":x"` (control owns the write) | Pass **pointer** to field | `cui_tabs(ui, "views", tabs, 3, &s->tab, ...)`; `cui_input(ui, "comment", s->comment, sizeof s->comment, ...)`; `cui_sheet(ui, "Orbit", &s->drawer, ...)`; `cui_command_palette(ui, &s->palette, cmds, 5)` |
| `on=":event"` (caller owns the write) | Control returns **bool**; you write state in `if` | `if (cui_nav_item(ui, ..., .selected = s->nav == i, ...)) { s->nav = i; }`; `if (cui_icon_button(ui, CUI_ICON_MENU, ...)) s->drawer = true;`; `if (cui_button(...)) ...` |
| `on-select`, hover, custom | **Canvas result struct** + per-widget state | `cui_canvas_result res = cui_canvas(ui, id, CUI_FILL, CUI_FILL, paint_row, &b, sizeof b); *hover = res.hovered; return res.clicked;` with `cui_make_id` + `cui_state` |

Everything else lowers by these rules:

- **`visible-when="pred"`** → `if (pred(s)) { ... }`
- **`disabled-when="pred"`** → `.disabled = pred(s)` if the control supports it (verify); otherwise `if (!pred(s) && cui_button(...)) { ... }`
- **`<state-case phase=":x">`** → `switch (s->phase) { case ...: ... }`
- **`<include ref="vm-toolbar"/>`** → `static void vm_toolbar(cui_ctx *ui, app_state *s)`
- **`<region>` / `<layout>`** → `cui_row` / `cui_column` / `cui_box` with `.dir = CUI_STACK`, `.gap`, `.pad`, `.width`, `.height`, `.align`, `.justify`, `.bg`
- **Loops** → `for (int i = 0; ...) { cui_push_id_int(ui, i); ... cui_pop_id(ui); }` (mandatory for stable IDs)
- **Derived selectors** → computed inline every frame: `float vw = cui_viewport_size(ui).x; s->panes = vw < 760 ? 1 : vw < 1200 ? 2 : 3;`
- **`key="Cmd/Ctrl+K"`** → `if (cui_shortcut(ui, CUI_MOD_PRIMARY, CUI_KEY_K)) s->palette = true;`
- **`bind` read-only** → `s->field` in an argument
- **Sizing** → `CUI_FILL`, `CUI_PX(n)`, `CUI_CORNERS(r)`
- **Tones/colors** → `CUI_TONE_*` for badges/toasts; `CUI_COLOR_*` constants outside paint callbacks; `cui_token_color(ui, CUI_TOKEN_*)` inside paint callbacks; `cui_alpha(c, a)`; `CUI_RGB(0x...)`

**Architectural consequence:** my earlier Clojure plan (`db.clj` atom + `events.clj` + Malli schemas) collapses into `app_state` + `frame(cui_ctx *, void *)` + inline handlers. If the app is C, the module tree is `src/ui/*.c` + `app_state.h`; if you're actually calling CUI from Jolt through FFI, note that `cui_app_run` invokes `frame` every tick from C — you cannot run Clojure per frame without heavy marshaling. The realistic split is: **UI in C**, jolt-microvm controlled as a child process, shared state in `app_state`/C structs. The test *names* and `harness.db` gates from before still apply; only the file extensions change.

---

## 2. Tag → CUI symbol mapping table

**Confirmed** = exact symbol seen in the Orbit sample. **Inferred** = catalog name → `cui_<snake>` by convention; confirm with `grep` before use. **Compose** = no single call; build from confirmed primitives.

### Layout & chrome

| Wireframe tag | CUI C symbol | Evidence | Notes |
|---|---|---|---|
| `layout`, `region` | `cui_row`, `cui_column`, `cui_box` | Confirmed | Block macros `{ ... }`; `.width .height .gap .pad .pad_x .pad_y .align .justify .bg .dir .radius` |
| `spacer` | `cui_spacer(ui)` | Confirmed | |
| `separator` | `cui_separator(ui)` | Confirmed | Horizontal shown; vertical option verify |
| `canvas`, `slot` | `cui_box` / `cui_scroll` + route switch | Confirmed | No router; `s->route` enum + `switch` in `frame` |
| `title-bar` | `cui_title_bar` (inferred) or `cui_row` | Compose | Sample has no custom title bar; compose with `cui_row` + `.bg` |
| `toolbar` | `cui_toolbar` (inferred) or `cui_row` | Compose | Sample has no toolbar; `cui_row` with `.pad_x`/`.gap` |
| `status-bar` | `cui_status_bar` (inferred) or `cui_row` | Compose | Same |
| `sidebar`, `sidebar-navigation` | `cui_column` + `cui_nav_item` + `cui_nav_section` | Confirmed | Exactly the sample's `sidebar()`: `cui_nav_item(ui, label, .icon=, .badge=, .selected=, .group=)` |
| `tabs`, `document-tabs` | `cui_tabs(ui, id, labels, n, &s->tab, .variant = CUI_TABS_PILL)` | Confirmed | Sample: `cui_tabs(ui, "views", tabs, 3, &s->tab, .variant = CUI_TABS_PILL)` |
| `breadcrumb` | `cui_breadcrumb(ui, crumbs, n)` | Confirmed | `static const char *crumbs[] = {"Engine","Issues"}` |
| `stepper` | `cui_stepper` | Inferred | Catalog "Breadcrumb, pagination and stepper". **Do not** fake it with `cui_tabs` pills — that's the exact regression from the screenshot |
| `keycap` | `cui_keycap` / `cui_kbd` | Inferred | Verify; compose `cui_box` + `cui_text` if absent |
| `list-tree` | `cui_list` / `cui_list_tree` (inferred) or `cui_scroll` + rows | Compose | Sample's issue list is `cui_scroll` + `issue_row`, not a table call |
| `table` | `cui_table` (inferred) or `cui_scroll` + row helper | Compose | Sample uses custom rows; use `cui_table` if header exists, else row helper |
| `accordion`, `accordion-section` | `cui_accordion` + `cui_accordion_section` | Inferred | |
| `property-inspector`, `prop` | `cui_property_inspector` (inferred) or `property()` helper | Compose | Sample's `property()` = `cui_text(ui, name, .width=CUI_PX(96), .color=CUI_COLOR_TEXT_SECONDARY)` inside `cui_row` |
| `reorderable-list` | `cui_reorderable_list` | Inferred | |
| `code-block` | `cui_code_block` | Inferred | |
| `hover-card` | `cui_hover_card` | Inferred | Or `cui_popover` on hover |
| `tooltip` | `.tooltip = "..."` option | Confirmed | `cui_icon_button(ui, CUI_ICON_BELL, .tooltip = ...)` |

### Text, icons, badges

| Wireframe tag | CUI C symbol | Evidence | Notes |
|---|---|---|---|
| `title`, `subtitle`, `label`, `helper-text`, `message`, `timestamp`, `excerpt` | `cui_text(ui, str, .font=, .size=, .color=, .width=, .nowrap=, .align=, .line_height=)`; `cui_label(ui, str)` | Confirmed | Fonts: `CUI_FONT_MEDIUM`, `CUI_FONT_MONO`, `CUI_FONT_DISPLAY`; align `CUI_TEXT_RIGHT` |
| `icon` | `cui_icon(ui, CUI_ICON_*, size, color)` | Confirmed | |
| `badge` | `cui_badge(ui, text, .tone = CUI_TONE_*)` | Confirmed | Tones: `DANGER NEUTRAL VIOLET TEAL INFO ROSE WARNING ACCENT SUCCESS` |
| `status-tag` | `cui_status_tag` | Inferred | Catalog "Status tag"; compose `cui_badge` with mapped tone if missing |
| `status-dot` | `cui_box` with `.radius` + `.bg` (like `team_dot`) or `cui_canvas` | Compose | Sample `team_dot` is 16×16, radius 5 |
| `avatar` | `cui_avatar(ui, name, .size=, .status=)`; `cui_avatar_group(ui, names, n, max, size)` | Confirmed | |
| `metric` | `cui_card` + `cui_row` + `cui_text` + `cui_progress` | Compose | Sample's "Cycle 24" card is exactly this |
| `card` | `cui_card(ui, .pad=, .gap=, .muted=) { ... }` | Confirmed | |
| `progress` | `cui_progress(ui, 0.64f, .height = 6)` | Confirmed | |
| `status-spinner` | `cui_spinner` / `cui_status_spinner` | Inferred | |
| `skeleton-group` | `cui_skeleton_group` | Inferred | |
| `empty-state` | `cui_empty_state` | Inferred | Compose `cui_box`/`cui_column` + `cui_icon` + `cui_text` + `cui_button` if absent |
| `alert` | `cui_alert` | Inferred | |
| `banner` | `cui_banner` | Inferred | |
| `problems-panel` | `cui_problems_panel` | Inferred | |
| `veil` | `cui_veil` | Inferred | Catalog "VeilNew" |

### Buttons & menus

| Wireframe tag | CUI C symbol | Evidence | Notes |
|---|---|---|---|
| `button` | `cui_button(ui, label, .icon=, .size = CUI_SIZE_SM, .variant = CUI_BUTTON_PRIMARY \| CUI_BUTTON_GHOST)` | Confirmed | Returns bool |
| `icon-button` | `cui_icon_button(ui, CUI_ICON_*, .size = CUI_SIZE_SM, .tooltip = "...", .variant = ...)` | Confirmed | Returns bool |
| `confirm-button` | `cui_confirm_button` | Inferred | Or `cui_button` + `cui_confirm_popover` |
| `split-button` | `cui_split_button` | Inferred | Compose `cui_button` + `cui_menu` if absent |
| `button-group` | `cui_button_group` | Inferred | Or `cui_row` |
| `toggle-group` | `cui_toggle_group` | Inferred | Catalog "Toggle group" |
| `segmented-control` | `cui_segmented_control` | Inferred | Catalog "Segmented control" — distinct from `cui_tabs` pill variant |
| `dropdown`, `menu`, `context-menu` | `cui_menu(ui, label, .icon=, .icon_only=, .variant=, .placement = CUI_PLACE_BOTTOM_END) { ... }`; `cui_menu_item(ui, label, .icon=, .shortcut=, .danger=)`; `cui_menu_separator(ui)` | Confirmed | Sample's More menu. Right-click context menu variant verify |
| `copy-button` | `cui_copy_button(ui, id, text)` | Confirmed | |

### Inputs

| Wireframe tag | CUI C symbol | Evidence | Notes |
|---|---|---|---|
| `text-field`, `search-input` | `cui_input(ui, id, buf, sizeof buf, .placeholder=, .width=)` | Confirmed | Sample: `cui_input(ui, "comment", s->comment, sizeof s->comment, .placeholder = "Leave a comment", .width = CUI_FILL)` |
| `number-field` | `cui_number_field` | Inferred | |
| `scrub-field` | `cui_scrub_field` | Inferred | |
| `slider` | `cui_slider` | Inferred | |
| `switch` | `cui_switch` | Inferred | |
| `checkbox` | `cui_checkbox` | Inferred | |
| `radio-cards`, `option` | `cui_radio_cards` | Inferred | |
| `select` | `cui_select` | Inferred | |
| `combobox` | `cui_combobox` | Inferred | |
| `dropzone` | `cui_dropzone` | Inferred | |
| `file-picker` | `cui_file_picker` | Inferred | |
| `shortcut-recorder` | `cui_shortcut_recorder` | Inferred | |

### Overlays & feedback

| Wireframe tag | CUI C symbol | Evidence | Notes |
|---|---|---|---|
| `sheet` | `cui_sheet(ui, title, &s->open, .side = CUI_SIDE_LEFT, .size = 280) { ... }` | Confirmed | Sample uses for drawer + detail sheet |
| `dialog` | `cui_dialog` | Inferred | Or `cui_sheet` centered |
| `popover`, `confirm-popover` | `cui_confirm_popover` / `cui_popover` | Inferred | |
| `command-palette` | `cui_command_palette(ui, &s->palette, cmds, n)` → int index | Confirmed | `static const cui_command cmds[] = { { title, icon, category, shortcut }, ... }` |
| `toast` | `cui_toast(ui, msg, .tone = CUI_TONE_SUCCESS)` | Confirmed | |
| `undo-toast` | `cui_undo_toast` or `cui_toast` with action fields | Inferred | Sample toast only shows `.tone`; verify action option |
| `hint-strip` | `cui_row` + `cui_keycap` + `cui_text` | Compose | |

### Data display & custom

| Wireframe tag | CUI C symbol | Evidence | Notes |
|---|---|---|---|
| `log-console` | `cui_log_console` | Inferred | |
| `terminal` | `cui_terminal` | Inferred | |
| `timeline-item` | `cui_timeline_item(ui, text, .time=, .icon=, .tone=, .description=, .last=true)` | Confirmed | Sample activity feed |
| `tree-table`, `path-bar` | `cui_tree_table`, `cui_path_bar` | Inferred | |
| `data-grid-toolbar`, `filter-bar` | `cui_data_grid` + `cui_filter_bar` or `cui_row` | Compose | |
| `row` selection/hover | `row_background` pattern: `cui_make_id` + `cui_state` + `cui_canvas` | Confirmed | Sample `row_background()` |
| `status-dot`, custom glyphs | `cui_canvas(ui, id, CUI_PX(w), CUI_PX(h), paint_fn, &data, sizeof data)` + `cui_draw_arc/circle/rect/polygon/icon` + `cui_token_color` | Confirmed | Sample `status_icon`, `priority_icon` |
| `framebuffer-surface`, `viewport-frame` | `cui_canvas(ui, "scanout", CUI_FILL, CUI_FILL, paint_scanout, &fb, sizeof fb)` | **Partially confirmed** | See gaps below — texture draw + raw input API must be verified |
| loop IDs | `cui_push_id_int(ui, i)` / `cui_pop_id(ui)` | Confirmed | Required for per-row canvases |
| shortcuts | `cui_shortcut(ui, CUI_MOD_PRIMARY, CUI_KEY_K)` | Confirmed | |
| responsive | `cui_viewport_size(ui).x` + `s->panes` | Confirmed | Same breakpoint pattern as Orbit |

---

## 3. Gaps to verify in `cui.h` before writing the display tab

The Orbit sample confirms everything except the **one component that matters most** — the framebuffer and input capture. Check these first:

1. **Texture/image draw in canvas.** Orbit's `paint_status` uses only `cui_draw_arc/circle/rect/polygon/icon`. There is no image blit shown. Search `cui.h` for `cui_draw_image`, `cui_draw_texture`, `cui_texture_upload`, `cui_image`. The catalog has "Image", so a draw-image primitive likely exists.
2. **Raw pointer/keyboard events.** `cui_canvas_result` in the sample only exposes `{ hovered, clicked }`. For the VM you need pointer position, button down/up, scroll, key down/up with scancodes, and focus/capture. Search for `cui_canvas_ex`, `cui_input_event`, `cui_pointer`, `cui_capture`, `cui_key_event`, or a global `cui_event`/`cui_input_state(ui)`. **This is the gate for `integration-pointer-event-reaches-backend` and `integration-key-event-reaches-backend`.**
3. **`.disabled` option.** Not shown in the sample. Check whether buttons/controls take `.disabled = bool`; if not, guard the click result and dim manually.
4. **Undo toast with action.** `cui_toast` only shows `.tone`; verify `.action`, `.action_label`, `.on_action`, or use `cui_undo_toast`.
5. **Right-click context menu.** `cui_menu` is button-anchored; verify `cui_context_menu` or a `cui_menu` trigger variant.
6. **Modal dialog vs sheet.** `cui_sheet` is confirmed for side sheets; verify `cui_dialog` / `cui_modal` for centered modals.
7. **`cui_stepper`, `cui_segmented_control`, `cui_radio_cards`, `cui_combobox`, `cui_table`, `cui_empty_state`, `cui_confirm_popover`, `cui_status_tag`, `cui_skeleton_group`, `cui_alert`** — all inferred; grep each name.

Suggested one-shot audit:

```bash
grep -oE '\bcui_[a-z0-9_]+' /usr/include/cui/cui.h | sort -u > /tmp/cui_symbols.txt
# then compare against the "Inferred" column of the mapping table;
# any missing symbol becomes a "compose from confirmed primitives" task in harness.db
```

Add a gate: `every-wireframe-tag-has-cui-symbol` — every tag used in `docs/wireframes/*.xml` resolves to a confirmed symbol or a documented composition recipe.

---

## 4. Worked translations

### 4a. `vm-toolbar` fragment → C

```c
static void vm_toolbar(cui_ctx *ui, app_state *s) {
    vm_view *v = &s->active_vm;
    if (!v->present) return;

    /* Power group: phase-driven primary + menu (Split button) */
    switch (v->phase) {
    case VM_STOPPED:
        if (cui_button(ui, "Start", .icon = CUI_ICON_PLAY,
                       .variant = CUI_BUTTON_PRIMARY, .size = CUI_SIZE_SM))
            vm_start(s);
        break;
    case VM_BOOTING:
        if (cui_button(ui, "Cancel boot", .icon = CUI_ICON_X, .size = CUI_SIZE_SM))
            vm_stop(s);
        break;
    case VM_RUNNING:
        if (cui_button(ui, "Stop", .icon = CUI_ICON_SQUARE,
                       .variant = CUI_BUTTON_PRIMARY, .size = CUI_SIZE_SM))
            vm_stop(s);
        break;
    case VM_PAUSED:
        if (cui_button(ui, "Resume", .icon = CUI_ICON_PLAY,
                       .variant = CUI_BUTTON_PRIMARY, .size = CUI_SIZE_SM))
            vm_resume(s);
        break;
    case VM_ERROR:
        if (cui_button(ui, "Retry start", .icon = CUI_ICON_REFRESH,
                       .variant = CUI_BUTTON_PRIMARY, .size = CUI_SIZE_SM))
            vm_start(s);
        break;
    }

    /* More power actions */
    cui_menu(ui, "Power", .icon = CUI_ICON_CHEVRON_DOWN, .icon_only = true,
             .variant = CUI_BUTTON_GHOST, .placement = CUI_PLACE_BOTTOM_END) {
        if (v->phase == VM_RUNNING && cui_menu_item(ui, "Reboot", .icon = CUI_ICON_REFRESH))
            vm_reboot(s);
        if (v->phase == VM_RUNNING && cui_menu_item(ui, "Force power off", .icon = CUI_ICON_POWER, .danger = true))
            s->force_off_confirm = true;
        if (cui_menu_item(ui, "Start headless", .icon = CUI_ICON_ZAP))
            vm_start_headless(s);
    }

    if (v->phase == VM_RUNNING) {
        if (cui_icon_button(ui, CUI_ICON_PAUSE, .tooltip = "Pause", .size = CUI_SIZE_SM))
            vm_pause(s);
        if (cui_icon_button(ui, CUI_ICON_REFRESH_CW, .tooltip = "Reboot", .size = CUI_SIZE_SM))
            vm_reboot(s);
    }

    cui_separator(ui);

    /* View mode: Toggle group / Segmented control (verify exact symbol) */
    static const char *modes[] = { "GUI", "Terminal", "Headless" };
    cui_toggle_group(ui, "view-mode", modes, 3, &v->view_mode);

    cui_separator(ui);

    /* One-shot actions: return-bool controls */
    if (cui_icon_button(ui, CUI_ICON_CAMERA, .tooltip = "Take snapshot",
                        .size = CUI_SIZE_SM))
        vm_snapshot(s);
    if (v->display_ready &&
        cui_icon_button(ui, CUI_ICON_MAXIMIZE, .tooltip = "Fullscreen (Cmd/Ctrl+F)",
                        .size = CUI_SIZE_SM))
        display_enter_fullscreen(s);
    if (v->input_captured &&
        cui_icon_button(ui, CUI_ICON_MOUSE_POINTER_OFF, .tooltip = "Release input (Ctrl+Alt)",
                        .size = CUI_SIZE_SM))
        input_release(s);
    if (cui_icon_button(ui, CUI_ICON_USB, .tooltip = "USB devices", .size = CUI_SIZE_SM))
        v->tab = TAB_DEVICES;
    if (cui_icon_button(ui, CUI_ICON_SLIDERS, .tooltip = "Inspector", .size = CUI_SIZE_SM))
        v->tab = TAB_INSPECTOR;

    cui_menu(ui, "More", .icon = CUI_ICON_ELLIPSIS, .icon_only = true,
             .variant = CUI_BUTTON_GHOST, .placement = CUI_PLACE_BOTTOM_END) {
        if (cui_menu_item(ui, "Clone VM", .icon = CUI_ICON_COPY)) vm_clone(s);
        if (cui_menu_item(ui, "Show in file manager", .icon = CUI_ICON_FOLDER)) vm_reveal(s);
        cui_menu_separator(ui);
        if (cui_menu_item(ui, "Delete VM", .icon = CUI_ICON_TRASH_2, .danger = true))
            s->delete_confirm = true;
    }
}
```

### 4b. `vm-detail-display` → C (the four-phase state machine)

```c
typedef struct { framebuffer *fb; } scanout_paint;
static void paint_scanout(cui_ctx *ui, cui_rect r, void *user) {
    scanout_paint *p = user;
    /* Verify image/texture draw API in cui.h — e.g. cui_draw_texture / cui_draw_image */
    cui_draw_texture(ui, p->fb->pixels, p->fb->w, p->fb->h, r);
}

static void vm_display_tab(cui_ctx *ui, app_state *s) {
    vm_view *v = &s->active_vm;
    cui_column(ui, .width = CUI_FILL, .height = CUI_FILL, .gap = 0) {
        /* viewport-frame: fill container; every phase renders a non-empty child */
        cui_box(ui, .dir = CUI_STACK, .width = CUI_FILL, .height = CUI_FILL,
                .bg = CUI_COLOR_BACKGROUND) {
            switch (v->phase) {
            case VM_STOPPED:
                cui_empty_state(ui, .icon = CUI_ICON_MONITOR,
                                .title = "VM is stopped",
                                .description = "Start the VM to see its display.") {
                    if (cui_button(ui, "Start VM", .icon = CUI_ICON_PLAY,
                                   .variant = CUI_BUTTON_PRIMARY))
                        vm_start(s);
                }
                break;

            case VM_BOOTING:
                cui_box(ui, .dir = CUI_STACK, .width = CUI_FILL, .height = CUI_FILL,
                        .align = CUI_ALIGN_CENTER, .justify = CUI_JUSTIFY_CENTER, .gap = 10) {
                    cui_spinner(ui, .size = CUI_SIZE_LG);
                    cui_text(ui, boot_phase_text(v->boot_phase), .size = 13,
                             .color = CUI_COLOR_TEXT_SECONDARY);
                    cui_progress(ui, v->boot_progress, .height = 6);
                    if (cui_button(ui, "Cancel boot", .icon = CUI_ICON_X,
                                   .variant = CUI_BUTTON_GHOST))
                        vm_stop(s);
                }
                break;

            case VM_RUNNING: {
                scanout_paint sp = { &v->scanout };
                cui_canvas_result res = cui_canvas(ui, "scanout", CUI_FILL, CUI_FILL,
                                                   paint_scanout, &sp, sizeof sp);
                /* Pointer/key passthrough: see gaps §3 — use the lower-level
                   event API to forward move/button/scroll/key to the backend. */
                if (res.clicked) input_capture(s);
                if (!v->display_ready)
                    cui_text(ui, "Display not ready yet", .color = CUI_COLOR_TEXT_MUTED);
                break;
            }

            case VM_PAUSED:
                /* Freeze-frame under dim overlay */
                cui_box(ui, .dir = CUI_STACK, .width = CUI_FILL, .height = CUI_FILL,
                        .align = CUI_ALIGN_CENTER, .justify = CUI_JUSTIFY_CENTER, .gap = 10) {
                    cui_badge(ui, "Paused", .tone = CUI_TONE_WARNING);
                    if (cui_button(ui, "Resume", .icon = CUI_ICON_PLAY,
                                   .variant = CUI_BUTTON_PRIMARY))
                        vm_resume(s);
                    if (cui_button(ui, "Stop", .icon = CUI_ICON_SQUARE,
                                   .variant = CUI_BUTTON_GHOST))
                        vm_stop(s);
                }
                break;

            case VM_ERROR:
                cui_problems_panel(ui, .title = "The VM failed to start") {
                    cui_text(ui, v->error_excerpt, .font = CUI_FONT_MONO, .size = 12);
                    if (cui_button(ui, "Retry start", .icon = CUI_ICON_REFRESH,
                                   .variant = CUI_BUTTON_PRIMARY))
                        vm_start(s);
                    if (cui_button(ui, "View full log", .icon = CUI_ICON_SCROLL,
                                   .variant = CUI_BUTTON_GHOST))
                        v->tab = TAB_LOGS;
                }
                break;
            }
        }

        /* Hint strip */
        if (v->phase == VM_RUNNING) {
            cui_row(ui, .gap = 8, .pad = 8, .align = CUI_ALIGN_CENTER) {
                cui_keycap(ui, "Ctrl+Alt"); cui_text(ui, "Release input", .size = 12);
                cui_keycap(ui, "Cmd/Ctrl+F"); cui_text(ui, "Fullscreen", .size = 12);
            }
        }
    }
}
```

### 4c. Fleet row → the sample's `issue_row` pattern (near 1:1)

```c
static void vm_row(cui_ctx *ui, app_state *s, int i) {
    vm_entry *vm = &s->fleet[i];
    cui_push_id_int(ui, i);
    cui_box(ui, .dir = CUI_STACK, .width = CUI_FILL, .height = CUI_PX(44)) {
        if (row_background(ui, "bg", s->selected_vm == i, 8)) {
            s->selected_vm = i;
            s->open_detail = true;            /* route push */
        }
        cui_row(ui, .width = CUI_FILL, .height = CUI_FILL, .pad_x = 12, .gap = 12,
                .align = CUI_ALIGN_CENTER) {
            status_dot(ui, "dot", vm->phase);  /* custom canvas glyph */
            cui_icon(ui, os_icon(vm->os), 16, CUI_COLOR_TEXT_SECONDARY);
            cui_text(ui, vm->name, .font = CUI_FONT_MEDIUM, .width = CUI_FILL, .nowrap = true);
            cui_text(ui, vm->image, .size = 12, .color = CUI_COLOR_TEXT_MUTED, .nowrap = true);
            cui_badge(ui, phase_name(vm->phase), .tone = phase_tone(vm->phase));
            cui_text(ui, vm->uptime, .size = 12, .color = CUI_COLOR_TEXT_MUTED,
                     .width = CUI_PX(60), .align = CUI_TEXT_RIGHT, .nowrap = true);
        }
    }
    cui_pop_id(ui);
}
```

The `row_background` helper is verbatim from Orbit and is exactly how our `<row>` + `on-select` + hover card lowers: `cui_make_id` → `cui_state` → `cui_canvas` returning `{hovered, clicked}`.

### 4d. Wizard header stepper (what replaces the broken `1 2 3 4 5` pills)

```c
/* Catalog "Breadcrumb, pagination and stepper" — verify symbol name */
static const char *step_labels[] = { "Basics", "Image", "Profile", "Resources",
                                     "Storage", "Sharing", "Review" };
cui_stepper(ui, step_labels, 7, &s->wizard_step, .visited = s->visited_mask);
if (s->wizard_step > 0 &&
    cui_button(ui, "Back", .icon = CUI_ICON_ARROW_LEFT, .variant = CUI_BUTTON_GHOST))
    s->wizard_step--;
```

If `cui_stepper` is absent, compose it with `cui_row` + per-step `cui_box` (active fill) + `cui_text` — **not** `cui_tabs(..., CUI_TABS_PILL)`, because the pill row was the visual bug in the screenshot.

---

## 5. Practical follow-up

1. Run the `grep` audit against `cui.h` and fill the **Inferred** column with confirmed symbols; mark missing ones as compose tasks.
2. Add the gate `every-wireframe-tag-has-cui-symbol` to `harness.db`.
3. First task after the audit is **not** the wizard — it's the display tab's canvas/input API verification, because that's the one component with no confirmed precedent in the sample and the one that's completely broken in the app.
4. Then port the shell + fleet using Orbit's exact patterns (`cui_column` sidebar + `cui_nav_item`, `cui_scroll` + `issue_row`-style rows, `cui_tabs` document tabs), which are 100% confirmed and give you a working frame in the least time.
