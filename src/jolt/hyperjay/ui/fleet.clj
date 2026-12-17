;; jolt.hyperjay.ui.fleet — inventory list, status tags, context menu, CTA.
(ns jolt.hyperjay.ui.fleet
  (:require [jolt.hyperjay.ui.components.data :as data]
            [jolt.hyperjay.ui.components.controls :as ctl]
            [jolt.hyperjay.ui.components.feedback :as fb]))

(defn row [vm on-select]
  [:list-item {:on-click [:select (:id vm)]}
   (data/status-tag (:state vm))
   [:label {:label (:name vm)}]])

(defn context-menu [vm]
  [:context-menu {:for (:id vm)}
   (ctl/button "Start" [:start (:id vm)])
   (ctl/button "Stop" [:stop (:id vm)])
   (ctl/button "Clone" [:clone (:id vm)])
   (ctl/button "Delete" [:delete (:id vm)])])

(defn render [vms]
  (if (empty? vms)
    (fb/empty-state "No VMs yet" "Create your first guest" "New VM" [:new-vm])
    [:vbox {:gap 4}
     (mapcat (fn [vm] [(row vm nil) (context-menu vm)]) vms)
     (ctl/button "New VM" [:new-vm])]))
