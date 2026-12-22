# Triage → Bridge → Fix Plan

You have two apps glued together:
- **`old.jolt.hyperjay.*`** — the working GTK4 app with the real loom (`jolt.hyperjay.vm`), real GL framebuffer (`jolt.hyperjay.display`), real card catalog, real backends. This is where all the *functionality* lives.
- **`hyperjay.wire-frames.*`** — the new CUI app being attempted. It has the wireframe shells but a **stub backend**. Create does nothing because every button dispatches into the stub.

The single biggest problem is not a bug in `app.clj`; it's that **`hyperjay.wire-frames.backend` is not bridged to `jolt.hyperjay.vm`**. No amount of wizard polish will boot a VM until that bridge exists.

---

## 1. Triage of existing `.clj` files

| File | Verdict | Reason |
|---|---|---|
| `old.jolt/hyperjay/vm.clj` (**loom**) | **KEEP — core** | Complete VM lifecycle: `start-card!`, `stop!`, `reboot!`, `refresh!`, `shutdown!`, `send-key!`, `send-mouse-event!`, `snapshot!`, `restore-snapshot!`. This is the only code that actually boots anything. |
| `old.jolt/hyperjay/display.clj` | **KEEP — but replace for CUI** | Real GL framebuffer for GTK (GtkGLArea). CUI has its own canvas/GL; port the `fit-viewport`, `unmap-pointer`, and `paint` logic; drop the GTK FFI. |
| `old.jolt/hyperjay/cards.clj` | **KEEP — core** | Boot recipes: profiles → `opts` → `finish` fn. The wizard *must* call `cards/make-card`. |
| `old.jolt/hyperjay/vm/protocol.clj`, `vm/lifecycle.clj`, `vm/display.clj`, `vm/input.clj`, `vm/backend/fake.clj`, `vm/backend/jolt.clj` | **KEEP** | The IVmBackend contract, state machine, and testable fake backend. Reuse verbatim. |
| `old.jolt/hyperjay/discover.clj` + `discover/pure.clj` | **KEEP** | Finds running `jolt.microvm.runner` processes. Useful for fleet merging later. |
| `old.jolt/hyperjay/fleet.clj` | **KEEP** | Data layer (rows, filter, sort). Reusable in the new Fleet screen. |
| `old.jolt/hyperjay/schema.clj`, `routes.clj`, `surface.clj`, `icons.clj`, `library.clj` | **KEEP** | Utility + contracts. `library` gives you saved-VM persistence for free. |
| `old.jolt/hyperjay/db.clj` | **REUSE WITH EDIT** | `default-draft` shape is old (`:image "alpine:3.20"` string, no `:profile`). Needs to match the new wizard draft. |
| `old.jolt/hyperjay/events.clj` | **REUSE WITH EDIT** | `:start-vm` only allows `:stopped` → boot; needs to allow `:stopped | :failed | :error → :booting`. |
| `old.jolt/hyperjay/tokens.clj` | **REUSE WITH EDIT** | Colors don't match your CUI tokens (`:surface`, `:accent`). Map to CUI `CUI_COLOR_*`. |
| `old.jolt/hyperjay/pages.clj` | **PARTIAL** | `settings`/`server`/`usb`/`gallery` pages are reusable patterns for the new Settings screens. |
| `old.jolt/hyperjay/tbd/*` | **KEEP for tests** | The step vocabulary (`Given N vms are running`, `Then the vm count is N`, etc.) maps directly to your harness tests. |
| `old.jolt/hyperjay/cui.clj` | **KEEP if still used** | If wire-frames renders through it, keep. It registers CUI tags on glimmer-cui. |
| `old.jolt/hyperjay/wizard.clj` | **DISCARD** | Superseded by the new `create-vm` in `app.clj`. |
| `old.jolt/hyperjay/fleet_ui.clj` | **DISCARD** | Superseded by the new `fleet-home`. |
| `jolt.hyperjay` (entry) | **DISCARD** | Old entry; wire-frames `main` is the entry now. |

**Net:** the *only* thing that needs to happen is **`hyperjay.wire-frames.backend` becomes a thin adapter over `jolt.hyperjay.vm` and `jolt.hyperjay.cards`**. Everything else is polish.

---

## 2. The bridge you are missing (`hyperjay/wire_frames/backend.clj`)

This file was not in your paste, but `app.clj` requires it as `[hyperjay.wire-frames.backend :as vm]`. Every function `app.clj` calls must exist there. The functions the wizard needs are **missing**: there is no `vm/create-vm!` at all — that's why Create "does nothing" even if the click handler were wired.

Replace the stub with a real bridge:

```clojure
;; src/hyperjay/wire_frames/backend.clj
(ns hyperjay.wire-frames.backend
  (:require [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.discover :as discover]
            [glimmer.ratom :as r]))

(defonce force-stub (atom false))                ;; tests flip this on
(defn available? [] (not @force-stub))

(def vm-id :vm-1)                                 ;; default selection

;; ─── read side (also used by tests) ─────────────────────────────────────
(defn- entry->vm [id e]
  {:id       id
   :name     (:name e)
   :state    (:state e)                           ;; :queued | :booting | :running | :paused | :failed
   :mem-mib  (get-in e [:card :opts :memory-mib])
   :cpus     (get-in e [:card :opts :cpus])
   :image    (get-in e [:card :recipe :image])
   :profile  (get-in e [:card :recipe :card-id])
   :ip       (get-in e [:display :ip])
   :error    (:error e)})

(defn list-vms []
  (if (available?)
    (mapv (fn [[id e]] (entry->vm id e)) @loom/vms)
    ;; stub path — tests
    @(resolve 'hyperjay.wire-frames.stub-vm/vms)))

(defn get-vm [id] (first (filter #(= id (:id %)) (list-vms))))

;; ─── write side ─────────────────────────────────────────────────────────
(defn create-vm!
  "The missing function the wizard Create button must call.
   spec = {:name :profile :image :cpus :memory-mib :storage? :storage-mib ...}
   Returns {:id <new-id> :state :booting}. Spawns a future via start-card!."
  [{:keys [profile image cpus memory-mib name] :as spec}]
  (when-not (and profile image)
    (throw (ex-info "create-vm! needs :profile and :image" {:spec spec})))
  (let [card  (-> (cards/make-card profile image)
                  (assoc :name (or name (:name (cards/make-card profile image)))))
        card' (cond-> card
                cpus       (assoc-in [:opts :cpus] cpus)
                memory-mib (assoc-in [:opts :memory-mib] memory-mib))
        id    (loom/start-card! card')]
    {:id id :state :booting}))

(defn start-vm  [id] (loom/start!     id))
(defn stop-vm   [id] (loom/stop!      id))
(defn delete-vm [id] (loom/delete!    id))
(defn pause-vm  [id] (loom/pause!     id))
(defn resume-vm [id] (loom/resume!    id))
(defn reboot-vm [id] (loom/reboot!    id))

;; ─── display / input ────────────────────────────────────────────────────
(defn frame [id]
  (when-let [d (get-in @loom/vms [id :display])]
    {:width (:width d) :height (:height d) :path (:display-path d)}))

(defn send-key! [id code pressed?] (loom/send-key! id code pressed?))
(defn send-mouse! [id ev]          (loom/send-mouse-event! id ev))
(defn console-text [id]            "")            ;; TODO: wire to jolt-pty

;; ─── images ─────────────────────────────────────────────────────────────
(defn images []
  ;; Live mode: tag list from the current registry/repo via jolt-oci
  ;; Stub: use the real OCI refs, never "nixpkgs" or "windows-server"
  (try
    (vec cards/easy-images)
    (catch Exception _ ["alpine:3.20" "debian:bookworm-slim" "ubuntu:24.04"])))

;; ─── snapshots ──────────────────────────────────────────────────────────
(defn list-snapshots [id] (loom/snapshots id))
(defn save-snapshot! [id n] (loom/snapshot! id n))

;; ─── clipboard ──────────────────────────────────────────────────────────
(defn copy-to-clipboard! [s]
  ;; CUI: cui_copy_button or OS clipboard; stub for now
  (swap! (or (resolve 'hyperjay.wire-frames.app/nav) (atom {}))
         assoc :toast (str "Copied: " s)))
```

**Until this file exists, "Create does nothing" is unfixable in `app.clj` alone.** `app.clj` has no `vm/create-vm!` to call.

---

## 3. Immediate fixes in `src/hyperjay/wire_frames/app.clj` (line by line)

### Fix 1 — imports (line ~5, `ns` form)

Add `cards` and `loom` to requires so the wizard can build and boot:

```clojure
(ns hyperjay.wire-frames.app
  (:require [glimmer.ratom :as r]
            [hyperjay.wire-frames.backend :as vm]
            [hyperjay.wire-frames.gl :as gl]
            [hyperjay.wire-frames.screens :as stubs]
            [jolt.hyperjay.cards :as cards]          ;; ← ADD
            [jolt.hyperjay.vm :as loom]              ;; ← ADD
            [clojure.string :as str]))               ;; ← ADD
```

### Fix 2 — wizard initial state (line ~180)

```clojure
(def default-wizard
  {:name "" :image "alpine:3.20" :profile :desktop-x11
   :mode :virtualize :cpus 2 :mem-mib 2048
   :storage? true :storage-mib 2048 :storage-format :qcow2
   :share? false :shares [] :share-readonly? true
   :step 0 :creating? false :create-error nil})

(defonce wizard (r/atom default-wizard))
```

### Fix 3 — reorder steps (line ~185)

```clojure
;; was: [:basics :os :resources :image :storage :sharing :review]
(def wizard-steps
  [:basics :image :profile :resources :storage :sharing :review])
```

### Fix 4 — remove invalid image refs (line ~190)

```clojure
;; was: ["alpine:latest" "debian:bookworm" "nixpkgs" "windows-server"]
(def wizard-images
  ["alpine:3.20" "debian:bookworm-slim" "ubuntu:24.04" "ghcr.io/owner/app:v1"])
```

### Fix 5 — remove 4× `vm/images` per render (line ~195)

```clojure
(defn- wizard-image-list []
  (:images @wizard))                              ;; resolved once, stored
```

### Fix 6 — `create-vm` body: reorder cases, add profile step, remove OS step

At the top of `create-vm` (line ~205):

```clojure
(defn- create-from-wizard! []
  (let [w @wizard]
    (when (and (not (:creating? w))
               (seq (:name w))
               (:image w)
               (:profile w))
      (swap! wizard assoc :creating? true :create-error nil)
      (try
        (let [{:keys [id]} (vm/create-vm!
                             {:name       (:name w)
                              :profile    (:profile w)
                              :image      (:image w)
                              :cpus       (:cpus w)
                              :memory-mib (:mem-mib w)})]
          (swap! wizard (constantly default-wizard))     ;; reset
          (swap! nav assoc :selected-vm id :screen :display))
        (catch Exception e
          (swap! wizard assoc :creating? false
                             :create-error (or (ex-message e) (str e))))))))
```

Now the case form. **Replace `case` 1 (OS) with profile, add new case 1 for image, move others**:

```clojure
(case (:step @wizard)
  0 [:column {:gap 8}
     [:input {:id "wiz-name" :label "Name" :value (:name @wizard)
              :on-change #(swap! wizard assoc :name %)}]
     (when (str/blank? (:name @wizard))                          ;; ← conditional
       [:alert {:title "Name is required"
                :description "Pick something memorable."
                :tone :warning}])]

  ;; STEP 1 — Image picker (was step 3)
  1 [:column {:gap 8}
     [:heading {:text "Image" :level 4}]
     (let [opts (wizard-image-list)
           ix   (or (.indexOf ^java.util.List opts (:image @wizard)) 0)]
       [:select {:id "wiz-image" :label "Image"
                 :items opts :index ix
                 :on-change #(swap! wizard assoc :image (nth opts %))}])
     [:text {:text (str "OS derived from image: "
                        (name (os-from-image (:image @wizard))))}]]

  ;; STEP 2 — Profile (was step 1 as "OS")
  2 [:column {:gap 8}
     [:heading {:text "Profile" :level 4}]
     [:radio-cards {:id "wiz-profile"
                    :choices (mapv (fn [[k p]] {:title (:name p)
                                                :description (:desc p)})
                                   cards/profiles)
                    :index (.indexOf (vec (keys cards/profiles))
                                     (:profile @wizard))
                    :on-change #(swap! wizard assoc
                                       :profile (nth (vec (keys cards/profiles)) %))}]]

  ;; STEP 3 — Resources (was step 2)
  3 [:column {:gap 8}
     [:number {:id "wiz-mem" :label "Memory (MiB)" :value (:mem-mib @wizard)
               :min 512 :max 65536 :step 512
               :on-change #(swap! wizard assoc :mem-mib %)}]
     [:number {:id "wiz-cpus" :label "CPUs" :value (:cpus @wizard)
               :min 1 :max 16 :step 1
               :on-change #(swap! wizard assoc :cpus %)}]]

  ;; STEP 4 — Storage
  4 [:column {:gap 8}
     [:switch {:label "Custom disk size / format"
               :checked (:storage? @wizard)                        ;; ← BOUND
               :on-change #(swap! wizard assoc :storage? %)}]
     [:text {:text (if (:storage? @wizard)
                     "qcow2, 2048 MiB"
                     "Default disk image; created on first boot.")}]]

  ;; STEP 5 — Sharing
  5 [:column {:gap 8}
     [:switch {:label "Share with host"
               :checked (:share? @wizard)                          ;; ← BOUND
               :on-change #(swap! wizard assoc :share? %)}]
     [:checkbox {:label "Read-only"
                 :checked (:share-readonly? @wizard)               ;; ← BOUND
                 :on-change #(swap! wizard assoc :share-readonly? %)}]]

  ;; STEP 6 — Review (structured, not raw text)
  6 [:column {:gap 8}
     [:inspector {:id "wiz-review"}
      [:prop {:label "Name"    :value (:name @wizard)}]
      [:prop {:label "Image"   :value (:image @wizard)}]
      [:prop {:label "OS"      :value (name (os-from-image (:image @wizard)))}]
      [:prop {:label "Profile" :value (name (:profile @wizard))}]
      [:prop {:label "Memory"  :value (str (:mem-mib @wizard) " MiB")}]
      [:prop {:label "vCPUs"   :value (str (:cpus @wizard) " cores")}]
      [:prop {:label "Storage" :value (if (:storage? @wizard)
                                        "qcow2, 2048 MiB"
                                        "default")}]
      [:prop {:label "Shares"  :value (str (count (:shares @wizard)))}]]
     (when (:create-error @wizard)
       [:alert {:title "Could not create VM"
                :description (:create-error @wizard)
                :tone :danger}])])
```

Add the missing helper:

```clojure
(defn- os-from-image [img]
  (cond
    (str/blank? img)             :unknown
    (re-find #"(?i)windows" img) :windows
    (re-find #"(?i)macos" img)   :macos
    :else                        :linux))
```

### Fix 7 — footer: hide Next on step 6, move Create to primary slot, reset on Cancel

Replace the footer block (line ~240):

```clojure
[:row {:gap 8 :justify :end}
 (let [step (:step @wizard)
       busy (:creating? @wizard)]
   [:button {:label "Back" :variant :ghost
             :disabled (or (= 0 step) busy)
             :on-click #(swap! wizard update :step dec)}]
   (when (< step 6)
     [:button {:label "Next" :variant :primary
               :disabled (or (not (step-valid? step)) busy)
               :on-click #(swap! wizard update :step inc)}])
   (when (= step 6)
     [:confirm-button {:label (if busy "Creating…" "Create Virtual Machine")
                       :variant :primary
                       :icon (when-not busy :check)
                       :disabled (or (not (all-valid?)) busy)
                       :on-click create-from-wizard!}])
   [:button {:label "Cancel" :variant :ghost :disabled busy
             :on-click #(do (reset! wizard default-wizard)   ;; ← RESET
                            (go! :fleet-home))}])]
```

With validators:

```clojure
(defn- step-valid? [step]
  (let [w @wizard]
    (case step
      0 (not (str/blank? (:name w)))
      1 (seq (:image w))
      2 (some? (:profile w))
      3 (and (<= 1 (:cpus w) 16) (<= 128 (:mem-mib w) 65536))
      4 true 5 true
      6 (every? step-valid? (range 6)))))

(defn- all-valid? [] (step-valid? 6))
```

### Fix 8 — Cancel currently doesn't reset

At line ~245, `#(go! :fleet-home)` needs to become:

```clojure
#(do (reset! wizard default-wizard)
     (go! :fleet-home))
```

### Fix 9 — remove the stale `:confirm-button` inside the body

Delete line ~235:

```clojure
[:confirm-button {:label "Create" :variant :primary :icon :check}]
```

**That line had no `:on-click`.** It was the original "sits there" bug. `create-from-wizard!` in the footer is its replacement.

---

## 4. Fix `display-tab` so it reads the real loom frame (line ~255)

The wire-frames `display-tab` currently branches on `(:state v)` where `v` comes from the stub. Once the backend bridge is in, `v` reflects `loom/vms` — but `display-tab` still renders stub text because of:

```clojure
[:column {:gap 8 :align :center}
 [:spinner {:size 32}]
 [:text {:text "booting..."}]]
```

That's the **booting state**, so it *will* show "booting..." during a real boot. Good. The problem is the `:running` branch. Change:

```clojure
:running [:box {:width 960 :height 540}
          [:canvas-controls {:id "scanout"}
           (cond
             (gl/available?)
             (let [tex (gl/ensure-tex 1920 1080)]
               (swap! test-state assoc :renderer :gl)
               [:image {:tex tex
                        :width {:kind 1 :value 1920}
                        :height {:kind 1 :value 1080}}])

             (:frame (vm/frame (:id v)))
             [:text {:text (str "[guest frame "
                                (:width (vm/frame (:id v))) "x"
                                (:height (vm/frame (:id v))) "]")}]

             :else
             [:text {:text "[waiting for first scanout…]"}])]]
```

And add the `:paused` branch:

```clojure
:paused [:column {:gap 8 :align :center}
         [:status-tag {:label "Paused" :status :warning}]
         [:button {:label "Resume" :variant :primary
                   :on-click #(vm/resume-vm (:id v))}]
         [:button {:label "Stop" :variant :ghost
                   :on-click #(vm/stop-vm (:id v))}]]
```

And `:failed`:

```clojure
:failed [:column {:gap 8}
         [:alert {:title "Boot failed"
                  :description (or (:error v) "See logs.")
                  :tone :danger}]
         [:button {:label "Retry" :variant :primary :icon :refresh-cw
                   :on-click #(vm/start-vm (:id v))}]
         [:button {:label "View logs" :variant :ghost
                   :on-click #(swap! nav assoc :screen :logs)}]]
```

Also add `:queued` in case the future hasn't started:

```clojure
:queued [:column {:gap 8 :align :center}
         [:spinner {:size 32}]
         [:text {:text "queued…"}]]
```

---

## 5. Fix `fleet-home` so the sidebar shows real VMs (line ~145)

`sidebar` (line ~65) has a hardcoded nav. The fleet list shown in `fleet-home` reads `(vm/list-vms)`, which is fine once bridged. But the sidebar doesn't list VM rows. Add after the `Home`/`Create VM` nav items:

```clojure
(let [vms (vm/list-vms)]
  (when (seq vms)
    [:nav-section {:title "Virtual Machines"}]
    (for [v vms]
      ^{:key (:id v)}
      [:nav-item {:label (:name v)
                  :icon  (case (:state v)
                           :running :play :booting :loader
                           :paused :pause :failed :alert-triangle
                           :square)
                  :selected (= (:id v) (:selected-vm @nav))
                  :on-click #(do (swap! nav assoc :selected-vm (:id v) :screen :display))}])))
```

---

## 6. Epics and tasks for `harness.db`

Add to `harness.db`:

### EPIC-0 — Bridge wire-frames to the loom
**Depends on:** nothing
**Blocks:** everything

| ID | Module | Title | Files | Deliverable |
|---|---|---|---|---|
| T-BRIDGE-001 | `hyperjay.wire-frames.backend` | Implement `create-vm!` calling `cards/make-card` + `loom/start-card!` | `src/hyperjay/wire_frames/backend.clj` | Returns `{:id :state}` |
| T-BRIDGE-002 | `hyperjay.wire-frames.backend` | Implement `list-vms`/`get-vm` from `@loom/vms` with `:mem-mib`, `:cpus`, `:ip` projection | same | shape matches `vm-row` table |
| T-BRIDGE-003 | `hyperjay.wire-frames.backend` | `start-vm`/`stop-vm`/`pause-vm`/`resume-vm`/`reboot-vm`/`delete-vm` delegate to loom | same | one-liners |
| T-BRIDGE-004 | `hyperjay.wire-frames.backend` | `send-key!` / `send-mouse!` / `frame` delegate to loom | same | display + input live |

**Gate:** `bridge-create-boots-real-vm` — call `(vm/create-vm! {:profile :desktop-x11 :image "alpine:3.20"})` and poll `@loom/vms` until a `:running` state appears (fake backend, then live).

### EPIC-1 — Fix Create so it boots and routes
**Depends on:** EPIC-0

| ID | Module | Title | File+line | Action |
|---|---|---|---|---|
| T-WIZ-CREATE-001 | `hyperjay.wire-frames.app` | Add `create-from-wizard!` calling `vm/create-vm!` | `app.clj` ~L205 | Add function from §3 Fix 6 |
| T-WIZ-CREATE-002 | same | Wire `:confirm-button :on-click` to `create-from-wizard!` | `app.clj` ~L235 → move to footer | Delete the orphan `:confirm-button` |
| T-WIZ-CREATE-003 | same | Add `default-wizard` + `:profile :desktop-x11` | `app.clj` ~L180 | Replace `defonce wizard` |
| T-WIZ-CREATE-004 | same | Route to `:display` on successful create | inside `create-from-wizard!` | `(swap! nav assoc :selected-vm id :screen :display)` |

**Gates:**
```
gate: create-click-calls-backend        evidence: click Create → vm/create-vm! called once
gate: create-adds-vm-to-fleet           evidence: post-create, (count (vm/list-vms)) = pre+1
gate: create-routes-to-display          evidence: post-create, (:screen @nav) = :display
gate: create-selects-new-vm             evidence: (:selected-vm @nav) = new id
```

### EPIC-2 — Reorder wizard steps (image before profile, drop OS-as-step)
**Depends on:** EPIC-1

| ID | Module | Title | Action |
|---|---|---|---|
| T-WIZ-STEPS-001 | `app.clj` | `wizard-steps` → `[:basics :image :profile :resources :storage :sharing :review]` | L~185 |
| T-WIZ-STEPS-002 | `app.clj` | Remove step 1 OS radio-cards; add step 2 profile radio-cards from `cards/profiles` | L~220 |
| T-WIZ-STEPS-003 | `app.clj` | Add `os-from-image` helper; derive OS from `:image` in review | L~200 |
| T-WIZ-STEPS-004 | `app.clj` | Conditional alert on step 0 only when `(str/blank? (:name @wizard))` | L~215 |

### EPIC-3 — Footer semantics
| ID | Module | Title | Action |
|---|---|---|---|
| T-WIZ-FOOTER-001 | `app.clj` | Hide Next on step 6 (`(when (< step 6) ...)`) | L~245 |
| T-WIZ-FOOTER-002 | `app.clj` | Move Create to footer primary slot | L~235→L~245 |
| T-WIZ-FOOTER-003 | `app.clj` | Cancel resets `@wizard` to `default-wizard` | L~245 |
| T-WIZ-FOOTER-004 | `app.clj` | Add `step-valid?` + `all-valid?`; disable Next/Create accordingly | new helpers |

### EPIC-4 — Structured review screen
| ID | Module | Title | Action |
|---|---|---|---|
| T-WIZ-REVIEW-001 | `app.clj` | Replace raw `[:text {:text (str "name " ...)}]` with `[:inspector ...]` + `[:prop ...]` rows including units | L~230 |
| T-WIZ-REVIEW-002 | `app.clj` | Surface `:create-error` alert in review body | add block |

### EPIC-5 — Switch/checkbox binding
| ID | Module | Title | Action |
|---|---|---|---|
| T-WIZ-BIND-001 | `app.clj` | Add `:checked (:storage? @wizard)` to storage switch | L~225 |
| T-WIZ-BIND-002 | `app.clj` | Add `:checked (:share? @wizard)` to sharing switch | L~230 |
| T-WIZ-BIND-003 | `app.clj` | Add `:checked` + `:on-change` to `Read-only` checkbox | L~230 |

### EPIC-6 — Display tab reads real frames
**Depends on:** EPIC-0

| ID | Module | Title | Action |
|---|---|---|---|
| T-DISP-001 | `app.clj` | Add `:queued`, `:paused`, `:failed` phases to `display-tab` case | L~255 |
| T-DISP-002 | `app.clj` | Running branch reads `(vm/frame (:id v))`; renders `<image tex=...>` if GL or placeholder text with real dimensions | L~270 |
| T-DISP-003 | `hyperjay.wire-frames.gl` | Wire `gl/ensure-tex` to accept frames from loom's `:display-path` PPM | new module |
| T-DISP-004 | `app.clj` | Input capture keyboard/mouse wiring | later |

### EPIC-7 — Sidebar integration
| ID | Module | Title | Action |
|---|---|---|---|
| T-SIDE-001 | `app.clj` | Render actual VM list in sidebar with state icons | L~65 |
| T-SIDE-002 | `app.clj` | Clicking a VM sets `:selected-vm` and routes to `:display` | L~65 |
| T-SIDE-003 | `app.clj` | Remove `:os`/`:profile`/`:image` from `wizard-images`; only valid refs | L~190 |

### EPIC-8 — Tests (BDD-style names, append to harness.db)

**Create boots and transitions (fake backend first):**
```
create-from-wizard-dispatches-vm-create
create-from-wizard-routes-to-display
create-from-wizard-resets-draft
create-double-submit-ignored
create-with-blank-name-blocked
create-with-no-image-blocked
create-with-no-profile-blocked
create-error-stays-on-review
create-error-shows-alert
```

**Wizard shape:**
```
wizard-step-order-image-before-profile
wizard-step-1-uses-image-select-not-radio-cards
wizard-os-derived-from-image
wizard-alert-only-when-name-blank
wizard-next-disabled-step-0-blank-name
wizard-next-hidden-on-step-6
wizard-create-in-footer-primary
wizard-cancel-resets-draft
wizard-switch-storage-checked-bound
wizard-switch-sharing-checked-bound
wizard-checkbox-readonly-checked-bound
wizard-review-inspector-has-props
wizard-review-shows-units
```

**Bridge (against the fake backend):**
```
bridge-create-vm-adds-entry-to-loom-vms
bridge-create-vm-returns-id-and-booting-state
bridge-list-vms-projects-name-state-mem-cpus-ip
bridge-start-vm-from-stopped-succeeds
bridge-start-vm-from-running-rejected
bridge-stop-vm-removes-entry
bridge-frame-returns-nil-until-display-ready
bridge-send-key-increments-input-activity
```

**End-to-end (fake):**
```
e2e-create-click-to-running-via-fake-backend
e2e-create-click-to-scanout-via-fake-backend
e2e-create-click-to-display-tab-visible-spinner
```

**End-to-end (live jolt-microvm, optional smoke):**
```
e2e-live-boot-alpine-3.20-to-running
e2e-live-scanout-frame-arrives-within-30s
```

---

## 7. Order of operations (for the agent to execute in sequence)

1. **Create `hyperjay/wire_frames/backend.clj`** per §2. This is the entire unlock.
2. **Run `bridge-create-vm-adds-entry-to-loom-vms`** — proof the backend works.
3. **Apply Fix 6 (§3)** — add `create-from-wizard!` to `app.clj`.
4. **Apply Fix 7 (§3)** — footer: hide Next, wire Create, reset Cancel.
5. **Apply Fix 2/3/4/5** — state shape, step order, valid images, cached list.
6. **Apply Fix 8** — reorder case bodies with profile step, remove OS radio-cards.
7. **Apply Fix 9** — delete orphan `:confirm-button` in body.
8. **Apply EPIC-6** — display-tab phases, real frame reading.
9. **Apply EPIC-7** — sidebar real VMs.
10. **Write tests**, then run against fake backend, then jolt live.

---

## 8. One critical thing to verify before starting

The `:alert` in step 0 is *always* rendered today:

```clojure
[:alert {:title "Name is required" :description "Pick something memorable." :tone :warning}]
```

In your earlier screenshot, the "Name" step had no such visible warning until the field was blank. The wire-frames version regressed to always-on. **Fix `(when (str/blank? (:name @wizard)) ...)` before anything else in step 0.** It's cheap and it stops the wizard from looking broken on entry.

---

## 9. What you can safely ignore for now

- `old.jolt.hyperjay.wizard` (the old GTK wizard) — superseded, do not port.
- `old.jolt.hyperjay.fleet_ui` — superseded by `fleet-home`.
- `old.jolt.hyperjay.pages` (settings/gallery/server/usb pages) — the new wire-frame settings/sandboxes/flake-builder screens replace them; keep `pages` only as a reference for tab layout.
- `old.jolt.hyperjay.tbd/*` — the *test names* are useful vocabulary, but they exercise the old UI. Rewrite for the new wire-frames screens using the same names.
- `old.jolt.hyperjay.display` — this is GTK-only. Do **not** call it from the CUI app. Its `fit-viewport` and `unmap-pointer` are pure functions worth copying to `hyperjay.wire-frames.gl`.

---

**Bottom line:** the wizard is fixable with about 60 lines of edits in `app.clj`, but only after `hyperjay.wire-frames.backend` actually calls `jolt.hyperjay.vm/start-card!`. Add the bridge first (T-BRIDGE-001 through 004), then the wizard fixes fall into place as the natural consequence of the button finally having a `:on-click` to call.
