;; jolt.hyperjay.ui.console — serial console tab.
(ns jolt.hyperjay.ui.console
  (:require [jolt.hyperjay.ui.components.data :as data]))
(defn render [lines] (data/log-console lines :all nil "" nil))
