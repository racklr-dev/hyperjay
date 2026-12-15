;; jolt.hyperjay.fleet-ui — the fleet view, the bench's home screen (P0 UI).
;; Renders the aggregate summary + one clickable row per vm; clicking a row
;; focuses that vm. Takes an optional vms map so tests can pass a fixed one;
;; the default merges the discovered runners with hyperjay's started vms.
(ns jolt.hyperjay.fleet-ui
  (:require [jolt.hyperjay.fleet :as fleet]
            [jolt.hyperjay.discover :as discover]
            [jolt.hyperjay.vm :as loom]))

(defn- all-vms
  "The discovered runners plus hyperjay's own started vms (started win on id clash)."
  []
  (merge (discover/discover) @loom/vms))

(defn fleet-view
  "The fleet home screen: a summary heading, then one clickable row per vm."
  ([] (fleet-view (all-vms)))
  ([vms]
   [:vbox {:spacing 8 :margin 8}
    [:label {:label (fleet/summary-str vms)}]
    (for [r (fleet/rows vms)]
      [:button {:label (str (name (:state r)) "  " (or (:name r) "") "  " (or (:card r) "") "  " (or (:ip r) ""))
                :on-click #(reset! loom/focus (:id r))}])]))
