;; jolt.hyperjay.bdd.run — the hyperjay BDD entry point. A thin -main over the
;; reusable jolt.gherkin engine: it hands hyperjay's step definitions + the
;; spec/ dir to jolt.gherkin/run!. Run: jolt run -m jolt.hyperjay.bdd.run spec
;; (or `make spec`).
(ns jolt.hyperjay.bdd.run
  (:require [jolt.gherkin :as g]
            [jolt.hyperjay.bdd.steps :as steps]))

(defn -main [& [dir]]
  (g/run! steps/defs (or dir "spec"))
  nil)