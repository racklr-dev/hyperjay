;; jolt.hyperjay.discover-test — clojure.test examples for the discovery parsing.
(ns jolt.hyperjay.discover-test
  (:require [clojure.test :refer [deftest is]]
            [jolt.hyperjay.discover :as d]))

(deftest tap-from-config
  (is (= "jolt73" (d/tap-from-config "{\"net_taps\":[{\"tap\":\"jolt73\"}]}")))
  (is (nil? (d/tap-from-config "{}"))))

(deftest ip-from-lease-line
  (is (= "10.44.73.92" (d/ip-from-lease-line "1796488105 02:00:00:00:00:49 10.44.73.92 * *"))))
