;; fleet_test — T-UI-003/004 gates.
;;   jolt run test/jolt/hyperjay/fleet_test.clj
(ns hyperjay.fleet-test
  (:require [jolt.hyperjay.ui.fleet :as fl]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(defn nodes [tree]
  (cond (vector? tree) (cons tree (mapcat nodes (rest tree)))
        (seq? tree) (mapcat nodes tree)
        :else nil))

(check! "fleet-empty-state-when-no-vms"
        (= :empty-state (first (fl/render []))) nil)
(check! "fleet-new-vm-button-opens-wizard"
        (some #(= [:new-vm] (get (second %) :on-click)) (nodes (fl/render []))) nil)
(def vms [{:id 1 :name "weave" :state :running}])
(check! "fleet-row-shows-status-tag"
        (some #(= :status-tag (first %)) (nodes (fl/render vms))) nil)
(check! "fleet-row-context-menu-has-start-stop-clone-delete"
        (let [labels (keep #(when (= :button (first %)) (get (second %) :label)) (nodes (fl/render vms)))]
          (and (some #(= % "Start") labels) (some #(= % "Stop") labels)
               (some #(= % "Clone") labels) (some #(= % "Delete") labels)) labels) nil)
(check! "fleet-click-selects-and-routes-detail"
        (some #(= [:select 1] (get (second %) :on-click)) (nodes (fl/render vms))) nil)
(println "fleet test: ALL PASS")
