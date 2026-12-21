(ns jolt.hyperjay.bdd.run
  (:require [tbd :as g]
            [jolt.hyperjay.bdd.wizard-steps :as wizard-steps]
            [jolt.hyperjay.bdd.wire-frames-steps :as wf-steps]
            [jolt.hyperjay.bdd.domain-steps :as domain-steps]))

(defn -main [& [dir]]
  (g/run! (into (into (into [] wizard-steps/defs) wf-steps/defs) domain-steps/defs) (or dir "spec"))
  nil)
