;; jolt.hyperjay.fleet-ui — the fleet sidebar, the bench's home screen (UTM port).
;; One row per vm: an icon tile, name + subtitle, and a play button that focuses
;; the vm. Optional vms map for tests.
(ns jolt.hyperjay.fleet-ui
  (:require [jolt.hyperjay.fleet :as fleet]
            [jolt.hyperjay.discover :as discover]
            [jolt.hyperjay.vm :as loom]))

(defn- all-vms [] (merge (discover/discover) @loom/vms))

(defn- vm-row [r]
  [:row {:gap 8 :align :center}
   [:box {:width 28 :height 28 :radius 6 :bg :accent}]
   [:vbox {:gap 2}
    [:label {:label (or (:name r) "")}]
    [:secondary {:label (str (name (:state r)) " " (or (:card r) ""))}]]
   [:button {:label "▶" :on-click #(reset! loom/focus (:id r))}]])

(defn fleet-view
  "The fleet home screen: a summary heading, then one sidebar row per vm."
  ([] (fleet-view (all-vms)))
  ([vms]
   [:vbox {:gap 8 :pad 8}
    [:label {:label (fleet/summary-str vms)}]
    (into [:vbox {:gap 4}] (map vm-row (fleet/rows vms)))]))
