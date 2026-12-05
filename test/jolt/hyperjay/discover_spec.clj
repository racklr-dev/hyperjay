;; jolt.hyperjay.discover-spec — writ laws over the discovery's pure parsing.
(ns jolt.hyperjay.discover-spec
  (:require [writ.spec :refer [spec ann law]]))

(spec jolt.hyperjay.discover.pure {:require :tested})

(ann tap-from-config [String -> Any])
(ann ip-from-lease-line [String -> Any])

(law ip-third-field (forall [a Nat, b Nat, c Nat]
  (= (str c) (ip-from-lease-line (str a " " b " " c " * *")))))

(law tap-roundtrip (forall [n Nat]
  (= (str "jolt" n)
     (tap-from-config (str "{\"net_taps\":[{\"tap\":\"jolt" n "\"}]}")))))
