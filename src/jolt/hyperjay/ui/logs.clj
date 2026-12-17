;; jolt.hyperjay.ui.logs — level filter + search over the log stream.
(ns jolt.hyperjay.ui.logs
  (:require [jolt.hyperjay.ui.components.data :as data]))
(defn render [lines level search]
  (data/log-console lines level nil search nil))
