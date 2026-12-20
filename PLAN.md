# PLAN — the collapsed orchestrator (hyperjay in kitty)

One program, run in a kitty-compatible terminal, collapsing the GTK bench and
the CUI bench into a single UI. Pixel screens go through **jolt-cuitty** (kitty
graphics protocol); text screens stay CUI. GTK/glimmer-gl drop out. jolt-cuitty
stays small: its only job is hyperjay-in-kitty. See ../jolt-cuitty/PLAN.md.

# VM Orchestrator / Manager — Component Mapping

## 1. App Shell
Sidebar navigation (Dashboard, VMs, Hosts, Storage, Network, Templates,
Snapshots, Events, Tasks, Settings); Title bar (app name, cluster selector,
global search, User menu, Theme switcher+toggle); Toolbar (contextual actions);
Document tabs (open consoles/details, close buttons); Status bar (connection,
cluster health, active tasks, last sync); Command palette (Ctrl/Cmd+K);
Banner+countdown (maintenance, warnings, upgrade); Status tag (cluster chip);
Toast; Tooltip (icon buttons).

## 2. Dashboard
Card+metric KPIs (Total VMs, Running, vCPU, Memory, Storage); Radial gauge
(cluster CPU/mem rings); Charts (utilization over time); Heatmap (host grid);
Bar list+activity rings (top consumers); Uptime bars; Timeline+progress ring;
Event track; Alert; Empty state; Skeleton group.

## 3. VM Inventory
Data grid+filter bar; Table (name/state/host/vCPU/mem/IP/tags/last boot);
Segmented control (table vs card); Text field (search); Chips+rating (filters);
Multi-select (host/state/tag); Checkbox (rows); Selection bar (bulk Start/Stop/
Migrate/Delete); Status tag (state); Status spinner (transitional); Hover card;
Context menu; Dropdown+context menu; Button group (power); Split button (New VM);
Pagination; Confirm popover; Undo toast; Skeleton group; Empty state.

## 4. VM Detail
Document tabs (Overview/Console/Snapshots/Network/Storage/Logs/Config/Events);
Property inspector; Inline edit; Key-value editor (tags); Status button; Button
group (power); Confirm button (force stop); Terminal (console, cuitty blit);
Log console; JSON viewer; Code block (cloud-init); Diff viewer; Charts; Radial
gauge; Timeline+progress ring; Slider (hot-add); Number field; Prefix/suffix;
Alert; Expandable text+card; Comments; Presence/counter/ticker; Image viewer+
cropper; Image compare+card stack; Toast.

## 5. Create VM Wizard
Breadcrumb/pagination/stepper; Radio cards (source type); Select+combobox;
Text field (name); Text area; Number field; Prefix/suffix; Scrub field; Ratio
slider; Ruler+histogram sliders; Knob/fader/level meter; Chips+rating; Tag
input; Segmented control (network mode); Multi-select; Dropzone; Option field+
action; Color picker; Date picker+calendar; Time picker; Summary card; Confirm
button; Alert; Toast.

## 6. Hosts & Cluster
Tree table+path bar; Table; Heatmap; Uptime bars; Status tag; Radial gauge;
Charts; Problems panel; Network waterfall; Treemap; Dependency graph; Gantt;
Kanban board; Scatter+bubble; Sheet; Docking; Timeline.

## 7. Storage
Treemap; Table; Charts; Progress/meter; Funnel/split bar/waffle; Bar list+
activity rings; Heatmap; Sheet; Property inspector; Code block; Confirm
popover; Empty state.

## 8. Networking
Table; Node editor; Sankey; Network waterfall; Charts; Heatmap; Status tag;
Sheet; Code block; Diff viewer; Query builder; Confirm popover.

## 9. Templates & Images
Card+metric; Image; Table; Dropzone; Badge; Status tag; Sheet; Code block;
Diff viewer; Commit graph; Timeline; Pipeline; Problems panel; Confirm button;
Toast.

## 10. Snapshots & Backups
Table; Timeline+progress ring; Image compare+card stack; Confirm popover;
Undo toast; Schedule picker; Date range picker; Wheel picker+time dial;
Calendar heatmap; Alert; Empty state.

## 11. Events & Alerts
Table; Time histogram; Calendar heatmap; Alert; Toast; Banner+countdown;
Query builder; Regex tester; Log console; Expandable text+card; Status tag;
Sheet; Trace viewer; Event track.

## 12. Tasks & Operations
Timeline+progress ring; Table; Status spinner; Status tag; Progress/meter;
Gantt; Pipeline; Board; Confirm button; Toast; Undo toast; Readout.

## 13. Settings
Tabs; Checkbox/switch/radio; Select+combobox; Text field; Number field;
Shortcut recorder; Keymap; Theme switcher+toggle; Feature flags; API explorer;
JSON viewer; Code block; Inline edit; Confirm button; Alert.

## 14. AI Assistant
Chat; Composer+model picker; Suggestions/response actions/context meter;
Reasoning+tool calls; Agent plan+status; Sources+citations; Voice waveform;
Voice recorder; Voice note; Voice session; Status spinner; Presence/counter/
ticker; Rolling numbers; Tooltip.

## 15. API Explorer
API explorer; HTTP request bar; Key-value editor; Query builder; JSON viewer;
Code block; Terminal; Result card; Status tag; Diff viewer; Toast.

## 16. Developer Tools
Flame graph; Trace viewer; Stack trace; Commit graph; Blame; Dependency graph;
Regex tester; Test explorer; Instruments; Dot-matrix chart; Chart annotations;
Dot-matrix display; Canvas+bars; Canvas controls; Live cursors; Grouped
toolbar; Format bar; Selection bar; Readout; Time histogram.

## Cross-Cutting Patterns
Loading: skeleton group, progress/meter/spinner, status spinner, loaders.
Empty: empty state + CTA. Errors: alert, banner+countdown, problems panel,
stack trace. Destructive: confirm popover, confirm button, undo toast.
Feedback: toast, status tag, rolling numbers. Discovery: command palette,
guided tour, tooltip, hover card. Onboarding: guided tour, checklist, empty
state. Search: text field, query builder, regex tester, command palette.
Bulk: checkbox, selection bar, multi-select. Live: status spinner, rolling
numbers, presence/counter/ticker.

## Screen → Primary Components
Dashboard: card+metric, radial gauge, charts, heatmap, alert.
VM Inventory: data grid+filter, table, selection bar, split button.
VM Detail: document tabs, property inspector, terminal, log console, charts.
Wizard: stepper, radio cards, dropzone, summary card.
Hosts: tree table+path bar, heatmap, uptime bars, gantt.
Storage: treemap, funnel/split/waffle, charts, sheet.
Networking: node editor, sankey, waterfall, query builder.
Templates: card+metric, pipeline, diff, commit graph.
Snapshots: table, timeline+ring, image compare.
Events: table, time histogram, query builder, trace viewer.
Tasks: timeline+ring, gantt, board, progress.
Settings: tabs, switch/radio, keymap, feature flags.
AI: chat, composer+model picker, agent plan.
API: explorer, request bar, JSON viewer, code block.
DevTools: flame graph, trace viewer, stack trace, dependency graph.
