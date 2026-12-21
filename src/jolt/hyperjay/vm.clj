(ns jolt.hyperjay.vm
  "Minimal loom for the wire-frames bridge: boots a card through the stub VM
  and tracks state in an atom the UI polls."
  (:require [hyperjay.wire-frames.stub-vm :as stub]))

(defonce vms (atom {}))

(defn start-card!
  "Start a card map: boot it and record the entry. Returns the uuid id."
  [card]
  (let [id (keyword (gensym "vm-"))
        v  (stub/create-vm! (or (:name card) (name id)) (:image card))]
    (swap! vms assoc id {:id id :card card :state :booting
                         :name (:name card) :image (:image card)})
    id))

(defn pause!  [id] (swap! vms update id assoc :state :paused)  id)
(defn resume! [id] (swap! vms update id assoc :state :running) id)
(defn reboot! [id] (swap! vms update id assoc :state :booting) id)
(defn stop!   [id] (swap! vms dissoc id) id)
(defn delete! [id] (swap! vms dissoc id) id)

(defn send-mouse-event! [id ev] id)
(defn send-key! [id code pressed?] id)
