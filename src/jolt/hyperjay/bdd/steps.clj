;; jolt.hyperjay.bdd.steps — the Gherkin step definitions. Each entry is [regex fn];
;; the fn's args are the regex capture groups (strings). Return truthy to pass,
;; throw {:pending true} via pending! to mark not-yet-implemented, or throw
;; otherwise to fail. Setup steps drive the loom's warp atom directly (fake
;; warps, no real VM boot — the real boot is covered by the e2e tests); UI
;; assertions that the fleet/workspace/ops views don't implement yet are pending.
(ns jolt.hyperjay.bdd.steps
  (:require [clojure.string :as str]
            [jolt.hyperjay.vm :as loom]))

(defn pending! [msg] (throw (ex-info "pending" {:pending true :msg msg})))
(defn assert! [ok msg] (when-not ok (throw (ex-info msg {:fail true}))))

(defn- fake-warps [n state]
  (into {} (for [i (range n)]
             [(keyword (str "warp-" i)) {:state state :name (str "warp-" i)}])))

(def defs
  [;; ---- setup: drive the loom's warp atom (fake warps) ----
   [#"^Given (\d+) warps? (?:are|is) (running|booting|failed)$"
    (fn [n state] (reset! loom/warp (fake-warps (parse-long n) (keyword state))) true)]
   [#"^And (\d+) warps? (?:are|is|have) (running|booting|failed)$"
    (fn [n state] (swap! loom/warp merge (fake-warps (parse-long n) (keyword state))) true)]
   [#"^Given warps in states (.+)$"
    (fn [states]
      (reset! loom/warp (into {} (map-indexed (fn [i s] [(keyword (str "warp-" i)) {:state (keyword s) :name (str "warp-" i)}])
                                             (str/split states #", "))))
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
    (fn [] (reset! loom/warp {:warp-0 {:state :running :name "warp-0"}})
           (reset! loom/focus :warp-0) true)]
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
    (fn [] (pending! "fleet view not built"))]
   [#"^Then the summary reads .*$"
    (fn [] (pending! "aggregate summary not built"))]
   [#"^Then the table has (\d+) rows$"
    (fn [_] (pending! "fleet table not built"))]
   [#"^Then failed warps are ordered before running warps$"
    (fn [] (pending! "failed-surfacing not built"))]
   [#"^When I filter the fleet by failed$"
    (fn [] (pending! "fleet filter not built"))]
   [#"^Then only failed warps are listed$"
    (fn [] (pending! "fleet filter not built"))]
   [#"^Then the row shows the state, name, card, ip and uptime$"
    (fn [] (pending! "row fields not built"))]
   [#"^When I focus one warp$"
    (fn [] (reset! loom/focus :warp-0) true)]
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