(ns hyperjay.vm
  "VM lifecycle ops for the live backend (extracted from old.jolt)."
  (:require [hyperjay.wire-frames.stub-vm :as stub]
            [hyperjay.wire-frames.live :as live]))
(defn start-card! [card] (stub/create-vm! (:image card) (:profile card)))
(defn pause! [id] id)
(defn resume! [id] id)
(defn reboot! [id] id)
(defn send-mouse-event! [id ev] id)
