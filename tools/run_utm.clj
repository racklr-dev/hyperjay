(ns run-utm
  (:require [tbd.runner :as tr]
            [jolt.hyperjay.bdd.steps :as st]))

(defn -main [& _]
  (prn (:counts (tbd.runner/run! jolt.hyperjay.bdd.steps/defs "spec" "spec/utm.feature"))))
