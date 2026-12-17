;; jolt.hyperjay.ui.inspector — resources, protocol, collapsed raw config.
(ns jolt.hyperjay.ui.inspector
  (:require [jolt.hyperjay.ui.components.data :as data]))
(defn render [vm raw-config]
  [:vbox {:gap 8}
   (data/property-inspector {:vcpu (:vcpu vm) :ram (:ram-mb vm)
                             :protocol (:display-protocol vm)})
   (data/accordion "Raw config" (data/code-block raw-config nil) false)])
