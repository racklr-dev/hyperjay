;; jolt.hyperjay.ui.snapshots — list, restore/delete confirm, empty CTA.
(ns jolt.hyperjay.ui.snapshots
  (:require [jolt.hyperjay.ui.components.data :as data]
            [jolt.hyperjay.ui.components.controls :as ctl]
            [jolt.hyperjay.ui.components.feedback :as fb]))
(defn render [snaps]
  (if (empty? snaps)
    (fb/empty-state "No snapshots" "Snapshot a running guest to save state" "Snapshot" [:snapshot])
    [:vbox {:gap 4}
     (data/list-tree snaps)
     (fb/confirm-popover "Restore?" [:restore] [:cancel])
     (ctl/button "Delete" [:delete])]))
