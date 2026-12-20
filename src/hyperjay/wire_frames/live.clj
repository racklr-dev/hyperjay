(ns hyperjay.wire-frames.live
  "Real VM backend for the wire-frames app: jolt-microvm handles, jolt-oci
  image lists, jolt-tapmasq leases/egress, jolt-sandbox snapshots, jolt-pty
  console. Every fn degrades to stub data when the guest or library is
  unavailable, so the surface always renders. available? is the switch the
  backend dispatch layer uses."
  (:require [jolt.microvm :as mv]
            [jolt.microvm.exec :as exec]
            [jolt.microvm.snapshot :as snap]
            [jolt.microvm.input :as input]
            [jolt.oci :as oci]
            [jolt.tapmasq :as tap]
            [jolt.pty :as pty]
            [jolt.libkrun.display :as kdisp]
            [hyperjay.wire-frames.stub-vm :as stub]
            [hyperjay.wire-frames.pure :as pure]))

(def vm-id "live")

(def vms (atom {}))  ; id -> {:handle h :opts o :dto d}

(def frames (atom nil))  ; latest guest scanout frame, swapped by the gpu sink
(def sig (atom 0))       ; bumped on every swap, so a renderer can skip idle frames
(defn gpu-sink [f] (reset! frames f) (swap! sig inc))
(defn frame-sig
  "The frame's signature: bumped whenever the gpu sink swaps in a new scanout,
     so a renderer that only draws on change can skip a frame when nothing moved."
  [] @sig)

(defn frame [] @frames)

(defn available?
  "KVM present and the microvm preflight passes."
  []
  (try (boolean (mv/check!)) (catch Exception _ false)))

(defn- dto [id {:keys [handle opts]}]
  (let [i (try (exec/info handle) (catch Exception _ {}))]
    {:id id :name (or (:name opts) id)
     :state (if (:running? i) :running :stopped)
     :os "linux" :arch (or (:arch opts) "x86_64")
     :mem-mib (or (:memory-mib opts) 2048) :cpus (or (:cpus opts) 2)
     :disk-mib (or (:disk-mib opts) 8192)
     :ip (:port i) :uptime-secs 0}))

(defn list-vms []
  (try (mapv (fn [[id e]] (dto id e)) @vms)
       (catch Exception _ (stub/list-vms))))

(defn get-vm [id] (first (filter #(= id (:id %)) (list-vms))))

(defn start-vm [id opts]
  (try (let [gpu (kdisp/gpu-device {:width 1280 :height 720 :sink gpu-sink})
         h (mv/start! (assoc opts :gpu-device gpu))]
         (swap! vms assoc id {:handle h :opts opts})
         id)
       (catch Exception _ (stub/start-vm id))))

(defn stop-vm [id]
  (try (when-let [h (:handle (@vms id))] (mv/stop! h)) id
       (catch Exception _ (stub/stop-vm id))))

(defn delete-vm [id] (swap! vms dissoc id) id)

(defn boot! [id opts] (start-vm id opts))

(defn tail-logs [id n]
  (try (let [f (java.io.File. (str (System/getProperty "user.home") "/.cache/jolt-microvm/" id "/guest.log"))]
         (if (.isFile f)
           (pure/tail {:logs (mapv (fn [l] {:ts nil :level :info :src "guest" :msg l}) (line-seq (java.io.BufferedReader. (java.io.FileReader. f))))} n)
           (stub/tail-logs id n)))
       (catch Exception _ (stub/tail-logs id n))))

(defn list-snapshots [id]
  (try (when-let [h (:handle (@vms id))]
         (mapv (fn [s] {:id s :vm-id id :name s :ts nil :size-mib 0}) (snap/list-snapshots h)))
       (catch Exception _ (stub/list-snapshots id))))

(defn save-snapshot! [id name] (snap/save-snapshot! (:handle (@vms id)) name))
(defn restore-snapshot! [id name] (snap/restore-snapshot! (:handle (@vms id)) name))
(defn delete-snapshot! [id name] (snap/delete-snapshot! (:handle (@vms id)) name))

(defn list-devices [id]
  (try (when-let [h (:handle (@vms id))]
         (concat (mapv (fn [m] {:id (str m) :vm-id id :kind :disk :detail (str m)}) (:mounts h))
                 [{:id "gpu" :vm-id id :kind :gpu :detail "virtio-gpu"}]))
       (catch Exception _ (stub/list-devices id))))

(defn console-text [id]
  (try (when-let [h (:handle (@vms id))] (pty/read-fd h 4096))
       (catch Exception _ (stub/console-text id))))

(defn send-key! [id k] (input/send-key! (:handle (@vms id)) k))

(defn images [] (try (oci/tags "docker.io" "library/alpine" {:n 20}) (catch Exception _ [])))

(defn lease-ip [mac] (try (tap/lease-ip (str (System/getProperty "user.home") "/.cache/jolt-microvm/leases") mac) (catch Exception _ nil)))

(defn settings []
  (try {:theme :dark :log-level :info :refresh-ms 1000 :kitty-blit? true
        :egress-allow true :adguard-allowlist []}
       (catch Exception _ (stub/settings))))
