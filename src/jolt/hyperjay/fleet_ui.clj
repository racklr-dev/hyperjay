;; jolt.hyperjay.fleet-ui — the fleet view component (P0 UI). Renders the
;; aggregate summary + one row per warp using CUI-native widgets (no hyperjay
;; shim needed — these are glimmer-cui's own tags). Pure over @loom/warp via
;; jolt.hyperjay.fleet.
(ns jolt.hyperjay.fleet-ui
  (:require [jolt.hyperjay.fleet :as fleet]
            [jolt.hyperjay.vm :as loom]))

(defn fleet-view
  "The fleet home screen: a heading with the aggregate summary, then one row per
  warp (state badge + name + card + ip)."
  []
  [:column {:pad 12 :gap 8}
   [:heading {:text (fleet/summary-str @loom/warp) :level 2}]
   (for [r (fleet/rows @loom/warp)]
     [:row {:gap 8}
      [:badge {:text (name (:state r))}]
      [:text {:text (str (or (:name r) "") "  " (or (:card r) "") "  " (or (:ip r) ""))}]])])
