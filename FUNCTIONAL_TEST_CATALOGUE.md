# hyperjay — Functional Test Catalogue (BDD / TDD / PTD)

> **Scope: functionality discovery only. No source has been changed by this
> document.** This is the complete catalogue of what hyperjay *is*, what is
> *broken*, and the full BDD/TDD/PTD suite that will make it *provably correct*.
> Status: discovery complete — 2026-11-28.

---

## 1. What hyperjay is (the surface, catalogued from source)

hyperjay is a **UTM-like three-pane GTK4 bench** for jolt-microvm: weave
"cards" (boot recipes) into running microVMs ("warps"), watch their desktop on a
native GL canvas, and work the "circuit box" from a sidebar/content/inspector
layout. Native Clojure on Chez Scheme — no JVM, no VNC server, no external
viewer.

### 1.1 The three panes (`src/jolt/hyperjay/ui.clj`)

| Pane | Widget tree | Behavior |
|------|-------------|----------|
| **Sidebar** (250px) | `Running` frame → warp-rows; `Library` frame → saved-warps; `New` frame → 3 card buttons; `New from registry` frame → `+ New from registry…` | Select to focus; weave; forget; open wizard |
| **Content** ("Display") | detached-display pointer OR empty-content guidance | Points at the warp's own top-level GL window |
| **Inspector** (270px) | name/state/card-id/ip/frame/error; action buttons; save-form; snapshots-section | All per-warp actions + persistence |

### 1.2 The data model (reactive atoms)

| Atom | Shape | Owned by |
|------|-------|----------|
| `loom/warp` | `id -> {:id :card-id :name :state :vm :display :shuttle :error}` | `vm.clj` |
| `loom/focus` | `warp-id` (or nil) | `vm.clj` |
| `wizard/wizard` | `{:status :idle\|:loading\|:loaded\|:error :image :tags :profile}` | `wizard.clj` |
| `library/saved` | `[{:name :recipe}]`, persisted EDN | `library.clj` |
| `display-window/windows` | `warp-id -> {:window :root}` | `display-window.clj` |
| `save-name` / `snap-name` / `snap-version` / `snap-msg` | inspector-local | `ui.clj` |

### 1.3 The warp state machine (`vm.clj`)

```
:queued -> :booting -> :running
                \-> :failed
```

Every transition is driven by a shuttle `future` off the GTK main thread; the
UI re-renders off `@loom/warp`. Operations: `weave!`/`weave-card!`, `cut!`,
`reboot!`, `refresh!`, `attach!`, `send-key!`, `send-mouse-event!`, `stamp!`,
`snapshot!`, `snapshots`, `delete-snapshot!`, `restore-snapshot!`, `shutdown!`.

### 1.4 The cards (`cards.clj`) — data, not code

| id | name | opts | finish |
|----|------|------|--------|
| `:desktop-x11` | X11 desktop | 1024MiB/2cpu, `:display :keyboard :mouse` | Xorg modesetting + openbox + xterm |
| `:desktop-wayland` | Wayland desktop | 1024MiB/2cpu, `:display :keyboard :mouse` | sway + wlroots + foot |
| `:single-app` | Single X11 app | 512MiB, `:x11? true` | xterm over `ssh -X` |

`make-card` / `recipe->card` round-trip through a serializable `:recipe`
`{:card-id :image}`. The wizard weaves *any* profile on *any* OCI image:tag.

### 1.5 Display & input seams

- **Display** (`display.clj` + `display-window.clj`): one top-level `GtkWindow`
  per running display warp, sole child a `:gl-area` wired by
  `display/canvas-handlers`. The runner rewrites a P6 PPM at `:display-path`
  per presented frame (atomic tmp+rename); `tick!` re-reads on mtime/size
  change; `render!` uploads and draws a letterboxed quad. GLSL 330-core / 300-es
  auto-selected.
- **Input**: keyboard = `EventControllerKey` on the **root window** (GtkGLArea
  can't hold focus), Linux keycode = GTK hwkeycode − 8, forwarded via
  `loom/send-key!`. Mouse = absolute touchscreen (`BTN_TOUCH` + `ABS_X/ABS_Y` +
  `SYN_REPORT`) through `fit-viewport`/`unmap-pointer` inverse mapping.

---

## 2. The defect registry (every "broken" thing, mapped to evidence)

### 2.1 Operator complaint #1 — "registry is laggy"

**Root cause (design gap, not a crash):** `wizard/load-tags!` fetches *every*
tag for the resolved repo and `wizard-pane` renders **one button per tag** into
a single `:vbox`. `docker.io/library/alpine` has ~232 tags → 232 buttons in a
120px-tall scrolled box. No pagination, no filter, no search, no virtualization.

**Evidence:** `wizard.clj` `load-tags!` (fetches all, `sort-by tag-rank`, `vec`)
+ `wizard-pane` `(for [t tags] [tag-row t])`. Each `tag-row` is a full button
whose `:on-click` swaps `:image` and re-renders the whole list.

**Also:** the image `:entry`'s `:on-change` resets `:tags []`, so every keystroke
in the free-text field wipes the loaded tag list — a user who browses tags then
types has to re-fetch. That compounds the perceived lag.

### 2.2 Operator complaint #2 — "the CTA primary button makes no sense"

**Root cause (no visual hierarchy):** the wizard's `Weave <image>` is a plain
`:button` rendered *last*, below the `Browse tags` button and the profile list.
It has no `:suggested-action` (GTK4's primary-button styling), no `:sensitive`
disabling while `:status = :loading`, and no validation feedback. "Browse tags"
appears visually first even though weaving is the terminal action.

**Evidence:** `wizard.clj` `wizard-pane` — the CTA is `[:button {:label (str
"Weave " image) :hexpand true :on-click #(weave!)}]` at the bottom, with no
`:suggested-action` / `:sensitive` binding. Same pattern throughout the bench
(the `Save`, `Cut`, `Reboot` buttons are all undifferentiated plain buttons).

### 2.3 Operator complaint #3 — "GTK display is busted; keyboard binding and
display don't consistently work"

Three distinct defects:

1. **Black scanout (display content).** `frame_e2e.clj` proves the WRITE+READ
   seam (PPM written, decodes, correct size) but the **pixels are all zero** at
   both 1280×720 and 640×480. The guest→host virtio-gpu scanout delivers an
   empty buffer. This is the one currently-FAILING regression gate.
   *Evidence:* `HYPERJAY_REFACTOR.md` open-work #1; `frame_e2e.clj` "non-black
   check currently FAILS"; `frame_poll.clj`/`present_diag.clj` settle it's not a
   timing race (never non-black even after `xsetroot -solid red`).

2. **Keyboard binding is fragile.** `ensure-keyboard!` attaches the
   `EventControllerKey` to the *root window* because `GtkGLArea` can't hold
   focus. This means the controller only fires while the window is active, and
   focus is window-global rather than canvas-scoped — a known-fragile pattern
   with no deterministic test.
   *Evidence:* `display.clj` `ensure-keyboard!` docstring; keycode offset
   `(- kc 8)` is hand-tuned and untested against a real WM.

3. **Resize/scaling broken.** `canvas-handlers` passes **no `:on-resize`
   handler** (glimmer-gl supports one). `render!` re-fits each frame but there's
   no deterministic test under a WM.
   *Evidence:* `HYPERJAY_REFACTOR.md` open-work #2 / milestone M4.5.

### 2.4 Additional defects found during discovery (not yet reported)

| # | Defect | Evidence |
|---|--------|----------|
| D4 | `wizard/load-tags!` is not debounced / no in-flight guard beyond `:status`; a second `Browse tags` click during `:loading` is a no-op but gives no feedback | `load-tags!` `when-not (= :loading ...)` |
| D5 | `:single-app` profile's `:finish` blocks in `vm/x11-exec`, so the warp reads `:booting` the *entire* time the app is on screen — the sidebar never shows it `:running` | `cards.clj` `:single-app` comment |
| D6 | No keyboard/mouse input for the `:single-app` profile (no `:display`/`:keyboard`/`:mouse` opts) — the host `send-key!`/`send-mouse-event!` are nil-safe no-ops | `cards.clj` `:single-app` `:opts` |
| D7 | `library/save!` writes the whole library on every save/remove (no atomic tmp+rename, unlike the PPM path) — a crash mid-write corrupts the library | `library.clj` `persist!` |
| D8 | Snapshot stamp/save/delete run on a bare `future` with no user-visible progress; `snap-msg` only shows a *done* message | `ui.clj` `snapshots-section` |
| D9 | The empty-content guidance has **five** mutually-exclusive strings but no test asserts which shows for which `(focus, state, display)` combination | `ui.clj` `empty-content` |

---

## 3. The test rigs (T0–T3 + CUI)

| Rig | Environment | What it proves | Runs where |
|-----|-------------|----------------|-----------|
| **T0** | Headless, pure | namespace loads, pure fns, recipe round-trip, ratom nil-safety | `jolt run test/x.clj` |
| **T1** | Xvfb GTK4 loop | mount trees, wire signals, drive the loop with `g_timeout_add` | `xvfb-run -a jolt run test/x.clj` |
| **T2** | `glimmer-cui` ("jolt-cui") headless driver | `open/mount!/step!/click!/type-text!/screenshot!` → real PNGs, deterministic chrome tests | not yet in `deps.edn` (see §7) |
| **T3** | Real microVM e2e | full boot → input/display/snapshot round-trips in-guest | `jolt run test/x.clj` (no xvfb) |

**Existing tests mapped to rigs:**
- T0: `wizard_smoke.clj`, `snapshot_smoke.clj`
- T1: `bench_mount.clj`, `modal_mount.clj`, `window_mount.clj`, `wizard_flow.clj`
- T3: `frame_e2e.clj` (**FAILS** non-black), `keyboard_e2e.clj`,
  `mouse_e2e.clj`, `desktop_input_e2e.clj`, `snapshot_e2e.clj`
- Diag (throwaway, not gates): `frame_poll.clj`, `present_diag.clj`,
  `xorg_diag.clj`

---

## 4. TDD layer — unit specs (test-first, pure, fast)

Every entry is a *currently-untested or under-tested* pure function; the spec is
the contract. These are the cheapest, highest-signal tests to write first.

### 4.1 `cards.clj`

| Spec | Contract | Status |
|------|----------|--------|
| `make-card` throws on unknown profile | non-nil, carries `:profile :known` | covered (wizard_smoke indirectly) |
| `make-card` merges image into `:opts :image` | `alpine:3.21` lands in `:opts` | covered |
| `recipe->card ∘ make-card = id` for all 3 profiles × several images | round-trip preserves `:id :opts :recipe` (finish fns aside) | **partial** — only desktop-x11/3.21 tested |
| `card-ids` order is stable | `[:desktop-x11 :desktop-wayland :single-app]` | covered (wizard_smoke) |
| non-default image changes `:name` to `"<name> · <image>"` | naming rule | **untested** |

### 4.2 `wizard.clj`

| Spec | Contract | Status |
|------|----------|--------|
| `image-ref` parses `alpine`, `alpine:3.20`, `library/alpine:3.21`, `docker.io/library/alpine:latest`, `ghcr.io/o/r:v1`, `debian:12`, `ubuntu`, digest `@sha256:…` | clean `:registry :repo :tag` | partial (only a few in wizard_smoke) |
| `with-tag` swaps tag, keeps registry/repo + `library/` shorthand | `with-tag "alpine:3.20" "3.21"` = `alpine:3.21`; `with-tag "ghcr.io/o/r:v1" "v2"` = `ghcr.io/o/r:v2` | **untested** |
| `tag-rank` sorts `latest, edge, 3.x desc, rest` | exact ordering | covered |
| `tag-rank` handles `3.10` vs `3.9` (numeric, not lexicographic) | `3.10` before `3.9` | **untested** (regex captures `3.(\d+)` → `Long/parseLong`, but `3.10` → "3.10" matches `3.\(\d+\)`? edge case) |
| `load-tags!` no-op when `:status = :loading` | no double-fetch | **untested** |

### 4.3 `display.clj` (pure geometry)

| Spec | Contract | Status |
|------|----------|--------|
| `fit-viewport` letterboxes (wider window) / pillarboxes (taller) | exact `[x y vw vh]` for a matrix of `(fw,fh,aw,ah)` | **untested** |
| `fit-viewport` returns nil on any non-positive dim | nil | **untested** |
| `unmap-pointer` is the exact inverse of `fit-viewport` | round-trips within the letterbox; nil outside | **untested** |
| `unmap-pointer` clamps to `[0, fw-1] × [0, fh-1]` | clamp bounds | **untested** |
| aspect-ratio preservation for the 3 card defaults (640×480, 1280×720) | no distortion | **untested** |

### 4.4 `vm.clj`

| Spec | Contract | Status |
|------|----------|--------|
| `weave!` throws on unknown card-id | carries `:known` | **untested** |
| `weave-card!` seeds `:queued` synchronously, returns id immediately | entry shape complete | partial |
| `cut!` clears `focus` only when it was the cut id | focus invariant | **untested** |
| `cut!` on a booting warp (no `:vm`) drops the entry, shuttle unwinds | no leak | **untested** |
| `publish-vm!` refuses after `shutdown!` emptied the warp | atomic publish-or-stop | **untested** (critical correctness) |
| `shutdown!` returns `:shutdown`, empties `warp` + `focus`, waits shuttles | clean teardown | **untested** |
| `restore-snapshot!` fails fast on missing snapshot without mutating state | throw + no `:state` key | covered (snapshot_smoke) |
| `stamp!`/`snapshot!`/`delete-snapshot!`/`snapshots` nil-safe with no VM | `[]`/`nil` | covered (snapshot_smoke) |

### 4.5 `library.clj`

| Spec | Contract | Status |
|------|----------|--------|
| `save!` upserts by name, moves to front | newest-first | **untested** |
| `save!` with empty/blank name is a no-op | no `""` entry | **untested** |
| `remove!` drops by name | gone + persisted | **untested** |
| `read-library` migrates old `{:name :card-id}` shape | `{:name :recipe {:card-id …}}` | **untested** |
| `read-library` on missing/corrupt file → `[]` | no throw | **untested** |
| `library-path` honors `$XDG_CONFIG_HOME` | default `~/.config/hyperjay/library.edn` | **untested** |

---

## 5. BDD layer — acceptance scenarios (Given/When/Then)

User-facing behaviors, one feature per scenario. These are the *pathways* the
operator says are "broken on every user journey". Each maps to a CUI (T2) test
eventually; initially assertable at the ratom/hiccup level (T0/T1).

### Feature A — Weave a static card

```
Scenario: weave X11 desktop from the rack
  Given the bench is open and no warp is running
  When I click "+ X11 desktop" in the New frame
  Then a warp appears in the Running frame with state :booting
   And it transitions to :running without error
   And a display window opens showing the guest desktop
   And the sidebar row shows "▸ X11 desktop — running"
```

### Feature B — Focus & inspect a warp

```
Scenario: focus routes inspector + keyboard
  Given two warps are running
  When I click the second warp's row
  Then the inspector shows that warp's name/state/card-id/ip/frame
   And keyboard input routes to that warp's display window
   And the first warp is unfocused (no ▸ marker)
```

### Feature C — Interact with the desktop (mouse + keyboard)

```
Scenario: click + type inside the display window
  Given a display window is open on a running desktop
  When I click at the center of the canvas
  Then the guest receives BTN_TOUCH press + ABS_X/ABS_Y + SYN
   And release on mouse-up
  When I type a key
  Then the guest receives the matching keycode (GTK hwkeycode − 8)
```

### Feature D — Registry wizard (the "laggy" path)

```
Scenario: browse tags and weave a custom image
  Given the wizard modal is open
  When I type "alpine:3.20" in the Image entry
   And I click "Browse tags"
  Then the status becomes :loading, then :loaded
   And the tag list renders without blocking the GTK main thread
  When I select a tag
  Then the Image entry updates to that tag (registry/repo preserved)
  When I select a profile and click "Weave <image>"
  Then the modal closes and a new warp weaves and focuses

Scenario: CTA is the primary action (the "makes no sense" complaint)
  Given the wizard is open
  Then "Weave <image>" is styled as a suggested (primary) action
   And it is disabled while status = :loading
   And "Browse tags" is visually secondary
```

### Feature E — Library persistence

```
Scenario: save and re-weave across a restart
  Given a warp is focused and running
  When I name it and click Save
  Then it appears at the top of the Library frame
   And it survives a bench restart (file persisted)
  When I click the saved warp's name button
  Then a warp weaves from the saved recipe and focuses
  When I click its ✕
  Then it is removed from the library and from disk
```

### Feature F — Snapshot / restore

```
Scenario: stamp, restore, delete
  Given a running warp
  When I click "Stamp now"
  Then a timestamped snapshot is listed
  When I click Restore on it
  Then the warp re-boots from that snapshot and returns to :running
  When I click ✕ on it
  Then it is deleted and no longer listed
```

### Feature G — Failure & recovery

```
Scenario: a failed boot offers Re-weave / Discard
  Given a warp enters :failed (with an :error)
  Then the inspector shows the error text
   And offers "Re-weave" and "Discard" buttons
  When I click "Re-weave"
  Then a fresh warp weaves from the same card and focuses
```

### Feature H — Shutdown

```
Scenario: closing the bench cuts every VM
  Given N warps are running and some are mid-boot
  When I close the bench window
  Then every display window closes
   And every live VM stops
   And the process exits (no non-daemon future lingers)
```

---

## 6. PTD layer — property & path/transition coverage

**PTD = Property + Transition-Driven testing** — the invariants and state-machine
transitions that the per-feature BDD scenarios don't explicitly pin down.

### 6.1 Property invariants (hold for *any* input)

| Invariant | Property | Rig |
|-----------|----------|-----|
| P1 | `fit-viewport` output is always ≤ `(aw,ah)` and preserves `fw/fh` aspect to within 1px | T0 |
| P2 | `unmap-pointer ∘ (fit-viewport mapping) = identity` on the viewport interior | T0 |
| P3 | `with-tag (with-tag img a) b = with-tag img b` (idempotent tag swap) | T0 |
| P4 | `recipe->card` is a left-inverse of `(->card recipe)` for all 3 profiles × any image string | T0 |
| P5 | `save!`/`remove!` are idempotent and leave `saved` as a *set* keyed by `:name` (no dupes) | T0 |
| P6 | `tag-rank` is a total order: `(sort-by tag-rank)` is stable and deterministic | T0 |
| P7 | `send-key!`/`send-mouse-event!` on a nil/missing VM are safe no-ops (never throw) | T0 |
| P8 | `warp` never holds a `:state` other than `:queued/:booting/:running/:failed` | T0 (ratom watch) |
| P9 | A warp entry's `:display` is non-nil iff `:state = :running` *and* the card sets `:display` | T0 |

### 6.2 State-machine transition matrix (exhaustive)

Every legal (and illegal) transition, one row = one test:

| From | Event | To | Notes |
|------|-------|-----|-------|
| ∅ | `weave-card!` | `:queued` | entry seeded synchronously |
| `:queued` | shuttle start | `:booting` | |
| `:booting` | finish success | `:running` | `:display` set |
| `:booting` | finish throws | `:failed` | `:error` set, entry retained |
| `:booting` | `cut!` during boot | ∅ | `publish-vm!` refuses → shuttle stops VM |
| `:running` | `cut!` | ∅ | `:focus` cleared if it was this id |
| `:running` | `reboot!` | `:booting` → `:running` | display re-derived, IP changes |
| `:running` | `refresh!` | `:booting` → `:running` | same VM, desktop restarted |
| `:running` | `restore-snapshot!` | `:booting` → `:running` | VM stopped, snapshot restored, fresh boot |
| `:failed` | `weave-card!` (Re-weave) | `:queued` (new id) | old entry replaced |
| `:failed` | `cut!` (Discard) | ∅ | |
| any | `shutdown!` | ∅ | all VMs stopped, shuttles drained |
| `:running` + display | `sync!` | window open | one window per display warp |
| window open | `cut!`/`reboot!` | window closed | `sync!` reconciles |

### 6.3 Path coverage (every user journey, enumerated)

These are the 15 named pathways; **each must have at least one BDD scenario + one
T2 CUI test** before the app is "fully covered":

1. Launch → empty bench (all three empty states show correctly).
2. Weave X11 desktop → running → window opens → non-black frame.
3. Weave Wayland desktop → running → window opens → non-black frame.
4. Weave Single X11 app → `:booting` persists (known D5) → attach console works.
5. Focus a warp → inspector updates → keyboard routes.
6. Mouse click/drag in display window → touchscreen events land in-guest.
7. Keyboard type in display window → keycodes land in-guest.
8. Reboot a running warp → returns to `:running`, new IP.
9. Refresh desktop (heal) → returns to `:running`.
10. Attach console → pty opens.
11. Cut a warp → row gone, focus cleared if needed, window closed.
12. Wizard: open → type → browse → select tag → select profile → weave → dismiss.
13. Wizard: Cancel / close without weaving (no warp left behind).
14. Save to library → restart → re-weave → forget.
15. Stamp / save / restore / delete snapshots.
16. Failed boot → error shown → Re-weave / Discard.
17. Close bench → all VMs + windows shut down, process exits.

---

## 7. Coverage matrix & gaps

| Layer | Existing tests | Gaps (what to write) |
|-------|----------------|----------------------|
| TDD (unit) | wizard_smoke, snapshot_smoke | `fit-viewport`/`unmap-pointer` (4.3), `with-tag` (4.2), `library` full suite (4.5), `vm` publish/cut/shutdown invariants (4.4) |
| BDD (acceptance) | bench/modal/window mount, wizard_flow | Full A–H scenarios (§5); the five-way empty-content guidance (D9) |
| PTD (property/path) | snapshot_e2e, keyboard/mouse/desktop_input e2e | P1–P9 properties (§6.1); full transition matrix (§6.2); 17 pathways (§6.3) |
| Display correctness | frame_e2e (**FAILS**) | non-black gate for both desktop profiles |
| Input correctness | keyboard_e2e, mouse_e2e | resize/scaling (M4.5) — no `:on-resize` test exists |
| CUI chrome (T2) | — | none yet — **blocked on glimmer-cui LICENSE** (see below) |

### Blocking dependency

`glimmer-cui` ("jolt-cui") is the headless driver for deterministic chrome tests
(`click!`/`type-text!`/`screenshot!` → PNG). It is **not yet in `deps.edn`** and
**has no LICENSE**. The refactor doc's M5 milestone gates the chrome swap on
adding MIT (matching glimmer). Until then, BDD chrome scenarios assert at the
ratom/hiccup level (T0/T1), not pixel level.

---

## 8. Recommended order of attack (what to build the suite against)

1. **TDD geometry first** (cheapest, highest signal): `fit-viewport` +
   `unmap-pointer` — they underpin every mouse interaction and are currently
   untested. (Closes §4.3.)
2. **`vm` lifecycle invariants**: `publish-vm!`/`cut!`/`shutdown!` are the
   correctness-critical seams; test them before touching the UI. (Closes §4.4.)
3. **Fix black-scanout** behind `frame_e2e` (the one failing gate) — it gates
   every "see the desktop" pathway (2, 3, 5, 6).
4. **Fix the wizard** behind the new BDD scenarios D (pagination/filter for the
   tag list + `:suggested-action`/`:sensitive` CTA + don't wipe `:tags` on every
   keystroke).
5. **Add `:on-resize`** + a deterministic fit test (closes complaint #3's
   resize half; M4.5).
6. **Then** re-home the chrome onto glimmer-cui (after LICENSE) so the 17
   pathways get pixel-assertable T2 coverage.

---

*Generated by discovery only — `git status` is unchanged by this document.*
