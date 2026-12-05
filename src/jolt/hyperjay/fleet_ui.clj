;; jolt.hyperjay.fleet-ui — the fleet view, the bench's home screen (P0 UI).
;; Renders the aggregate summary + one clickable row per warp; clicking a row
;; focuses that warp. Takes an optional warps map so tests can pass a fixed one;
;; the default merges the discovered runners with hyperjay's woven warps.
(ns jolt.hyperjay.fleet-ui
  (:require [jolt.hyperjay.fleet :as fleet]
            [jolt.hyperjay.discover :as discover]
            [jolt.hyperjay.vm :as loom]))

(defn- all-warps
  "The discovered runners plus hyperjay's own woven warps (woven win on id clash)."
  []
  (merge (discover/discover) @loom/warp))

(defn fleet-view
  "The fleet home screen: a summary heading, then one clickable row per warp."
  ([] (fleet-view (all-warps)))
  ([warps]
   [:vbox {:spacing 8 :margin 8}
    [:label {:label (fleet/summary-str warps)}]
    (for [r (fleet/rows warps)]
      [:button {:label (str (name (:state r)) "  " (or (:name r) "") "  " (or (:card r) "") "  " (or (:ip r) ""))
                :on-click #(reset! loom/focus (:id r))}])]))
