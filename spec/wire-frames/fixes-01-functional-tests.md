# Diagnosing jolt-ui-test for CUI functional testing

You built a solid test framework — adapters, protocols, plan/runner/assert/wait, reports, screen model. What you don't have is the **last 20% that actually makes hyperjay's CUI testable**. The infrastructure is there; the hyperjay-specific wiring and the headless selector support are not.

This detour is really about four things:

1. **The headless adapter can't select or read rendered widgets** — so no manifest can assert anything about the CUI.
2. **Hyperjay never registers its views or state** — so the headless adapter has nothing to mount or query.
3. **No wait-until-state helper** — so async boot transitions can't be polled.
4. **No operator cookbook** — so the agent doesn't know how to write a new case.

Below: exactly what's missing, the code to add, and a cookbook.

---

## 1. Critical gaps (ranked by impact)

### G1 — `headless.clj` cannot select or read widgets by target

`perform` only handles `:press`, `:type`, `:mouse-move`, `:mouse-click`, `:drag`, `:scroll`, `:screenshot`. There is **no `:click`** verb, **no `:fill`**, and no `:select`. `read` only supports `:state`, `:screenshot`, `:pixel` — no `:text`, `:visible`, `:count`, `:value`, `:attr`. So a manifest can drive keyboard and mouse but cannot:

- click a button by label (`:click {:target {:text "Create Virtual Machine"}}`)
- fill an input (`:fill {:target {:test-id :wiz-name} :text "asdf"}`)
- assert a label says "Review" (`:expect :text {:target {:text "Review"} :value "Review"}`)
- assert a button is present (`:expect :visible {:target {:text "Next"}}`)
- assert a button is gone (`:expect :hidden {:target {:text "Next"}}`)

Every wizard test the agent needs to write depends on these. This is **the** blocking gap.

### G2 — Nothing registers hyperjay's views or states with the headless adapter

`headless.clj` has `view-registry` and `state-registry` and throws `headless: unknown view :hyperjay/bench — register it with register-view!` unless the app populated them. Nothing in hyperjay does. Even if `headless_test.clj` were run, it would fail immediately.

There is no `hyperjay_ui_test.clj`, no `register!` call, no manifest. The tests exist as infrastructure without a subject.

### G3 — No `wait-until-state`

`wait.clj` supports `:wait-for` (predicate) and `:wait-until` (poll fn). But a manifest can't write "wait until VM state = `:running`" without a wrapper. The pattern the agent needs is:

```clojure
{:wait :wait-until-state :path [:vm :state] :value :running :timeout-ms 15000}
```

That doesn't exist. `StateProvider/watch-state` exists in `protocol.clj` but the runner never uses it.

### G4 — The `headless` adapter has bugs

Three concrete bugs (all in `src/ui_test/adapters/headless.clj`):

- **Line ~63**: `:size (or (get-in ctx [:size 1]) 1080) :height (or (get-in ctx [:size 0]) 680)` — `[:size 1]` is width, `[:size 0]` is height. Swapped if the caller passes `[w h]`. Standard is `[w h]`; also the default 1080×680 is fine but the indexing is wrong.
- **`resolve-state` line ~31**: `(ex-info (str "headless: no state for " k) {:view k})` — the ex-data key should be `:view` because that's the key that was looked up, but the fn takes `k` which is the *view* keyword. The error message is right; the data key is right; but this is confusing when a state-fn is registered under a different key than the view. Better: separate `state-fns` keyed by view keyword, or unify.
- **`resolve-view`** throws when unknown; good. But `start` returns `(assoc ctx :ui s)` after `(when-let [v (:view ctx)] (h/mount! s (resolve-view v)))`. If `:view` is nil, the session starts but nothing is mounted; `:screenshot` will capture an empty window and every read will fail with cryptic messages. Should require `:view` or error explicitly.

### G5 — `pixel-diff` slurps binary PNGs

```clojure
(defn pixel-diff [a b _tol]
  (if (= (slurp a) (slurp b)) 0 1))
```

`slurp` reads text; PNG is binary. On JVM the decoder throws. Use:

```clojure
(defn pixel-diff [a b _tol]
  (let [read-all (fn [p]
                   (let [f (java.io.File. p)
                         buf (byte-array (.length f))]
                     (with-open [is (java.io.FileInputStream. f)]
                       (.read is buf))
                     buf))]
    (if (java.util.Arrays/equals (read-all a) (read-all b)) 0 1)))
```

### G6 — `steps.clj` references deleted namespaces

```
[#"Then the create wizard offers Virtualize and Emulate" ...]
  (let [s (pr-str (jolt.hyperjay.wizard/wizard-dialog))]
```

`jolt.hyperjay.wizard` is gone (superseded by `wire-frames.app`). `jolt.hyperjay.ui/inspector` is also gone. The BDD step file is stale; every `jolt.hyperjay.ui` reference should be `hyperjay.wire-frames.app`, or the steps should route through the ui_test runner instead of directly calling app fns.

### G7 — `runner.clj` runs cases serially, no harness.db integration

`runner/run-manifest` iterates `(:cases manifest)` sequentially. That's fine for smoke but slow for a wizard suite. More important: there is no bridge to `harness.db` — the run produces a `:results` map that goes to `report.clj`, but nothing writes test outcomes into the Faraday ledger. Given the user's earlier discipline, every case pass should produce a Faraday log row.

### G8 — No manifest exists

The framework assumes a manifest at `test/fixtures/hyperjay.edn`, but the file isn't in the paste. Every test path in `steps.clj` will fail on `(io/reader "test/fixtures/hyperjay.edn")` until it exists.

---

## 2. The load-bearing fix: extend `headless.clj`

Add selector-driven verbs and reads. These two functions are the entire unlock.

### 2.1 Add a hiccup tree walker and node lookup

```clojure
;; append to src/ui_test/adapters/headless.clj

(defn- hiccup-nodes
  "Depth-first seq of every hiccup vector under tree.
   A node is [tag props children] where props may be absent."
  [tree]
  (cond
    (and (vector? tree) (keyword? (first tree)))
    (let [[tag & rst] tree
          [props children] (if (map? (first rst))
                             [(first rst) (rest rst)]
                             [{} rst])]
      (cons {:tag tag :props props :children (vec children)}
            (mapcat hiccup-nodes children)))
    (coll? tree) (mapcat hiccup-nodes tree)
    :else nil))

(defn- node-text
  "Visible text of a node: its :text/:label prop or concatenation of child text."
  [{:keys [props children]}]
  (or (:text props)
      (:label props)
      (when (seq children)
        (apply str (keep (fn [c]
                           (cond
                             (string? c) c
                             (vector? c) (node-text (first (filter #(= (first %) (first c))
                                                                    (hiccup-nodes [c]))))
                             :else nil))
                         children)))))

(defn- match-node?
  "Does node satisfy selector sel {:tag :text :label :test-id :role :index ...}?"
  [node sel]
  (and (or (nil? (:tag sel)) (= (:tag sel) (:tag node)))
       (or (nil? (:text sel)) (= (:text sel) (node-text node)))
       (or (nil? (:label sel)) (= (:label sel) (:text (:props node))))
       (or (nil? (:test-id sel)) (= (:test-id sel) (:test-id (:props node))))
       (or (nil? (:role sel)) (= (:role sel) (:role (:props node))))))

(defn- find-nodes
  "All hiccup nodes matching sel under tree."
  [tree sel]
  (filterv #(match-node? % sel) (hiccup-nodes tree)))
```

### 2.2 Add the verbs

```clojure
  (perform [this ctx op]
    (let [s     (:ui ctx)
          tree  (:tree ctx)                 ;; hiccup captured at mount
          verb  (:verb op)
          sel   (:target op)]
      (case verb
        :spawn nil
        :press (h/key! s (:key op))
        :type  (h/type-text! s (:text op))

        ;; NEW: click by selector
        :click
        (let [nodes (find-nodes tree sel)
              n (first nodes)]
          (when (nil? n)
            (throw (ex-info (str "headless: no node matches " (pr-str sel))
                            {:verb :click :target sel :count 0})))
          (when (> (count nodes) 1)
            (throw (ex-info (str "headless: ambiguous click target " (pr-str sel))
                            {:verb :click :target sel
                             :candidates (mapv #(select-keys (:props %) [:test-id :text :label])
                                               nodes)})))
          (when-let [f (:on-click (:props n))]
            (f))
          nil)

        ;; NEW: fill (replace value + fire on-change)
        :fill
        (let [n (first (find-nodes tree sel))]
          (when (nil? n)
            (throw (ex-info (str "headless: no node matches " (pr-str sel))
                            {:verb :fill :target sel})))
          (when-let [f (:on-change (:props n))]
            (f (:text op)))
          nil)

        :mouse-move (h/move! s [(:x op) (:y op)])
        :mouse-click (h/click! s {:x (:x op) :y (:y op) :w 1 :h 1})
        :drag (h/drag! s [(:x op) (:y op)] [(:x2 op) (:y2 op)])
        :scroll (h/scroll! s [(:x op) (:y op)] (:dy op))
        :screenshot (when-let [path (:path op)]
                      (h/step! s 6)
                      (h/screenshot! s path)
                      (swap! state assoc :shot path))
        (throw (ex-info (str "headless: unknown verb " verb) {:verb verb})))
      {:ok true}))
```

Note `:tree` needs to be captured in `start`. Add:

```clojure
  (start [this ctx]
    (let [v     (:view ctx)
          view  (resolve-view v)
          s (h/open {:width  (or (first (:size ctx)) 1080)
                     :height (or (second (:size ctx)) 680)
                     :theme  :dark})]
      (h/mount! s view)
      (assoc ctx :ui s :tree view :view v)))
```

Wait — `view` is a *fn* registered in the registry; call it to get hiccup, then `(h/mount! s view-hiccup)`. The `:tree` is the raw hiccup for `find-nodes`. But if the view re-renders (ratom changes) the tree is stale. For now, capture the tree at mount and re-fetch by calling the view fn again on each `find-nodes` — since views are pure-of-state (they read from ratoms), re-invoking gives fresh hiccup:

```clojure
(defn- current-tree [ctx]
  (when-let [v (:view ctx)]
    ((resolve-view v))))
```

Use `(current-tree ctx)` inside `find-nodes`.

### 2.3 Add the reads

```clojure
  (read [this ctx query]
    (let [tree (current-tree ctx)
          sel  (:target query)]
      (case (:what query)
        :state ((resolve-state (:view ctx)) (:path query))
        :screenshot (when-let [path (or (:path query) (:value query))]
                      (h/step! (:ui ctx) 6)
                      (h/screenshot! (:ui ctx) path)
                      path)
        :pixel (h/pixel-at (:ui ctx) (:x query) (:y query))

        ;; NEW: selector-based reads
        :visible
        (when-let [n (first (find-nodes tree sel))]
          (node-text n))

        :text
        (when-let [n (first (find-nodes tree sel))]
          (node-text n))

        :value
        (when-let [n (first (find-nodes tree sel))]
          (:value (:props n)))

        :count
        (count (find-nodes tree sel))

        :attr
        (when-let [n (first (find-nodes tree sel))]
          (get (:props n) (:attr query)))

        :stdout ""
        (throw (ex-info (str "headless: unknown read " (:what query)) {:what (:what query)})))))
```

Now manifests can write:

```clojure
{:do :click :target {:text "Create Virtual Machine"}}
{:expect :visible :target {:text "Review"}}
{:expect :text :target {:text "Name"} :value "Name"}
{:expect :hidden :target {:text "Next"}}
{:expect :count :target {:tag :input} :value 3}
```

### 2.4 Fix the size bug and `pixel-diff`

```clojure
;; start, was: :width (get-in ctx [:size 1])  :height (get-in ctx [:size 0])
;; now:
:width  (or (first (:size ctx)) 1080)
:height (or (second (:size ctx)) 680)
```

```clojure
;; assert.clj
(defn pixel-diff [a b _tol]
  (let [rb (fn [p]
             (let [f (java.io.File. p)
                   buf (byte-array (.length f))]
               (with-open [is (java.io.FileInputStream. f)]
                 (.read is buf))
               buf))]
    (if (java.util.Arrays/equals (rb a) (rb b)) 0 1)))
```

---

## 3. The hyperjay bridge — new file `src/hyperjay_ui_test.clj`

This is the file the agent keeps missing. It tells `ui_test` how to find hyperjay's views and state.

```clojure
;; src/hyperjay_ui_test.clj
(ns hyperjay-ui-test
  "Registers hyperjay's CUI views and state with the ui_test headless adapter.
   Require this namespace before running any hyperjay manifest; or run
   `jolt -m ui_test.cli run --manifest test/fixtures/hyperjay.edn --register hyperjay-ui-test`."
  (:require [ui_test.adapters.headless :as h]
            [hyperjay.wire-frames.app :as app]))

;; ─── views (mounted by the headless adapter) ─────────────────────────────
;; Each view is a zero-arg fn returning hiccup. When the view re-renders on
;; ratom change, ui_test's `current-tree` re-invokes it and gets fresh
;; hiccup — so a manifest can assert post-click state without any extra
;; plumbing.

(defn- with-shell [body]
  [app/app-shell body])

(h/register-view! :hyperjay/app        #(with-shell [app/fleet-home]))
(h/register-view! :hyperjay/fleet      #(with-shell [app/fleet-home]))
(h/register-view! :hyperjay/create-vm  #(with-shell [app/create-vm]))
(h/register-view! :hyperjay/display    #(with-shell [app/display-tab]))
(h/register-view! :hyperjay/console    #(with-shell [app/console-tab]))
(h/register-view! :hyperjay/inspector  #(with-shell [app/inspector-tab]))
(h/register-view! :hyperjay/snapshots  #(with-shell [app/snapshots-tab]))
(h/register-view! :hyperjay/settings   #(with-shell [app/settings]))

;; ─── state accessors ─────────────────────────────────────────────────────
;; :expect :state and :wait :wait-until-state both walk this via a path
;; vector. Give the full read-able surface here — the runner will call
;; (state-fn path) with e.g. [:nav :screen] or [:wizard :step].

(defn- hyperjay-state [path]
  (let [n @app/nav
        w @app/wizard]
    (case (first path)
      :nav     (get-in n (rest path))
      :wizard  (get-in w (rest path))
      :screen  (:screen n)
      :step    (:step w)
      :name    (:name w)
      :image   (:image w)
      :profile (:profile w)
      nil)))

(h/register-state! :hyperjay/app        hyperjay-state)
(h/register-state! :hyperjay/fleet      hyperjay-state)
(h/register-state! :hyperjay/create-vm  hyperjay-state)
(h/register-state! :hyperjay/display    hyperjay-state)

;; ─── resets (called between manifest cases by the harness) ───────────────
(defn reset! []
  (reset! app/nav {:screen :fleet-home :selected-vm nil :wizard-step 0
                   :palette-open? false :settings-section :general :toast nil})
  (reset! app/wizard {:name "" :os :linux :mem-mib 2048 :cpus 2
                      :image "alpine:latest" :storage? true :share? false :step 0}))

;; Alias exposed to the CLI's --register flag.
(def install! hyperjay-ui-test)
```

To wire it into the CLI without a manual flag, add a default-require in `cli.clj` when `--adapter :headless` is used:

```clojure
;; cli.clj — adapter-factory, before returning headless:
:headless (fn [case]
            (when-let [r (:register case)] (require (symbol r)))
            (h/new-headless))
```

Or simpler: in `headless.clj`'s `resolve-view`, if the view keyword is unknown, try to auto-require by convention:

```clojure
(defn- try-autoregister [k]
  (when (= "hyperjay" (namespace k))
    (try (require 'hyperjay-ui-test) (catch Throwable _ nil))))

(defn resolve-view [k]
  (or (@view-registry k)
      (try-autoregister k)
      (@view-registry k)
      (throw (ex-info (str "headless: unknown view " k) {:view k}))))
```

That means the manifest never needs `--register` for hyperjay tests.

---

## 4. Add `wait-until-state`

Two files: `wait.clj` and `runner.clj`.

```clojure
;; wait.clj — append
(defn wait-until-state
  "Poll state at path until it equals expected, or timeout.
   ctx supplies :state-fn (fn [path] -> value); runner binds this."
  [ctx path expected & [step]]
  (let [{:keys [timeout-ms interval-ms]} (cfg step)
        t0 (System/currentTimeMillis)
        state-fn (:state-fn ctx)]
    (when-not state-fn
      (throw (ex-info "wait-until-state: ctx has no :state-fn"
                      {:path path})))
    (loop []
      (let [v (state-fn path)]
        (cond
          (= expected v) :passed
          (> (- (System/currentTimeMillis) t0) timeout-ms)
          (throw (ex-info (str "wait-until-state timed out at " (pr-str path))
                          {:path path :expected expected :actual v
                           :timeout-ms timeout-ms}))
          :else (do (Thread/sleep interval-ms) (recur)))))))

(defn wait
  [adapter ctx step]
  (case (:wait step)
    :wait-idle       :passed
    :wait-for        (wait-for (:predicate step) step)
    :wait-until      (wait-until (:fn step) step)
    :wait-until-state (wait-until-state ctx (:path step) (:value step) step)
    (throw (ex-info (str "unknown wait " (:wait step)) {:wait (:wait step)}))))
```

`runner.clj` needs to supply `:state-fn` in ctx. The simplest path: each adapter that has state also exposes a `:state-fn` in ctx during `start`. For headless:

```clojure
;; headless.clj — start
(assoc ctx :ui s :tree view :view v
       :state-fn (fn [path] ((resolve-state v) path)))
```

Then any manifest can write:

```clojure
{:do :click :target {:text "Create Virtual Machine"}}
{:wait :wait-until-state :path [:nav :screen] :value :display :timeout-ms 2000}
{:expect :state :path [:screen] :value :display}
```

This is the specific pattern the wizard needs to assert that clicking Create transitions to `:display`.

---

## 5. The cookbook — how-tos for the agent

This is what the paste is missing. Add `docs/ui-test-cookbook.md`:

### 5.1 How to write a new CUI functional case

A case is a `{:name :surface :steps [...]}` map in a manifest EDN file. Each step is `{:do ...}`, `{:expect ...}`, or `{:wait ...}`.

**Minimal case:**

```clojure
{:name    "fleet-empty-state-visible"
 :surface :headless
 :view    :hyperjay/fleet
 :steps
 [{:expect :text :target {:text "No virtual machines yet"} :value "No virtual machines yet"}
  {:expect :visible :target {:text "Create Virtual Machine"}}]}
```

**Field meanings:**
- `:surface` — `:headless` for hyperjay CUI, `:fake` for pure-logic tests
- `:view` — which registered view to mount (defaults to the case's own view)
- `:steps` — ordered list

### 5.2 How to drive a button click

The button's `:label` prop becomes its visible text; use that as the selector. For a button rendered as `[:button {:label "Create Virtual Machine" :on-click f}]`:

```clojure
{:do :click :target {:text "Create Virtual Machine"}}
```

If two buttons share the same label (e.g., one in header, one in footer), use `:test-id`:

```clojure
{:do :click :target {:test-id :wizard-create}}
```

which requires the button to carry `:test-id` in its props. **Rule: every button that a manifest needs to click must have a `:test-id` prop.** Add them in `app.clj`.

### 5.3 How to fill an input

```clojure
{:do :fill :target {:test-id :wiz-name} :text "asdf"}
```

This invokes the input's `:on-change` with `"asdf"`. So `[:input {:id "wiz-name" :on-change #(swap! wizard assoc :name %)}]` will update the wizard atom. The runner doesn't need to know about the atom.

### 5.4 How to assert state after a click

If the app's atom is exposed via `state-registry` (see §3), manifests can assert directly:

```clojure
{:do :click :target {:test-id :wiz-next}}
{:expect :state :path [:step] :value 1}
```

Note `:path [:step]` — the state-fn for `:hyperjay/create-vm` returns `(:step @app/wizard)` for the top-level `:step` key. See `hyperjay-state` in §3.

### 5.5 How to wait for async transitions

Boot transitions from `:booting` → `:running` happen over seconds. `:wait-until-state` polls:

```clojure
{:do :click :target {:test-id :wizard-create}}
{:wait :wait-until-state :path [:nav :screen] :value :display :timeout-ms 2000}
{:wait :wait-until-state :path [:screen] :value :display :timeout-ms 2000}
{:expect :visible :target {:text "Starting jolt-microvm"}}
```

For fake-backend tests, the transition is synchronous — skip the wait. For live tests, keep it.

### 5.6 How to run a manifest

```bash
jolt -m ui_test.cli run --manifest test/fixtures/hyperjay.edn --adapter headless --profile ci
```

Or filtered to one case:

```bash
jolt -m ui_test.cli run --manifest test/fixtures/hyperjay.edn --adapter headless --filter "wizard-step-2"
```

Or list cases:

```bash
jolt -m ui_test.cli list --manifest test/fixtures/hyperjay.edn
```

### 5.7 How to read failures

`report.clj`'s console output emits:

```
wizard-step-2-uses-combobox [headless] failed — expect-visible failed: expected true got false
```

The map in `report/console` carries `{:expect :visible :expected true :actual false :step {...}}`. In `--reporter edn` mode the full step map is preserved. For the specific step that failed, look at:

```clojure
(:actual (ex-data exception))
(:step (ex-data exception))
```

If `:actual` is nil on an `:expect :text`, the selector matched nothing — the button or label isn't in the tree. Check the `:target` selector shape.

### 5.8 How to add a new selector kind

`selector.clj` accepts `:role :name :text :css :test-id :object-name :contains :region :cell :line :path :index`. If you need `:test-id` to match a CSS-style attribute (e.g. `#id`), it's already there. If you need a new kind (e.g. `:data-attr`), add it to `selector-set` in `protocol.clj` and to `match-node?` in `headless.clj`. Every adapter that claims capability `:data-attr` will then need to handle it.

### 5.9 How to test keyboard shortcuts

`:press` fires the app's `:on-press` handler (for `app.clj`'s CUI, the `nav` atom doesn't have a shortcut handler — `:press` verbs need to be wired in the app). For hyperjay, the shortcuts live in `cui.clj` (if any) or in the app's global key handler. If there isn't one:

```clojure
;; add to app.clj
(defn- on-global-key [k]
  (case k
    :ctrl-k (swap! nav assoc :palette-open? true)
    :ctrl-n (go! :create-vm)
    nil))
```

Then a manifest asserts:

```clojure
{:do :press :key :ctrl-k}
{:expect :state :path [:nav :palette-open?] :value true}
```

`:press` reaches `h/key!`, which must dispatch to `on-global-key`. That's a wiring task.

### 5.10 How to test pixel output

```clojure
{:do :screenshot :path "/tmp/wizard-step-2.png"}
{:expect :pixel-match :value "test/golden/wizard-step-2.png" :tolerance 0}
```

`pixel-diff` compares bytes; a mismatch throws. Generate goldens with:

```bash
jolt -m ui_test.cli run --manifest test/fixtures/hyperjay.edn --adapter headless \
  --reporter edn > /tmp/run.edn
# extract failure screenshot paths and copy them to test/golden/
```

For now, goldens are only useful for "the whole frame hasn't changed" — pixel-perfect for individual widgets is future work.

### 5.11 How to test state without rendering

For pure-logic tests (lifecycle, wizard state, plan validation):

```clojure
{:name    "wizard-next-disabled-on-blank-name"
 :surface :fake
 :steps
 [{:do :click :target {:test-id :wiz-next}}      ;; fake adapter: click records
  {:expect :state :path [:wizard :step] :value 0}]}
```

For `:fake` the state provider isn't the app's real state — the fake adapter has `:state` as a simple map you seed in `:elements`. If you want to test the real wizard state without rendering, use `:headless` with a `:view` that returns the wizard state via `:state`:

```clojure
{:name    "wizard-next-disabled-on-blank-name"
 :surface :headless
 :view    :hyperjay/create-vm
 :steps
 [{:do :fill :target {:test-id :wiz-name} :text ""}
  {:expect :state :path [:step] :value 0}
  {:do :click :target {:test-id :wiz-next}}
  {:expect :state :path [:step] :value 0}]}  ;; Next disabled: still 0
```

That requires `:wiz-next` to be on the Next button (add it in `app.clj`).

### 5.12 How to hook results into `harness.db` / Faraday

`runner.clj` returns `{:run-id :started-at :results [...]}`. Add a writer:

```clojure
;; src/ui_test/harness.clj
(ns ui_test.harness
  (:require [clojure.java.jdbc :as jdbc]))

(defn record-run!
  "Persist a run map to harness.db: one row per case in a test_runs table.
   Schema:
     CREATE TABLE test_runs (
       run_id TEXT, case_name TEXT, surface TEXT, status TEXT,
       duration_ms INTEGER, error TEXT, started_at INTEGER,
       PRIMARY KEY (run_id, case_name));"
  [db-path run]
  (jdbc/with-db-connection [db {:connection-uri (str "jdbc:sqlite:" db-path)}]
    (jdbc/with-db-transaction [t db]
      (doseq [r (:results run)]
        (jdbc/insert! t :test_runs
                      {:run_id       (:run-id run)
                       :case_name    (:case r)
                       :surface      (name (:surface r))
                       :status       (name (:status r))
                       :duration_ms  (apply + (map :duration-ms (:steps r)))
                       :error        (some :error (:steps r))
                       :started_at   (:started-at run)})))))
```

Then in the CLI:

```clojure
(when-let [db (:harness-db o)]
  (require 'ui_test.harness)
  ((resolve 'ui_test.harness/record-run!) db run))
```

Add `--harness-db test/harness.db` to the option parser.

---

## 6. `test/fixtures/hyperjay.edn` — the manifest the agent must produce

Skeleton with the first 8 cases; agent expands to cover all four wizard fixes plus the display tab:

```clojure
{:cases
 [{:name "fleet-empty-state-visible"
   :surface :headless
   :view :hyperjay/fleet
   :steps
   [{:expect :visible :target {:text "No virtual machines yet"}}
    {:expect :visible :target {:text "Create a New Virtual Machine"}}]}

  {:name "fleet-new-vm-click-routes-to-wizard"
   :surface :headless
   :view :hyperjay/fleet
   :steps
   [{:do :click :target {:text "Create a New Virtual Machine"}}
    {:expect :state :path [:screen] :value :create-vm}]}

  {:name "wizard-step-0-name-required-alert-conditional"
   :surface :headless
   :view :hyperjay/create-vm
   :steps
   [{:expect :visible :target {:text "Name is required"}}
    {:do :fill :target {:test-id :wiz-name} :text "asdf"}
    {:expect :hidden :target {:text "Name is required"}}]}

  {:name "wizard-step-0-next-disabled-blank-name"
   :surface :headless
   :view :hyperjay/create-vm
   :steps
   [{:expect :state :path [:step] :value 0}
    {:do :click :target {:test-id :wiz-next}}
    {:expect :state :path [:step] :value 0}]}

  {:name "wizard-step-1-image-before-os"
   :surface :headless
   :view :hyperjay/create-vm
   :steps
   [{:do :fill :target {:test-id :wiz-name} :text "asdf"}
    {:do :click :target {:test-id :wiz-next}}
    {:expect :state :path [:step] :value 1}
    ;; step 1 is image, not OS
    {:expect :visible :target {:text "Image"}}
    {:expect :hidden :target {:text "Guest OS"}}]}

  {:name "wizard-review-shows-units-not-raw-text"
   :surface :headless
   :view :hyperjay/create-vm
   :steps
   [{:do :fill :target {:test-id :wiz-name} :text "asdf"}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:expect :visible :target {:text "Memory"}}
    {:expect :visible :target {:text "2048 MiB"}}
    {:expect :hidden :target {:text "mem 2048"}}]}

  {:name "wizard-review-next-hidden"
   :surface :headless
   :view :hyperjay/create-vm
   :steps
   [{:do :fill :target {:test-id :wiz-name} :text "x"}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    ;; Next hidden on final step
    {:expect :hidden :target {:test-id :wiz-next}}
    {:expect :visible :target {:test-id :wizard-create}}]}

  {:name "wizard-create-click-calls-backend-and-routes"
   :surface :headless
   :view :hyperjay/create-vm
   :steps
   [{:do :fill :target {:test-id :wiz-name} :text "asdf"}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wiz-next}}
    {:do :click :target {:test-id :wizard-create}}
    {:wait :wait-until-state :path [:screen] :value :display :timeout-ms 2000}
    {:expect :state :path [:screen] :value :display}]}

  {:name "wizard-cancel-resets-draft"
   :surface :headless
   :view :hyperjay/create-vm
   :steps
   [{:do :fill :target {:test-id :wiz-name} :text "asdf"}
    {:do :click :target {:test-id :wiz-cancel}}
    {:expect :state :path [:screen] :value :fleet-home}
    {:expect :state :path [:name] :value ""}]}]}
```

**The critical requirement for these cases to work:** every interactive control in `app.clj` needs a `:test-id`. That's a small but mandatory edit to the app:

```clojure
;; app.clj — step 0
[:input {:id "wiz-name" :test-id :wiz-name :label "Name" ...}]
;; footer
[:button {:test-id :wiz-back   :label "Back" ...}]
[:button {:test-id :wiz-next   :label "Next" ...}]
[:confirm-button {:test-id :wizard-create :label "Create Virtual Machine" ...}]
[:button {:test-id :wiz-cancel :label "Cancel" ...}]
;; fleet
[:button {:test-id :fleet-new-vm :label "Create a New Virtual Machine" ...}]
```

Without `:test-id` the selector has to fall back to `{:text "Next"}` which risks ambiguity (Next appears in the body and footer in the current code). That's the specific fix from the previous round.

---

## 7. What the agent should execute, in order

### Epic UI-TEST-H — hyperjay CUI functional test suite

**Dependency:** bridge task (`hyperjay.wire-frames.backend`) must exist first, otherwise `:wait-until-state` and `:screen` state can't be observed. Otherwise all tests can run against the current code.

| ID | Module | Title | Files | Deliverable |
|---|---|---|---|---|
| UI-TEST-H-001 | `ui_test.adapters.headless` | Add hiccup tree walker + `find-nodes` | `src/ui_test/adapters/headless.clj` | `hiccup-nodes`, `find-nodes`, `node-text`, `match-node?` |
| UI-TEST-H-002 | `ui_test.adapters.headless` | Add `:click` `:fill` verbs | same | selector-driven `perform` |
| UI-TEST-H-003 | `ui_test.adapters.headless` | Add `:text` `:visible` `:count` `:value` `:attr` reads | same | `read` case handles all |
| UI-TEST-H-004 | `ui_test.adapters.headless` | Fix `:size` swap bug | same ~L63 | `(first (:size ctx))`/`(second ...)` |
| UI-TEST-H-005 | `ui_test.adapters.headless` | Expose `:state-fn` in ctx | `start` | `(assoc ctx :state-fn (fn [p] ((resolve-state v) p)))` |
| UI-TEST-H-006 | `ui_test.adapters.headless` | Auto-register `hyperjay-ui-test` for `:hyperjay/*` views | `resolve-view` | `try-autoregister` |
| UI-TEST-H-007 | `ui_test.wait` | Add `wait-until-state` | `wait.clj` | polls `state-fn` |
| UI-TEST-H-008 | `ui_test.assert` | Fix `pixel-diff` to read bytes | `assert.clj` | `FileInputStream` + `Arrays/equals` |
| UI-TEST-H-009 | `hyperjay-ui-test` | New file: register all hyperjay views + state | `src/hyperjay_ui_test.clj` | 8 views, 4 state entries, `reset!` |
| UI-TEST-H-010 | `hyperjay.wire-frames.app` | Add `:test-id` to every interactive control | `app.clj` | ~8 `:test-id` keys |
| UI-TEST-H-011 | `test/fixtures/hyperjay.edn` | Manifest with 8 wizard cases above | new file | valid EDN, runner-ready |
| UI-TEST-H-012 | `ui_test.cli` | Add `--harness-db` and `--register` wiring | `cli.clj` | persists to sqlite |
| UI-TEST-H-013 | `ui_test.harness` | New file: write run to `test_runs` table | new file | Faraday ledger integration |

**Gates** (each must pass before marking the task done):

```
gate: headless-click-fires-on-click        evidence: click {:text "Next"} on a test view → atom changed
gate: headless-fill-fires-on-change        evidence: fill {:test-id :wiz-name} "asdf" → (:name @wizard) = "asdf"
gate: headless-read-text-returns-visible   evidence: read {:what :text :target {:text "Name"}} → "Name"
gate: headless-read-visible-nil-when-gone  evidence: read {:what :visible :target {:text "Nonexistent"}} → nil
gate: wait-until-state-polls               evidence: wait-until-state until :screen = :display → passes in <2s
gate: hyperjay-ui-test-registers-views     evidence: (h/resolve-view :hyperjay/create-vm) does not throw
gate: manifest-eight-cases-run             evidence: jolt -m ui_test.cli run --manifest test/fixtures/hyperjay.edn --adapter headless → exit 0
```

---

## 8. The one-paragraph answer to "why isn't this enough"

You built **protocols and drivers**, but the driver is missing the verbs and reads that make assertions possible (`:click`, `:fill`, `:text`, `:visible`, `:count`), the state watcher that makes async assertions possible (`:wait-until-state`), and the hyperjay-specific registry that makes any view findable (`hyperjay-ui-test.clj`). The infrastructure is 80% — the last 20% is:

1. `headless.clj` gets `:click`/`:fill`/`:text`/`:visible`/`:count` via hiccup tree walker
2. `wait.clj` gets `wait-until-state`
3. `hyperjay_ui_test.clj` registers every view and state accessor
4. `app.clj` gets `:test-id` on every control
5. `test/fixtures/hyperjay.edn` gets the 8 wizard cases
6. `cli.clj` gets `--harness-db` + `--register`

With those six, the agent can write a manifest that drives the wizard end-to-end against the headless app, click "Next" seven times, click "Create", wait until `:screen` becomes `:display`, and assert on every intermediate state — with every failure giving expected-vs-actual at the exact step.
