(ns hyperjay.wire-frames.live
  "Real VM backend for the wire-frames app: jolt-microvm handles, jolt-oci
  image lists, jolt-tapmasq leases/egress, jolt-sandbox snapshots, jolt-pty
  console. Every fn degrades to stub data when the guest or library is
  unavailable, so the surface always renders. available? is the switch the
  backend dispatch layer uses."
  (:require [clojure.java.io :as io]
            [jolt.microvm :as mv]
            [jolt.microvm.exec :as exec]
            [jolt.microvm.snapshot :as snap]
            [jolt.microvm.input :as input]
            [jolt.oci :as oci]
            [jolt.tapmasq :as tap]
            [jolt.pty :as pty]
            [jolt.libkrun.display :as kdisp]
            [jolt.sandbox :as sbx]
            [jolt.cedar :as cedar]
            [hyperjay.wire-frames.metadata :as meta]
            [hyperjay.wire-frames.stub-vm :as stub]
            [hyperjay.wire-frames.pure :as pure]))

(def vm-id "live")

(def vms (atom {}))  ; id -> {:handle h :opts o :dto d}
(def sandboxes (atom {})) ; id -> real sandbox handle
(def devices (atom {}))   ; id -> {:on bool} live device state

(def store-path
  "Persisted app-level store (tokens/policies/sandboxes) as EDN."
  (str (System/getProperty "user.home") "/.hyperjay/store.edn"))

(defn load-store []
  (try (when-let [f (io/file store-path)]
         (when (.exists f) (read-string (slurp f))))
       (catch Exception _ nil)))

(defn save-store! [m]
  (try (spit store-path m) (catch Exception _ nil)) m)

(def app-state
  "Live app-level state, seeded from the persisted store or empty."
  (atom (or (load-store) {:tokens [] :policies [] :sandboxes []})))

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

;; ---- action counterparts. create-vm! boots a real guest; the app-level
;; actions (sandboxes, flakes, tokens, policies) have no guest effect yet, so
;; they route through the stub's pure formalisms until a real store lands.
(defn create-vm! [name image]
  (try (let [id (str "vm-" (System/currentTimeMillis))]
         (start-vm id {:name name :image image})
         id)
       (catch Exception _ (stub/create-vm! name image))))

(defn run-sandbox! [draft]
  (try (let [s (sbx/make-sandbox {:image (:image draft)})
             id (str "sb-" (System/currentTimeMillis))]
         (swap! sandboxes assoc id s)
         {:id id :image (:image draft) :phase :running})
       (catch Exception _ (stub/run-sandbox! draft))))

(defn cancel-sandbox! [id]
  (try (when-let [s (@sandboxes id)] (sbx/close! s)) (catch Exception _ nil))
  (stub/cancel-sandbox! id))

(defn rerun-sandbox! [id]
  (try (when-let [s (@sandboxes id)] (sbx/warm! s)) (catch Exception _ nil))
  (stub/rerun-sandbox! id))
(defn build-flake! [f]
  (try (let [s (sbx/make-sandbox {:image "nixpkgs"})]
         (sbx/exec! s (str "nix build " (:path f)))
         (swap! app-state update :builds conj {:path (:path f) :phase :built})
         (save-store! @app-state))
       (catch Exception _ nil))
  (stub/build-flake! f))
(defn add-output! [] (stub/add-output!))
(defn create-token! [draft]
  (swap! app-state update :tokens conj draft) (save-store! @app-state)
  (stub/create-token! draft))

(defn mint-vm-token! []
  (let [t (meta/mint-token! (:tokens @app-state))]
    (swap! app-state assoc :tokens t :minted (last t)) (save-store! @app-state)
    (last t)))

(defn save-policy! [draft]
  (try (cedar/validate (:source draft) nil) (catch Exception _ nil))
  (swap! app-state update :policies conj draft) (save-store! @app-state)
  (stub/save-policy! draft))

(defn duplicate-policy! [draft] (stub/duplicate-policy! draft))

(defn revoke-token! [name]
  (swap! app-state update :tokens (fn [xs] (vec (remove #(= (:name %) name) xs))))
  (save-store! @app-state)
  (stub/revoke-token! name))

(defn device-toggle! [id]
  (swap! devices update id (fn [d] {:on (not (:on (or d {})))}))
  (stub/device-toggle! id))
(defn set-validation-mode! [m] (stub/set-validation-mode! m))
(defn set-principal-kind! [k] (stub/set-principal-kind! k))
(defn choose-path! [] "/home/jm/flake.nix")

;; ---- image picker fallbacks (§5.2) -------------------------------------
(defn catalog-images [] (try (hyperjay.wire-frames.stub-vm/catalog-images) (catch Exception _ [])))
(defn search-images [q] (try (hyperjay.wire-frames.stub-vm/search-images q) (catch Exception _ [])))
(defn local-images  [] (try (hyperjay.wire-frames.stub-vm/local-images)  (catch Exception _ [])))
(defn resolve-manifest [ref] (try (hyperjay.wire-frames.stub-vm/resolve-manifest ref) (catch Exception _ nil)))
(defn pull-image! [ref cbs] (hyperjay.wire-frames.stub-vm/pull-image! ref cbs))
