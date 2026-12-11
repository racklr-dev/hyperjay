;; jolt.hyperjay.bdd.run — the hyperjay BDD entry point. A thin -main over the
;; reusable tbd engine: it hands hyperjay's step definitions + the
;; spec/ dir to tbd/run!. Run: jolt run -m jolt.hyperjay.bdd.run spec
;; (or `make spec`).
(ns jolt.hyperjay.bdd.run
  (:require [tbd :as g]
            [jolt.hyperjay.bdd.steps :as steps]))

(defn -main [& [dir]]
  (g/run! steps/defs (or dir "spec"))
  nil)