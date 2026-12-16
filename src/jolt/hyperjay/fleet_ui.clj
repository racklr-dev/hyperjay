;; jolt.hyperjay.fleet-ui — the fleet view, the bench's home screen (P0 UI).
;; One clickable row per vm: state+name, subtitle (card + ip), play button.
(ns jolt.hyperjay.fleet-ui
  (:require [jolt.hyperjay.fleet :as fleet]
            [jolt.hyperjay.discover :as discover]
            [jolt.hyperjay.vm :as loom]))

(defn- all-vms [] (merge (discover/discover) @loom/vms))

(defn- vm-row [r]
  [:row {:spacing 8}
   [:vbox {:spacing 2}
    [:label {:label (str (name (:state r)) " " (or (:name r) ""))}]
    [:secondary {:label (str (or (:card r) "") " " (or (:ip r) ""))}]]
   [:button {:label "▶" :on-click #(reset! loom/focus (:id r))}]])

(defn fleet-view
  "The fleet home screen: a summary heading, then one clickable row per vm."
  ([] (fleet-view (all-vms)))
  ([vms]
   [:vbox {:spacing 8 :margin 8}
    [:label {:label (fleet/summary-str vms)}]
    (into [:vbox {:spacing 4}] (map vm-row (fleet/rows vms)))]))
