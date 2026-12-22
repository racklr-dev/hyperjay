(ns jolt.hyperjay.bdd.run
  (:require [tbd :as g]
            [jolt.hyperjay.bdd.wire-frames-steps :as wf-steps]
            [jolt.hyperjay.bdd.domain-steps :as domain-steps]
            [jolt.hyperjay.bdd.create-vm-steps :as cvm]))

(defn -main [& [dir]]
  (g/run! (vec (concat cvm/defs wf-steps/defs domain-steps/defs)) (or dir "spec"))
  nil)
