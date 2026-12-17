(ns hyperjay.dbg2-test
  (:require [jolt.hyperjay.ui.devices :as dv]))
(defn nodes [tree]
  (cond (vector? tree) (cons tree (mapcat nodes (rest tree)))
        (seq? tree) (mapcat nodes tree)
        :else nil))
(println (map first (nodes (dv/render [{:id 1 :name "x" :attached true}]))))
