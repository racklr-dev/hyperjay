(ns hyperjay.wire-frames.stub-vm
  "A stubbed VM: no libkrun, no jolt-exec — just canned DTO-shaped data so the
  wire-frames screens can render without a real guest. Every fn here is pure
  or atom-backed; swap this namespace for the real VM client later."
  (:require [hyperjay.wire-frames.pure :as pure]))

(def vm-id "stub-vm-01")

(def vms
  (atom [{:id vm-id :name "alpine-dev" :state :running :os "linux" :arch "x86_64"
          :mem-mib 2048 :cpus 2 :disk-mib 8192 :ip "10.0.2.15" :uptime-secs 3600}
         {:id "stub-vm-02" :name "nix-builder" :state :stopped :os "linux" :arch "x86_64"
          :mem-mib 4096 :cpus 4 :disk-mib 16384 :ip nil :uptime-secs 0}
         {:id "stub-vm-03" :name "win-test" :state :error :os "windows" :arch "x86_64"
          :mem-mib 8192 :cpus 8 :disk-mib 65536 :ip nil :uptime-secs 0}]))

(defn list-vms [] @vms)

(defn get-vm [id] (first (filter #(= id (:id %)) (list-vms))))

(defn start-vm [id] (swap! vms #(pure/start % id)) id)
(defn stop-vm  [id] (swap! vms #(pure/stop % id)) id)
(defn delete-vm [id] (swap! vms #(pure/delete % id)) id)

(def logs
  (atom [{:ts "2026-12-19T20:00:01Z" :level :info  :src "kernel"  :msg "boot complete"}
         {:ts "2026-12-19T20:00:02Z" :level :warn  :src "net"     :msg "dhcp lease 10.0.2.15"}
         {:ts "2026-12-19T20:05:11Z" :level :error :src "gpu"     :msg "drm modeset retry 1"}
         {:ts "2026-12-19T20:05:12Z" :level :info  :src "gpu"     :msg "modeset ok 1920x1080"}]))

(defn tail-logs [id n] (pure/tail {:logs @logs} n))

(def snapshots
  (atom [{:id "snap-1" :vm-id vm-id :name "before-upgrade" :ts "2026-12-18T09:00:00Z" :size-mib 2048}
         {:id "snap-2" :vm-id vm-id :name "clean-boot"     :ts "2026-12-19T08:30:00Z" :size-mib 2048}]))

(defn list-snapshots [id] (pure/snapshots-for {:snapshots @snapshots} id))

(defn save-snapshot! [id name]
  (swap! snapshots conj {:id (str "snap-" (count @snapshots)) :vm-id id :name name
                         :ts (str (java.util.Date.)) :size-mib 2048})
  name)

(defn delete-snapshot! [id name]
  (swap! snapshots #(remove (fn [s] (= (:name s) name)) %))
  name)

(def devices
  (atom [{:id "dev-1" :vm-id vm-id :kind :disk   :detail "8G qcow2"}
         {:id "dev-2" :vm-id vm-id :kind :net    :detail "virtio-nic"}
         {:id "dev-3" :vm-id vm-id :kind :gpu    :detail "virtio-gpu"}]))

(defn list-devices [id] (pure/devices-for {:devices @devices} id))

(defn console-text [id] "[stub console] alpine-dev login: root\n# ")

(defn settings [] {:theme :dark :log-level :info :refresh-ms 1000 :kitty-blit? true})

;; ---- stub backends for wired action handlers (tasks faraday-wire-01..11) ----

(def sandboxes (atom []))
(defn run-sandbox! [draft]
  (let [id (str "sb-" (count @sandboxes))]
    (swap! sandboxes conj (assoc draft :id id :phase :running))
    id))

(defn create-vm! [name image]
  (let [id (str "stub-vm-" (inc (count @vms)))]
    (swap! vms conj {:id id :name name :state :stopped :os "linux" :arch "x86_64"
                     :mem-mib 2048 :cpus 2 :disk-mib 8192 :ip nil :uptime-secs 0 :image image})
    id))

(defn choose-path! [] "/home/jm/flake.nix")

(def builds (atom []))
(defn build-flake! [f]
  (let [id (str "build-" (count @builds))]
    (swap! builds conj {:id id :phase :building :source f})
    id))

(def tokens (atom []))
(defn create-token! [draft] (swap! tokens conj draft) (:name draft))
(defn mint-vm-token! [] (str "hjay-vm-" (System/currentTimeMillis)))

(def policies (atom []))
(defn save-policy! [draft]
  (let [id (str "pol-" (count @policies))]
    (swap! policies conj (assoc draft :id id :validation :valid))
    id))
(defn duplicate-policy! [draft]
  (save-policy! (assoc draft :name (str (:name draft) "-copy"))))

(defn copy-to-clipboard! [s] (println "clipboard:" s) s)

(defn send-key! [id k] (println "key->" id k) k)
(defn cancel-sandbox! [id] (swap! sandboxes (fn [xs] (remove (fn [s] (= (:id s) id)) xs))) id)
(defn rerun-sandbox! [id] (when-let [s (first (filter #(= (:id %1) id) @sandboxes))] (swap! sandboxes #(conj % (assoc s :id (str "sb-" (count @sandboxes)) :phase :running))) id))
(defn revoke-token! [name] (swap! tokens (fn [xs] (remove (fn [t] (= (:name t) name)) xs))) name)
(defn device-toggle! [id] (swap! devices (fn [xs] (map (fn [d] (if (= (:id d) id) (update d :enabled? not) d)) xs))) id)
