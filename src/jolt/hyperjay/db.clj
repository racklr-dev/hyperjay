;; jolt.hyperjay.db — the single app-state atom, transitions and selectors.
;; View-models leave through snapshot, which deep-cleans objects/futures.
(ns jolt.hyperjay.db
  (:require [jolt.hyperjay.schema :as schema]))

(def default-draft
  {:name "" :mode :virtualize :os :linux :image "alpine:3.20"
   :profile :desktop-x11 :cpus 2 :memory-mib 2048 :storage? false :shares []})

(defonce app-state
  (atom {:fleet {} :draft default-draft :selected nil :route :home :step 1}))

(defn init! [] (reset! app-state {:fleet {} :draft default-draft :selected nil :route :home :step 1}))

(defn schema-step-ok? [d] (schema/valid-draft? d))

(defn select-vm! [id] (swap! app-state assoc :selected id :route [:vm id]))

(defn assoc-draft! [m] (swap! app-state update :draft merge m))

(defn next-step! []
  (swap! app-state update :step (fn [s] (min 5 (inc s)))))

(defn back-step! [] (swap! app-state update :step (fn [s] (max 1 (dec s)))))

(defn deep-clean
  "Strip fns, atoms, futures and refs from a state tree."
  [x]
  (cond
    (nil? x) nil
    (boolean? x) x
    (number? x) x
    (string? x) x
    (keyword? x) x
    (map? x) (into {} (keep (fn [kv] (let [v (deep-clean (val kv))] (when (not (nil? v)) [(key kv) v]))) x))
    (coll? x) (into (empty x) (map deep-clean) x)
    :else nil))

(defn snapshot [] (deep-clean @app-state))
