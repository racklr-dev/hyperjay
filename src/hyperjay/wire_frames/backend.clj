(ns hyperjay.wire-frames.backend
  "Dispatch layer: the wire-frames app talks to this, which routes to the
  live jolt backend when KVM/preflight is up and to the stub otherwise, so
  the surface renders identically with or without a guest."
  (:require [hyperjay.wire-frames.live :as live]
            [hyperjay.wire-frames.stub-vm :as stub]))

(def force-stub (atom false))
(defn available? [] (and (not @force-stub) (live/available?)))
(def vm-id stub/vm-id)  ; default selection; live mode picks from its own list

(defn list-vms [] (if (available?) (live/list-vms) (stub/list-vms)))
(defn get-vm [id] (if (available?) (live/get-vm id) (stub/get-vm id)))
(defn start-vm [id] (if (available?) (live/start-vm id {}) (stub/start-vm id)))
(defn stop-vm [id] (if (available?) (live/stop-vm id) (stub/stop-vm id)))
(defn delete-vm [id] (if (available?) (live/delete-vm id) (stub/delete-vm id)))
(defn tail-logs [id n] (if (available?) (live/tail-logs id n) (stub/tail-logs id n)))
(defn list-snapshots [id] (if (available?) (live/list-snapshots id) (stub/list-snapshots id)))
(defn save-snapshot! [id name] (if (available?) (live/save-snapshot! id name) (stub/save-snapshot! id name)))
(defn delete-snapshot! [id name] (if (available?) (live/delete-snapshot! id name) (stub/delete-snapshot! id name)))
(defn list-devices [id] (if (available?) (live/list-devices id) (stub/list-devices id)))
(defn console-text [id] (if (available?) (live/console-text id) (stub/console-text id)))
(defn copy-to-clipboard! [s] (stub/copy-to-clipboard! s))
(defn device-toggle! [id] (stub/device-toggle! id))
(defn send-key! [id k] (if (available?) (live/send-key! id k) nil))
(defn images [] (if (available?) (live/images) []))
(defn lease-ip [mac] (if (available?) (live/lease-ip mac) nil))
(defn frame [] (if (available?) (live/frame) nil))
(defn settings [] (if (available?) (live/settings) (stub/settings)))
