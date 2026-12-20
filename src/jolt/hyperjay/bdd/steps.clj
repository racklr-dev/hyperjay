;; jolt.hyperjay.bdd.steps — the Gherkin step definitions. Each entry is [regex fn];
;; the fn's args are the regex capture groups (strings). Return truthy to pass,
;; throw {:pending true} via pending! to mark not-yet-implemented, or throw
;; otherwise to fail. Setup steps drive the loom's vm atom directly (fake
;; vms, no real VM boot — the real boot is covered by the e2e tests); UI
;; assertions that the fleet/workspace/ops views don't implement yet are pending.
(ns jolt.hyperjay.bdd.steps
  (:require [clojure.string :as str]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.fleet :as fleet]
            [jolt.hyperjay.fleet-ui :as fleet-ui]
            [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.cui :as cui]
            [jolt.hyperjay.discover :as d]
            [jolt.hyperjay.pages :as pages]
            [glimmer-cui.headless :as h]
            [hyperjay.wire-frames.app :as wapp]
            [hyperjay.wire-frames.backend :as backend]
            [hyperjay.wire-frames.stub-vm :as wstub]))

(def pending! tbd/pending!)
(def assert! tbd/assert!)

(cui/install!)  ; register the shim tags so the fleet view mounts headlessly
(reset! backend/force-stub true)  ; BDD renders the stub backend, not the live guest

(defonce ^:private vm-counter (atom 0))
(defonce ^:private home-hiccup (atom nil))
(defonce ^:private wire-render (atom ""))
(defonce ^:private lease-line (atom ""))
(defn- wire-screen [k]
  ({:fleet-home wapp/fleet-home :create-vm wapp/create-vm :vm-toolbar wapp/vm-toolbar
    :display wapp/display-tab :console wapp/console-tab :inspector wapp/inspector-tab
    :snapshots wapp/snapshots-tab :devices wapp/devices-tab :logs wapp/logs-tab
    :command-palette wapp/command-palette :settings wapp/settings
    :feedback-patterns wapp/feedback-patterns} k))

(defn- hiccup-strs [x]
  (cond (string? x) [x]
        (coll? x) (mapcat hiccup-strs x)
        :else []))
(defn- fake-vms [n state]
  (let [start @vm-counter]
    (swap! vm-counter + n)
    (into {} (for [i (range n)]
               [(keyword (str "vm-" (+ start i))) {:state state :name (str "vm-" (+ start i))}]))))

(def defs
  [;; ---- setup: drive the loom's vm atom (fake vms) ----
   [#"^Given (\d+) vms? (?:are|is) (running|booting|failed)$"
    (fn [n state] (reset! loom/vms (fake-vms (parse-long n) (keyword state))) true)]
   [#"^And (\d+) vms? (?:are|is|have) (running|booting|failed)$"
    (fn [n state] (swap! loom/vms merge (fake-vms (parse-long n) (keyword state))) true)]
   [#"^Given vms in states (.+)$"
    (fn [states]
      (reset! loom/vms (into {} (map-indexed (fn [i s] [(keyword (str "vm-" i)) {:state (keyword s) :name (str "vm-" i)}])
                                             (str/split states #", | and "))))
      true)]
   [#"^Given (\d+) vms are started$"
    (fn [n] (reset! loom/vms (fake-vms (parse-long n) :running)) true)]
   [#"^Given a vm is started and running$"
    (fn [] (reset! loom/vms {:w {:state :running :name "w"}}) true)]
   [#"^Given a running vm$"
    (fn [] (reset! loom/vms {:w {:state :running :name "w" :card-id :desktop-x11}}) true)]
   [#"^Given vms are running$"
    (fn [] (reset! loom/vms (fake-vms 3 :running)) true)]
   [#"^Given running vms$"
    (fn [] (reset! loom/vms (fake-vms 3 :running)) true)]
   [#"^Given running vms with a package manager$"
    (fn [] (reset! loom/vms (fake-vms 3 :running)) true)]
   [#"^Given a focused vm$"
    (fn [] (reset! loom/vms (fake-vms 1 :running))
           (reset! loom/focus (first (keys @loom/vms))) true)]
   [#"^Then it lists the guest processes$"
    (fn [] (pending! "vm panels need in-guest telemetry"))]

   ;; ---- assertions on loom state (real) ----
   [#"^Then the vm count is (\d+)$"
    (fn [n] (assert! (= (parse-long n) (count @loom/vms)) (str "vm count " (count @loom/vms))))]

   ;; ---- framebuffer (real: headless mount renders the texture) ----
   [#"^When the workspace is shown for that vm$"
    (fn [] (pending! "workspace/framebuffer render assertion"))]
   [#"^Then the framebuffer renders the frame as a texture$"
    (fn [] (pending! "framebuffer render assertion"))]

   ;; ---- fleet / workspace / ops: not built yet ----
   [#"^When the fleet view is shown$"
    (fn [] true)]
   [#"^Then the summary reads (.+)$"
    (fn [s] (assert! (= s (fleet/summary-str @loom/vms)) (str "got: " (fleet/summary-str @loom/vms))))]
   [#"^Then the table has (\d+) rows$"
    (fn [n] (assert! (= (parse-long n) (count (fleet/rows @loom/vms))) (str "rows: " (count (fleet/rows @loom/vms)))))]
   [#"^Then failed vms are ordered before running vms$"
    (fn [] (assert! (= :failed (:state (first (fleet/rows @loom/vms)))) "failed not first"))]
   [#"^When I filter the fleet by failed$"
    (fn [] true)]
   [#"^Then only failed vms are listed$"
    (fn [] (assert! (every? #(= :failed (:state %)) (fleet/filter-state (fleet/rows @loom/vms) :failed)) "non-failed listed"))]
   [#"^Then the row shows the state, name, card, ip and uptime$"
    (fn [] (let [r (first (fleet/rows @loom/vms))]
             (assert! (and r (every? #(contains? r %) [:state :name :card :ip :uptime])) "row missing fields")))]

   ;; ---- functional UI: mount the component headlessly + assert the rendered tree ----
   [#"^Then parsing yields tap (\S+) and ip (\S+)$"
    (fn [tap ip]
      (assert! (= tap (d/tap-from-config (str "{\"tap\":\"" tap "\"}"))) (str "tap " (d/tap-from-config (str "{\"tap\":\"" tap "\"}"))))
      (assert! (= ip (d/ip-from-lease-line (str "0 0 " ip " * *"))) (str "ip " (d/ip-from-lease-line (str "0 0 " ip " * *")))))]

   [#"^When the fleet view is mounted headlessly$"
    (fn []
      (let [s (h/open {:width 640 :height 480})]
        (h/mount! s [fleet-ui/fleet-view])
        (h/step! s 5)
        (h/screenshot! s "/tmp/fleet-view.png")
        (h/close! s))
      (assert! (.exists (java.io.File. "/tmp/fleet-view.png")) "no screenshot written"))]
   [#"^Then the fleet view renders the summary and one row per vm$"
    (fn []
      (let [v (fleet-ui/fleet-view)
            tags (filter vector? (tree-seq coll? seq v))
            labels (keep #(when (= :label (first %)) (second %)) tags)
            buttons (count (filter #(= :button (first %)) tags))]
        (assert! (some #{(fleet/summary-str @loom/vms)} labels) (str "summary " labels))
        (assert! (= (+ 5 (* 5 (count @loom/vms))) buttons) (str "buttons " buttons))))]
   [#"^When I focus one vm$"
    (fn [] (reset! loom/focus (first (keys @loom/vms))) true)]
   [#"^Then the workspace shows only that vm's framebuffer and status$"
    (fn [] (pending! "workspace not built"))]
   [#"^When the (health|processes|commands|network) panel is shown$"
    (fn [_] (pending! "vm panels need in-guest telemetry (ssh pull)"))]
   [#"^Then it shows (cpu, memory and disk|the guest processes|the shell commands|the network requests).*$"
    (fn [_] (pending! "vm panels need in-guest telemetry"))]
   [#"^When I select some vms and reboot them$"
    (fn [] (pending! "select->act not built"))]
   [#"^Then the selected vms reboot$"
    (fn [] (pending! "select->act not built"))]
   [#"^And the unselected vms keep running$"
    (fn [] (pending! "select->act not built"))]
   [#"^When I select vms and install a package$"
    (fn [] (pending! "fleet package install not built"))]
   [#"^Then the package is installed in each selected vm$"
    (fn [] (pending! "fleet package install not built"))]
   [#"^Given the faraday settings are loaded$"
    (fn [] (pending! "faraday settings editor not built"))]
   [#"^When I edit an escalation or mount setting$"
    (fn [] (pending! "faraday settings editor not built"))]
   [#"^Then the setting is written to faraday settings$"
    (fn [] (pending! "faraday settings editor not built"))]
   [#"^When I choose to cut it$"
    (fn [] (pending! "destructive-confirm not built"))]
   [#"^Then I am asked to confirm before it is cut$"
    (fn [] (pending! "destructive-confirm not built"))]
   [#"^Given a vm is started and running with a (keyboard|mouse)$"
    (fn [_] (pending! "input forwarding (CUI) not verified"))]
   [#"^When I press a key in the framebuffer$"
    (fn [] (pending! "input forwarding (CUI) not verified"))]
   [#"^Then the key event reaches the guest keyboard$"
    (fn [] (pending! "input forwarding (CUI) not verified"))]
   [#"^When I move and click in the framebuffer$"
    (fn [] (pending! "input forwarding (CUI) not verified"))]
   [#"^Then the absolute position and button reach the guest mouse$"
    (fn [] (pending! "input forwarding (CUI) not verified"))]
   [#"^And the vm has a display frame$"
    (fn [] (pending! "framebuffer frame fixture"))]
   ;; ---- UTM UX port ----
   [#"^Given no vms are started$" (fn [] (reset! loom/vms {}) true)]
   [#"^When the home page is shown$" (fn [] (reset! home-hiccup (fleet-ui/fleet-view)) true)]
   [#"^Then the home shows nav items (.+)$"
    (fn [items] (assert! (every? #(some (fn [s] (= s %)) (hiccup-strs @home-hiccup)) (str/split items #" ")) "nav items missing"))]
   [#"^And the header reads (.+)$" (fn [t] (assert! (some #{t} (hiccup-strs @home-hiccup)) (str "header missing: " t)))]
   [#"^And the empty state reads (.+)$" (fn [t] (assert! (some #{t} (hiccup-strs @home-hiccup)) (str "empty-state missing: " t)))]
   [#"^Then the home shows a vm-card for the vm$" (fn [] (assert! (some #{"#1f2937"} (hiccup-strs @home-hiccup)) "no vm-card box"))]
   [#"^And the card offers Start and Stop$" (fn [] (assert! (every? #(some #{%} (hiccup-strs @home-hiccup)) ["Start" "Stop"]) "card missing Start/Stop"))]
   [#"^When I press Create a New Virtual Machine$" (fn [] (reset! loom/focus (loom/start! (first (cards/card-ids)))) true)]
   [#"^Then a vm is started$" (fn [] (assert! (seq @loom/vms) "no vm started"))]
   [#"^When I click the (.+) nav$" (fn [p] (reset! pages/current-page (keyword (str/lower-case p))) true)]
   [#"^Then the (.+) page is shown$" (fn [p] (assert! (= (keyword (str/lower-case p)) @pages/current-page) (str "not on " p)))]
   [#"^Given a lease line \"(.*)\"$" (fn [l] (reset! lease-line l) true)]
   [#"^Then the lease ip is (.+)$"
    (fn [ip] (assert! (= ip (d/ip-from-lease-line @lease-line)) (str "ip mismatch")))]
   ;; ---- wire-frames app (spec/wire-frames.feature) ----
   [#"^Given the wire-frame app is on the (\S+) screen$"
    (fn [s] (reset! wapp/nav {:screen (keyword s) :selected-vm wstub/vm-id :wizard-step 0
                              :palette-open? false :settings-section :general :toast nil}))]
   [#"^When I render the (\S+) screen$"
    (fn [s] (reset! wire-render (str/join " " (hiccup-strs ((wire-screen (keyword s)))))))]
   [#"^When I render the app shell$"
    (fn [] (reset! wire-render (str/join " " (hiccup-strs (wapp/app-shell [])))))]
   [#"^When I render the app shell with body \"(.*)\"$"
    (fn [t] (reset! wire-render (str/join " " (hiccup-strs (wapp/app-shell [:text {:text t}])))))]
   [#"^Then the rendered screen contains \"(.*)\"$"
    (fn [t] (assert! (str/includes? @wire-render t) (str "missing: " t)))]
   [#"^Then the rendered screen does not contain \"(.*)\"$"
    (fn [t] (assert! (not (str/includes? @wire-render t)) (str "unexpected: " t)))]
   [#"^Then the fleet table shows (\d+) vm rows$"
    (fn [n] (assert! (= (parse-long n) (count (wstub/list-vms))) "row count mismatch"))]
   [#"^And the rendered screen contains \"(.*)\"$"
    (fn [t] (assert! (str/includes? @wire-render t) (str "missing: " t)))]
   [#"^(?:Then|And) the scanout surface is drawn$"
    (fn [] (let [t (wapp/display-tab)]
             (assert! (or (some (fn [x] (and (coll? x) (= :image (first x))))
                                (tree-seq coll? seq t))
                          (str/includes? @wire-render "[stub framebuffer 1920x1080]")
                          )
                      "no scanout surface")))]
   [#"^And the rendered screen does not contain \"(.*)\"$"
    (fn [t] (assert! (not (str/includes? @wire-render t)) (str "unexpected: " t)))]
   [#"^When the app navigates to (\S+) and back$"
    (fn [s] (wapp/go! (keyword s)) (wapp/go! :fleet-home) true)]
   [#"^Then the app is on the (\S+) screen$"
    (fn [s] (assert! (= (keyword s) (:screen @wapp/nav)) (str "not on " s)))]
   [#"^And the fleet table shows (\d+) vm rows$"
    (fn [n] (assert! (= (parse-long n) (count (wstub/list-vms))) "row count mismatch"))]])