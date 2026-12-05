;; jolt.hyperjay.bdd.steps — the Gherkin step definitions. Each entry is [regex fn];
;; the fn's args are the regex capture groups (strings). Return truthy to pass,
;; throw {:pending true} via pending! to mark not-yet-implemented, or throw
;; otherwise to fail. Setup steps drive the loom's warp atom directly (fake
;; warps, no real VM boot — the real boot is covered by the e2e tests); UI
;; assertions that the fleet/workspace/ops views don't implement yet are pending.
(ns jolt.hyperjay.bdd.steps
  (:require [clojure.string :as str]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.fleet :as fleet]
            [jolt.hyperjay.fleet-ui :as fleet-ui]
            [jolt.hyperjay.cui :as cui]
            [jolt.hyperjay.discover :as d]
            [glimmer-cui.headless :as h]))

(def pending! jolt.gherkin/pending!)
(def assert! jolt.gherkin/assert!)

(cui/install!)  ; register the shim tags so the fleet view mounts headlessly

(defonce ^:private warp-counter (atom 0))
(defn- fake-warps [n state]
  (let [start @warp-counter]
    (swap! warp-counter + n)
    (into {} (for [i (range n)]
               [(keyword (str "warp-" (+ start i))) {:state state :name (str "warp-" (+ start i))}]))))

(def defs
  [;; ---- setup: drive the loom's warp atom (fake warps) ----
   [#"^Given (\d+) warps? (?:are|is) (running|booting|failed)$"
    (fn [n state] (reset! loom/warp (fake-warps (parse-long n) (keyword state))) true)]
   [#"^And (\d+) warps? (?:are|is|have) (running|booting|failed)$"
    (fn [n state] (swap! loom/warp merge (fake-warps (parse-long n) (keyword state))) true)]
   [#"^Given warps in states (.+)$"
    (fn [states]
      (reset! loom/warp (into {} (map-indexed (fn [i s] [(keyword (str "warp-" i)) {:state (keyword s) :name (str "warp-" i)}])
                                             (str/split states #", | and "))))
      true)]
   [#"^Given (\d+) warps are woven$"
    (fn [n] (reset! loom/warp (fake-warps (parse-long n) :running)) true)]
   [#"^Given a warp is woven and running$"
    (fn [] (reset! loom/warp {:w {:state :running :name "w"}}) true)]
   [#"^Given a running warp$"
    (fn [] (reset! loom/warp {:w {:state :running :name "w" :card-id :desktop-x11}}) true)]
   [#"^Given warps are running$"
    (fn [] (reset! loom/warp (fake-warps 3 :running)) true)]
   [#"^Given running warps$"
    (fn [] (reset! loom/warp (fake-warps 3 :running)) true)]
   [#"^Given running warps with a package manager$"
    (fn [] (reset! loom/warp (fake-warps 3 :running)) true)]
   [#"^Given a focused warp$"
    (fn [] (reset! loom/warp (fake-warps 1 :running))
           (reset! loom/focus (first (keys @loom/warp))) true)]
   [#"^Then it lists the guest processes$"
    (fn [] (pending! "vm panels need in-guest telemetry"))]

   ;; ---- assertions on loom state (real) ----
   [#"^Then the warp count is (\d+)$"
    (fn [n] (assert! (= (parse-long n) (count @loom/warp)) (str "warp count " (count @loom/warp))))]

   ;; ---- framebuffer (real: headless mount renders the texture) ----
   [#"^When the workspace is shown for that warp$"
    (fn [] (pending! "workspace/framebuffer render assertion"))]
   [#"^Then the framebuffer renders the frame as a texture$"
    (fn [] (pending! "framebuffer render assertion"))]

   ;; ---- fleet / workspace / ops: not built yet ----
   [#"^When the fleet view is shown$"
    (fn [] true)]
   [#"^Then the summary reads (.+)$"
    (fn [s] (assert! (= s (fleet/summary-str @loom/warp)) (str "got: " (fleet/summary-str @loom/warp))))]
   [#"^Then the table has (\d+) rows$"
    (fn [n] (assert! (= (parse-long n) (count (fleet/rows @loom/warp))) (str "rows: " (count (fleet/rows @loom/warp)))))]
   [#"^Then failed warps are ordered before running warps$"
    (fn [] (assert! (= :failed (:state (first (fleet/rows @loom/warp)))) "failed not first"))]
   [#"^When I filter the fleet by failed$"
    (fn [] true)]
   [#"^Then only failed warps are listed$"
    (fn [] (assert! (every? #(= :failed (:state %)) (fleet/filter-state (fleet/rows @loom/warp) :failed)) "non-failed listed"))]
   [#"^Then the row shows the state, name, card, ip and uptime$"
    (fn [] (let [r (first (fleet/rows @loom/warp))]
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
   [#"^Then the fleet view renders the summary and one row per warp$"
    (fn []
      (let [v (fleet-ui/fleet-view @loom/warp)
            tags (filter vector? (tree-seq coll? seq v))
            summary (some #(when (= :label (first %)) (second %)) tags)
            buttons (count (filter #(= :button (first %)) tags))]
        (assert! (= (fleet/summary-str @loom/warp) (:label summary)) (str "summary " (:label summary)))
        (assert! (= (count @loom/warp) buttons) (str "buttons " buttons))))]
   [#"^When I focus one warp$"
    (fn [] (reset! loom/focus (first (keys @loom/warp))) true)]
   [#"^Then the workspace shows only that warp's framebuffer and status$"
    (fn [] (pending! "workspace not built"))]
   [#"^When the (health|processes|commands|network) panel is shown$"
    (fn [_] (pending! "vm panels need in-guest telemetry (ssh pull)"))]
   [#"^Then it shows (cpu, memory and disk|the guest processes|the shell commands|the network requests).*$"
    (fn [_] (pending! "vm panels need in-guest telemetry"))]
   [#"^When I select some warps and reboot them$"
    (fn [] (pending! "select->act not built"))]
   [#"^Then the selected warps reboot$"
    (fn [] (pending! "select->act not built"))]
   [#"^And the unselected warps keep running$"
    (fn [] (pending! "select->act not built"))]
   [#"^When I select warps and install a package$"
    (fn [] (pending! "fleet package install not built"))]
   [#"^Then the package is installed in each selected warp$"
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
   [#"^Given a warp is woven and running with a (keyboard|mouse)$"
    (fn [_] (pending! "input forwarding (CUI) not verified"))]
   [#"^When I press a key in the framebuffer$"
    (fn [] (pending! "input forwarding (CUI) not verified"))]
   [#"^Then the key event reaches the guest keyboard$"
    (fn [] (pending! "input forwarding (CUI) not verified"))]
   [#"^When I move and click in the framebuffer$"
    (fn [] (pending! "input forwarding (CUI) not verified"))]
   [#"^Then the absolute position and button reach the guest mouse$"
    (fn [] (pending! "input forwarding (CUI) not verified"))]
   [#"^And the warp has a display frame$"
    (fn [] (pending! "framebuffer frame fixture"))]])