# Full Critique

## 1. The screenshot is not a VM manager — it's a broken form floating in a void

The single most damning fact: **there is no VM display surface anywhere on screen.** A VM manager's primary object is the guest framebuffer. This screen has no canvas, no console, no scanout surface, no toolbar, and no way to drive a guest. It is a half-rendered "New VM" form with no shell around it.

### Layout is structurally collapsed

- **The sidebar is crushed to a sliver (~50–70px).** "Fleet" is clipped at the left edge and `+ New VM` overflows. There is no sidebar background, no width constraint, no border separating it from main content. This is a flex/grid container failure, not a styling nit.
- **The form is a ~260px column starting at x≈260, leaving ~500px of dead white space to the right.** No max-width container, no centering, no two-column wizard layout, no card framing.
- **The window chrome is dark grey while the content is white.** Theme tokens are not applied — either the host title bar and app content are on different themes, or the app fell back to an unstyled default after the dark theme in the previous screenshot.
- **Zero section containers.** Every label and control is stacked bare on white with ~8px gaps. There is no card, no accordion, no stepper, no visual grouping for "Basics / Image / Profile / Storage / Sharing."

### Every control is the wrong component

The app has a full CUI kit (Segmented control, Radio cards, Toggle group, Select and combobox, Number field, Slider, Skeleton group, Status spinner, Stepper, Confirm popover, etc.) and used **none of them**. It built everything as identical grey pills:

| What's on screen | What it actually is | What it should be |
|---|---|---|
| `Virtualize` `Emulate` | Two adjacent pills, no selected state, no container, no explanation | **Segmented control** (or **Toggle group** with icons + tooltips). Selected segment must be visibly filled. Add helper text: "Virtualize = hardware acceleration; Emulate = full CPU emulation." |
| `Windows` `Linux` `macOS` | Three identical pills, none highlighted | **Radio cards** or **Toggle group** with OS logos (Icons), selected ring. Linux is clearly the active target and nothing says so. |
| `docker.io/library/alpine` | Orphan text with no label, no field, no control | Leaked value from the image picker. Must be the selected value inside a **Select and combobox** with **Prefix and suffix** (registry icon + clear button), or a **Chip**. |
| `Image` + empty text field | Bare text input | **Select and combobox** with async search over registries. Empty state should show placeholder "Search docker.io/library…" |
| `Loading...` | **A disabled button used as a loading indicator** | **Status spinner** or **Skeleton group** inside the combobox popover, or **Dither spinners** for the async fetch. A button labeled "Loading..." is a leaked async state rendered as an interactive element. |
| `X11 desktop` / `Wayland desktop` / `Single X11 app` / `XFCE4 desktop` / `Weave alpine:3.20` | Five stacked pills with inconsistent widths, no icons, no descriptions, no selection state | **Radio cards**: icon + title + one-line description + selected border. `Weave alpine:3.20` is clearly a different category (image+profile composite) and shouldn't be in the same list. |
| `Storage` + "Default disk image; created on first boot." | Static help text, no control | **Checkbox, switch and radio** ("Customize storage") that expands to **Number field / Scrub field** for size, **Select and combobox** for format/controller, **Dropzone** or **File browser and picker** for existing disk. |
| `Sharing` + "No directories shared by default." | Static help text, no control | **Reorderable list** of shared folders with **File browser and picker** to add, **Checkbox/switch** per share (read-only, auto-mount). |
| `Create` `Cancel` | Two identical grey pills | `Create` = primary **Confirm button** (or **Button** with accent fill, disabled until Image is resolved); `Cancel` = ghost **Button**. Currently `Create` is enabled while `Image` is empty and still loading — validation is absent. |

### Form semantics are missing

- No required indicators (`Name`, `Image`, `Profile` are required and unmarked).
- No validation messages, no `Alert`, no inline error state.
- No stepper/progress — the form has 6 logical sections but presents as one undifferentiated scroll.
- No description of what Virtualize vs Emulate means, no CPU/RAM controls, no network controls, no boot order, no display protocol.
- `Name` has `"asdf"` with no placeholder, no validation, no character limit, no duplicate-name check.

### Interaction is broken at the component level

The click-handler failures are almost certainly caused by the same root issue that broke layout: **the agent is hand-rolling buttons instead of using the kit's stateful controls.**

- A plain pill `<button>` has no `value` or `selected` prop, so clicking it cannot re-render a selection state even if the handler fires.
- `Segmented control`, `Radio cards`, `Toggle group`, and `Select and combobox` carry their own `value` / `on-change` contract. Using them fixes selection feedback and event wiring simultaneously.
- `Loading...` as a button means the image fetch task either never resolves or its result is never written back to the store — the button is a placeholder, not a state machine.
- `Create` is enabled during loading, so even if clicked it would submit an empty image.
- The sidebar is clipped, so `+ New VM` may have zero hit target area outside the visible sliver.

### Regression from GTK4 — why this happened

GTK4 gave you `GtkBox`, `GtkGrid`, `GtkStack`, `GtkFlowBox`, `GtkPaned`, and native signals. The new implementation lost those guarantees:

1. **No layout primitives** — the agent is emitting divs with ad-hoc CSS instead of a shell with fixed sidebar/toolbar/main grid.
2. **No signal-to-store wiring** — GTK signals called handlers directly; the new kit requires explicit `value`/`on-change` bindings that were never added.
3. **No theme tokens** — GTK4 inherited the dark theme; the new view hardcoded light colors on some surfaces.
4. **The agent rebuilt controls instead of using CUI** — the component catalog has every control this screen needs, and it used none of them.
5. **The framebuffer viewport was dropped entirely** — the GTK4 version presumably embedded a drawing area; the new one has no surface component, so mouse/keyboard/display cannot work by construction.

---

# Refactoring Plan

## 0. Stop adding screens. Build the app shell first.

Everything is broken because there is no shell. Before touching forms, create the fixed frame that every VM manager (UTM, VirtualBox, Fusion) shares:

```
┌──────────────────────────────────────────────────────────────────────┐
│ Title bar: "hyperjay — X11 desktop"        [● Running]   host: cpu/mem│
├──────────────┬───────────────────────────────────────────────────────┤
│ Sidebar      │ Toolbar: [▶/■ Start/Stop] [⏸] [↻] [📷 Snapshot] [⋯]  │
│ navigation   ├───────────────────────────────────────────────────────┤
│              │ Document tabs: Display | Console | Inspector |        │
│ Fleet        │                Snapshots | Devices | Logs             │
│ • VM 1  ●    ├───────────────────────────────────────────────────────┤
│ • VM 2  ⏸    │                                                       │
│              │                  MAIN CANVAS                          │
│ [+ New VM]   │        (framebuffer / console / tab content)          │
│              │                                                       │
│              ├───────────────────────────────────────────────────────┤
│              │ Status bar: VM state • input capture • display proto  │
└──────────────┴───────────────────────────────────────────────────────┘
```

**Components to use:**

- **Title bar** — custom chrome showing app name, active VM name, **Status tag** for state, host **Badge/metric** for CPU/RAM.
- **Sidebar navigation** — fixed ~240px, with a **List and tree** of VMs. Each row: VM name + **Status tag** (`running`/`paused`/`stopped`/`booting`/`error`). Right-click opens **Dropdown and context menu** (Start, Stop, Snapshot, Clone, Delete). Hover shows **Hover card** with quick info. Sidebar footer: primary **Button** `+ New VM`, plus **Text field** with **Prefix and suffix** for search when fleet > ~5.
- **Toolbar** — icon-first, state-driven:
  - Power group: **Button group** or **Split button** for Start/Stop, **Icon button** for Pause/Reboot.
  - State is a **Status button** (shows "Running" and acts as power toggle).
  - View mode: **Toggle group** `GUI | Terminal | Headless` — this is a mutually exclusive mode, not three action buttons.
  - **Icon button** for Snapshot, Fullscreen, Release input, USB, Settings.
  - Every icon gets a **Tooltip** with shortcut.
- **Document tabs** — `Display`, `Console`, `Inspector`, `Snapshots`, `Devices`, `Logs`. Tabs are the primary navigation inside a VM; the old flat button soup disappears.
- **Status bar** — VM phase, **Status spinner** during boot, input-capture indicator (`Keyboard captured — Ctrl+Alt to release`), display protocol (`virtio-gpu`), host memory meter.
- **Command palette** — `Cmd/Ctrl+K` for every VM action (start/stop/snapshot/focus). This replaces the 14-pill toolbar for power users.

**Do not ship any form until this shell renders with a sidebar that is 240px wide and a main area that fills the rest.**

---

## 1. Fleet view (Home)

**Components:**

- **Empty state** when no VMs exist: icon, "No virtual machines yet", primary **Button** `Create VM`.
- **List and tree** for VMs. Each item: **Status tag** + name + image subtitle + quick **Dropdown and context menu**.
- **Card and metric** row at top: host CPU, RAM, disk free — so users know if they can start another VM.
- **Undo toast** / **Toast** for background actions.

Clicking a VM selects it and shows the VM detail shell. `+ New VM` opens the wizard (as a **Sheet** or full-page route — pick one and be consistent).

---

## 2. New VM wizard — replace the broken form

Turn the current one-column form into a **Breadcrumb, pagination and stepper** wizard. Each step is a card with a single focus.

### Step 1 — Basics
- **Text field**: Name (required, placeholder "e.g. dev-alpine", inline validation).
- **Segmented control** or **Toggle group**: `Virtualize` | `Emulate`, with **Tooltip** / helper text explaining the difference. Explicit selected state.
- **Radio cards** with OS logos for `Windows` / `Linux` / `macOS` (or **Toggle group** if compact).

### Step 2 — Image
- **Select and combobox** with async search. The `docker.io/library/alpine` value belongs **inside** this control as the selected option, not floating above it.
- While fetching: **Skeleton group** inside the popover, or **Status spinner** next to the field. Never a button labeled "Loading...".
- On error: **Alert** inline with retry **Button**.
- For local images: **Dropzone** or **File browser and picker**.
- Show resolved image metadata as a **Card and metric**: size, digest, architecture.

### Step 3 — Profile
- **Radio cards** (not pills): each card = icon + title + one-line description.
  - X11 desktop — "Xorg + openbox + xterm on virtio-gpu"
  - Wayland desktop — "…"
  - Single X11 app — "Run one application fullscreen"
  - XFCE4 desktop — "Full desktop environment"
- `Weave alpine:3.20` is not a profile; it's an image+profile preset. Move it to the Image step as a preset **Chip** or separate "Presets" section.

### Step 4 — Resources
- **Number field** or **Scrub field** for vCPU and RAM (with **Slider** for quick adjust).
- **Select and combobox** for display protocol (virtio-gpu / VGA / none).
- **Checkbox, switch and radio** for "Enable keyboard", "Enable mouse".

### Step 5 — Storage
- **Checkbox, switch and radio**: "Create default disk" (on by default).
- When checked: **Number field** + **Select and combobox** for size/format; **File browser and picker** for location.
- When unchecked: **Dropzone** to attach an existing disk image.

### Step 6 — Sharing
- **Reorderable list** of shared directories.
- `+ Add folder` opens **File browser and picker**; each row has **Checkbox** for read-only and a delete **Icon button**.
- Empty state: "No directories shared" with add CTA (current screen just prints this as static text).

### Step 7 — Review
- **Property inspector** or **Key-value editor** showing the resolved config.
- Primary **Confirm button** `Create VM`, disabled until all required fields validate.
- Cancel = ghost **Button**.
- On submit: **Progress, meter, spinner and skeleton** in the wizard footer; on success **Toast** + navigate to VM detail.

**Wizard chrome:** **Breadcrumb, pagination and stepper** at top; Back/Next are **Button group**; step validation blocks Next. This alone fixes the "everything is one scroll" problem.

---

## 3. VM detail — the part that's completely missing

This is why framebuffer, mouse, and keyboard don't work: **no viewport component exists.** Build it explicitly.

### Display tab (default when running)

- A dedicated **framebuffer surface** component (custom canvas/WebGL or embedded native view — not a generic Image viewer, which is for static images). It must:
  - Subscribe to the VM's scanout stream (virtio-gpu frames).
  - Capture pointer/keyboard when focused, with an explicit release gesture (`Ctrl+Alt`) and a visible **Status tag** `Input captured`.
  - Request fullscreen via **Icon button** or toolbar action.
- **Boot state** (the `:vm nil :display nil :task pending` case): **Empty state** inside the framed viewport with **Status spinner** or **Dither spinners**, phase text ("Allocating → Starting Xorg → Waiting for scanout"), and a `Cancel boot` **Button**. Never a blank void.
- **Overlay toolbar** (auto-hides in fullscreen): Fullscreen, Release input, USB, Snapshot, Console toggle.
- **Error state**: **Problems panel** or **Alert** with boot log excerpt and `Retry` / `Edit settings`.

### Console tab
- **Terminal** or **Log console** for serial output. Independent of GUI scanout so headless/text boot is debuggable.

### Inspector tab
- **Property inspector** with **Accordion** sections: System (vCPU/RAM via **Number field**/**Scrub field**), Display (**Select and combobox** for protocol, **Checkbox/switch** for keyboard/mouse), Storage (**Table** of disks), Network, Sharing.
- Raw EDN/config hidden behind a collapsed **Accordion** with **Code block** or **JSON viewer** and a copy **Icon button** — never the main pane (fixes the previous screenshot's raw `#object[...]` dump).

### Snapshots tab
- **List and tree** or **Table** + **Timeline and progress ring** for snapshot lineage.
- `Create snapshot` primary **Button**; `Restore` / `Delete` via **Confirm popover** (destructive).
- Empty state: "No snapshots yet" + CTA — currently it's a stray `Save Snapshot` under a debug dump.
- **Undo toast** after delete where feasible.

### Devices tab
- **Table** or **Tree table and path bar** for USB passthrough; per-device **Checkbox, switch and radio** to attach/detach.
- **Dropdown and context menu** for device actions.

### Logs tab
- **Log console** with level filter **Segmented control** (info/warn/error), search **Text field**, copy **Icon button**.

---

## 4. Fix the state model and event wiring

The clicks fail because there is no single source of truth and the controls aren't controlled components.

```clojure
;; One store, one shape, explicit phases
(defonce app-state
  (atom {:route            [:vm "vm-1" :display]   ;; or [:new-vm 3]
         :fleet            [{:id "vm-1" :name "X11 desktop" ...}]
         :selected-vm      "vm-1"
         :new-vm           {:step 2
                            :name "asdf"
                            :mode :virtualize        ;; ← segmented control value
                            :os :linux               ;; ← radio cards value
                            :image-search ""
                            :image-status :loading   ;; ← drives skeleton/spinner
                            :image nil
                            :profile nil             ;; ← radio cards value
                            :profile-options [...]
                            :storage {:create? true :size-mib 2048}
                            :shares []}
         :vm               {:id "vm-1"
                            :phase :booting          ;; :stopped :booting :running :paused :error
                            :progress 0.35
                            :display-ready? false
                            :input-captured? false
                            :error nil
                            :task-id "..."}}))
```

Rules:

1. **Every selection control binds `:value` + `:on-change`** — `Segmented control`, `Toggle group`, `Radio cards`, `Select and combobox` all read from and write to the atom. A plain pill has no selection prop, which is why clicks look dead.
2. **Derive enabled/disabled from `:phase`** — during `:booting`, only `Cancel` is enabled in the power group; `Fullscreen`/`Detach` are disabled while `:display-ready? false`.
3. **Never serialize futures or `#object[...]`** to the view. Backend adapter maps task state → `:phase` + `:progress` + `:message`.
4. **Async image fetch**: `:image-status` ∈ `#{:idle :loading :loaded :error}` → renders **Skeleton group** / **Status spinner** / **Alert** respectively. `Create` is disabled unless `:image` and `:profile` are set and step validates.
5. **Subscribe, don't poll manually**: SSE/WebSocket updates `:vm` phase; UI reacts.
6. **Input capture is explicit state**: `:input-captured?` drives the **Status tag** and toolbar button; releasing input is an event, not a side effect of clicking elsewhere.

---

## 5. Component mapping cheat sheet (from your CUI catalog)

| Area | Components to use | Components to stop using |
|---|---|---|
| Window frame | **Title bar**, **Status bar**, **Menu bar** (optional), **Command palette** | raw window title |
| VM list | **Sidebar navigation**, **List and tree**, **Status tag**, **Hover card**, **Dropdown and context menu**, **Empty state** | clipped flex divs |
| VM actions | **Toolbar**, **Icon button**, **Button group**, **Split button**, **Status button**, **Tooltip**, **Toggle group** | 14 identical pills |
| Wizard | **Breadcrumb, pagination and stepper**, **Card and metric**, **Radio cards**, **Segmented control**, **Select and combobox**, **Number field**/**Scrub field**/**Slider**, **Dropzone**, **File browser and picker**, **Reorderable list**, **Property inspector**/**Key-value editor**, **Confirm button** | stacked grey buttons |
| Async | **Skeleton group**, **Status spinner**, **Dither spinners**, **Progress, meter, spinner and skeleton**, **Alert**, **Toast**, **Undo toast** | button labeled "Loading..." |
| Framebuffer | custom canvas surface + **Empty state** + **Status spinner** + overlay **Toolbar** + **Status tag** | nothing (currently absent) |
| Inspector | **Property inspector**, **Accordion**, **Tabs**, **Key-value editor**, **Code block**/**JSON viewer** (collapsed), **Problems panel** | raw EDN paragraph |
| Snapshots | **List and tree**/**Table**, **Timeline and progress ring**, **Confirm popover**, **Undo toast**, **Empty state** | stray "Save Snapshot" text |
| Devices | **Tree table and path bar**, **Table**, **Checkbox, switch and radio**, **Dropdown and context menu** | none existed |
| Logs | **Log console**, **Terminal**, **Segmented control** (filter), **Text field** (search) | none existed |

---

## 6. Implementation order (do not deviate)

1. **Shell**: Title bar + 240px Sidebar + Toolbar + Tabs + Status bar + empty main canvas. Verify sidebar is not clipped and main fills remaining width.
2. **State store + Fleet list** wired to **List and tree** with **Status tag**; `+ New VM` opens wizard route. Verify selection highlight and context menu.
3. **Wizard** rebuilt as **Breadcrumb, pagination and stepper** with the exact controls in §2. Verify each selection control updates the atom and re-renders selected state.
4. **Display surface component** with four render states: `stopped` (**Empty state** + Start), `booting` (**Status spinner** + phase + Cancel), `running` (live canvas + input capture), `error` (**Problems panel** + Retry). Wire pointer/keyboard capture and release.
5. **Console tab** (**Terminal**/**Log console**) tied to serial output — decouples debugging from GUI scanout.
6. **Inspector tab** with **Accordion** + **Property inspector**; raw config collapsed into **Code block**.
7. **Snapshots + Devices tabs** with proper list/table components and **Confirm popover**.
8. **Feedback layer**: **Toast**, **Alert**, **Confirm popover**, **Undo toast**, **Tooltip** everywhere.
9. **Command palette** for power users; **Keyboard shortcut** badges via **Keycap**.
10. **Regression checklist**: every control has visible hover/focus/selected/disabled; `Create` disabled until valid; no `#object`/EDN in main view; framebuffer accepts pointer + keyboard; sidebar never collapses below 200px.

---

## 7. Why this will fix the clicks

The click handlers aren't "missing" — the controls are structurally incapable of showing selection because they're plain pills, and the layout collapsed because there is no shell. Replacing them with the kit's controlled components (**Segmented control**, **Radio cards**, **Toggle group**, **Select and combobox**) forces `value` and `on-change` wiring, gives visible selected state for free, and reuses the kit's existing event contracts. The framebuffer/mouse/keyboard problem is separate and simpler: **there is no viewport component at all** — adding the Display surface with explicit `input-captured?` state and a cancelable boot phase is the entire fix.
