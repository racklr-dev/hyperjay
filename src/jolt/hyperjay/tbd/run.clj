(ns jolt.hyperjay.tbd.run
  (:require [tbd :as g]
            [jolt.hyperjay.tbd.wire-frames-steps :as wf-steps]
            [jolt.hyperjay.tbd.domain-steps :as domain-steps]
            [jolt.hyperjay.tbd.create-vm-steps :as cvm]))

(defn -main [& [dir]]
  (g/run! (vec (concat cvm/defs wf-steps/defs domain-steps/defs)) (or dir "spec"))
  nil)
