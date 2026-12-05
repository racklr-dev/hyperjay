;; jolt.hyperjay.fleet-ui — the fleet view, the bench's home screen (P0 UI).
;; Renders the aggregate summary + one clickable row per warp (state, name,
;; card, ip); clicking a row focuses that warp. Uses the shim tags (:vbox/:label/
;; :button), so it runs on both glimmer-gtk and glimmer-cui.
(ns jolt.hyperjay.fleet-ui
  (:require [jolt.hyperjay.fleet :as fleet]
            [jolt.hyperjay.vm :as loom]))

(defn fleet-view
  "The fleet home screen: a summary heading, then one clickable row per warp."
  []
  [:vbox {:spacing 8 :margin 8}
   [:label {:label (fleet/summary-str @loom/warp)}]
   (for [r (fleet/rows @loom/warp)]
     [:button {:label (str (name (:state r)) "  " (or (:name r) "") "  " (or (:card r) "") "  " (or (:ip r) ""))
               :on-click #(reset! loom/focus (:id r))}])])
