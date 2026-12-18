# Wireframes — index

One file per view/fragment, named `<nn>-<view-word>.md`. Each file holds a single
`<wireframe>` (or fragment) in the pseudocode-XML dialect below.

## Files

| File | View / fragment | Route |
|---|---|---|
| [00-app-shell.md](00-app-shell.md) | App Shell + File Menu | any |
| [01-create-vm.md](01-create-vm.md) | Create VM wizard (7 steps) | `[:new-vm step]` |
| [02-fleet-home.md](02-fleet-home.md) | Fleet / Home | `:fleet` |
| [02-vm-toolbar.md](02-vm-toolbar.md) | `vm-toolbar` fragment | fragment |
| [03-display-tab.md](03-display-tab.md) | VM Detail — Display tab | `[:vm id :display]` |
| [04-console-tab.md](04-console-tab.md) | VM Detail — Console tab | `[:vm id :console]` |
| [05-inspector-tab.md](05-inspector-tab.md) | VM Detail — Inspector tab | `[:vm id :inspector]` |
| [06-snapshots-tab.md](06-snapshots-tab.md) | VM Detail — Snapshots tab | `[:vm id :snapshots]` |
| [07-devices-tab.md](07-devices-tab.md) | VM Detail — Devices tab | `[:vm id :devices]` |
| [08-logs-tab.md](08-logs-tab.md) | VM Detail — Logs tab | `[:vm id :logs]` |
| [09-command-palette.md](09-command-palette.md) | Command Palette (Cmd/Ctrl+K) | `:overlay` |
| [10-settings.md](10-settings.md) | Settings / Preferences | `[:settings section]` |
| [11-feedback-patterns.md](11-feedback-patterns.md) | Feedback patterns inventory | fragment |

## Dialect spec

A small, consistent dialect you can parse or review by eye.

```xml
<!-- Root element -->
<wireframe id="..." route="..." theme="dark">

  <meta>
    <title>...</title>
    <purpose>...</purpose>
    <source-tests>test-a, test-b</source-tests>
  </meta>

  <shell>...</shell>              <!-- shared chrome, defined once, included elsewhere -->
  <layout>...</layout>            <!-- regions + components -->
  <bindings>...</bindings>        <!-- state paths, derived predicates, events -->
  <gates>...</gates>              <!-- tests that must pass before this screen ships -->

</wireframe>
```

**Conventions**

- **Tags = CUI components.** Tag name maps 1:1 to `ui/components/*`. If it isn't in the whitelist, it isn't a tag.
- **`bind=":path"`** — read-only binding to `hyperjay.db` atom path.
- **`on=":event/kw"`** — event keyword dispatched through `hyperjay.events`.
- **`disabled-when="<pred>"`** — Clojure predicate over `(state)`.
- **`visible-when="<pred>"`** — conditional render.
- **`<state-case phase=":x">`** — phase-specific subtree.
- **`<include ref="shell"/>`** — reuse a shared fragment.
- **`icon="..."`**, **`tooltip="..."`**, **`key="..."`** — standard props.

## Full wireframe ledger

| # | Wireframe | Route | Primary CUI components | Status |
|---|---|---|---|---|
| 00 | `app-shell` | any | title-bar, sidebar, toolbar, document-tabs, status-bar, dropdown | ✅ |
| 01 | `create-vm` | `[:new-vm step]` | stepper, text-field, segmented-control, radio-cards, combobox, skeleton-group, number-field, scrub-field, switch, dropzone, file-picker, reorderable-list, property-inspector, confirm-button, dialog, alert | ✅ |
| 02 | `fleet-home` | `:fleet` | card, metric, table, status-tag, context-menu, empty-state, confirm-popover, segmented-control | ✅ |
| — | `vm-toolbar` | fragment | split-button, icon-button, toggle-group, dropdown, confirm-popover | ✅ |
| 03 | `vm-detail-display` | `[:vm id :display]` | viewport-frame, framebuffer-surface, status-spinner, progress, empty-state, problems-panel, banner, keycap | ✅ |
| 04 | `vm-detail-console` | `[:vm id :console]` | terminal, segmented-control, empty-state, icon-button | ✅ |
| 05 | `vm-detail-inspector` | `[:vm id :inspector]` | accordion, property-inspector, table, reorderable-list, code-block, alert | ✅ |
| 06 | `vm-detail-snapshots` | `[:vm id :snapshots]` | table, confirm-popover, undo-toast, empty-state, progress, filter-bar | ✅ |
| 07 | `vm-detail-devices` | `[:vm id :devices]` | segmented-control, table, reorderable-list, switch, dialog, file-picker, property-inspector, confirm-popover | ✅ |
| 08 | `vm-detail-logs` | `[:vm id :logs]` | log-console, segmented-control, text-field, switch, accordion, code-block, empty-state, confirm-popover | ✅ |
| 09 | `command-palette` | `:overlay` | dialog, command-palette, text-field, keycap, empty-state | ✅ |
| 10 | `settings` | `[:settings section]` | sidebar-navigation, property-inspector, table, shortcut-recorder, file-picker, confirm-popover, toast, alert, status-spinner | ✅ |
| 11 | `feedback-patterns` | fragment | toast, undo-toast, alert, confirm-popover, banner, empty-state, skeleton-group, status-spinner, status-tag, problems-panel, tooltip | ✅ |

## How to hand this to the agent

1. Drop each `<wireframe>` into `docs/wireframes/<id>.xml`.
2. The agent reads **one wireframe at a time**, in the order above.
3. For each wireframe:
   - Create the matching `harness.db` task(s) with `module`, `title`, `component`, `depends_on`.
   - Implement `ui/<screen>.clj` emitting **only** the tags listed in the wireframe.
   - Run the `<gates>` tests; paste exact test names + output into `faraday_log.evidence`.
   - Mark `gates.passed = 1`; only then set `status = 'done'`.
4. The `feedback-patterns` fragment is a **global gate**: every screen that renders an async state, destructive action, or empty region must conform to the pattern named in its wireframe.

That completes the full wiremock set: shell, fleet, wizard, toolbar fragment, five VM tabs, command palette, settings, and the feedback inventory. Each one is directly translatable to a `harness.db` task and a set of named tests, and together they cover every component in the CUI kit that a UTM-class VM manager actually needs.