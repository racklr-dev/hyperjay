(ns run-manifest
  (:require [ui_test.spec :as spec] [ui_test.runner :as runner]
            [ui_test.adapters.headless :as h] [hyperjay-ui-test]))
(defn -main [& _]
  (let [m (spec/prepare "test/fixtures/hyperjay.edn" {})
        run (runner/run-manifest m (fn [_] (h/new-headless)))]
    (println :results (mapv (fn [r] [(:case r) (:status r)]) (:results run)))))
(-main)
