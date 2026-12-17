;; jolt.hyperjay.routes — :home | [:new-vm step] | [:vm id tab]; invalid ids
;; redirect to fleet.
(ns jolt.hyperjay.routes
  (:require [jolt.hyperjay.db :as db]))

(defn route-for [state kw]
  (cond
    (= :home kw) :home
    (= :new-vm kw) [:new-vm (or (:step state) 1)]
    (and (vector? kw) (= :vm (first kw)))
    (let [id (second kw) tab (nth kw 2 :display)]
      (if (get-in state [:fleet id]) [:vm id tab] :home))
    :else :home))

(defn current [] (:route @db/app-state))
