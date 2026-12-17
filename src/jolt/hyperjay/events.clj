;; jolt.hyperjay.events — event dispatch table: keyword -> fn over the db atom.
;; Unknown events return an error map, never crash.
(ns jolt.hyperjay.events
  (:require [jolt.hyperjay.db :as db]
            [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.vm :as loom]))

(defn- set-draft [k v] (db/assoc-draft! {k v}))

(defn image-query! [q]
  ;; debounce hook: record the pending query; the fetch itself lives in wizard
  (swap! db/app-state assoc :image-query q)
  {:ok true})

(defn image-loaded! [tags]
  (swap! db/app-state assoc :image-tags tags :image-status :loaded)
  {:ok true})

(defn image-error! [e]
  (swap! db/app-state assoc :image-status :error :image-alert (str e))
  {:ok true})

(defn next-step! []
  (if (db/schema-step-ok? (:draft @db/app-state))
    (do (db/next-step!) {:ok true})
    {:ok false :error "step invalid"}))

(def dispatch
  {:set-name #(set-draft :name %)
   :set-mode #(set-draft :mode %)
   :set-os   #(set-draft :os %)
   :set-image #(set-draft :image %)
   :set-profile #(set-draft :profile %)
   :image-query image-query!
   :image-loaded image-loaded!
   :image-error image-error!
   :next-step (fn [] (next-step!))
   :back (fn [] (db/back-step!) {:ok true})
   :create-vm (fn [] (let [d (:draft @db/app-state)
                          vm (loom/start-card! (cards/make-card (:profile d) (:image d)))]
                       (swap! db/app-state assoc-in [:fleet (name vm)] {:state :booting})
                       {:ok true :id (name vm)}))
   :start-vm (fn [id] (let [st (get-in @db/app-state [:fleet id :state])]
                        (if (= :stopped st)
                          (do (loom/start-card! id) {:ok true})
                          {:ok false :error (str "start only from stopped, got " st)})))
   :stop-vm (fn [id] (loom/stop! id) {:ok true})
   :select-vm db/select-vm!})

(defn dispatch! [kw & args]
  (if-let [f (get dispatch kw)]
    (apply f args)
    {:ok false :error (str "unknown event " kw)}))
