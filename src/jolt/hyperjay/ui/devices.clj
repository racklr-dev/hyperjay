;; jolt.hyperjay.ui.devices — attach table with switches.
(ns jolt.hyperjay.ui.devices
  (:require [jolt.hyperjay.ui.components.data :as data]
            [jolt.hyperjay.ui.components.controls :as ctl]))
(defn render [devices]
  (data/table [:name :attached]
    (mapv (fn [d] [(:name d) (ctl/switch (:attached d) [:toggle (:id d)])]) devices)))
