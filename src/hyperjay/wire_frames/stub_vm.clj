(ns hyperjay.wire-frames.stub-vm
  "A stubbed VM: no libkrun, no jolt-exec — just canned DTO-shaped data so the
  wire-frames screens can render without a real guest. Every side effect routes
  through a pure formalism in hyperjay.wire-frames.pure over a single state-map
  atom, so the action layer is isolated and writ-covered."
  (:require [hyperjay.wire-frames.pure :as pure]
            [hyperjay.wire-frames.image-ref :as iref]))

(def vm-id "stub-vm-01")

(defonce state
  (atom {:vms [{:id vm-id :name "alpine-dev" :state :running :os "linux" :arch "x86_64"
                :mem-mib 2048 :cpus 2 :disk-mib 8192 :ip "10.0.2.15" :uptime-secs 3600}
               {:id "stub-vm-02" :name "nix-builder" :state :stopped :os "linux" :arch "x86_64"
                :mem-mib 4096 :cpus 4 :disk-mib 16384 :ip nil :uptime-secs 0}
               {:id "stub-vm-03" :name "win-test" :state :error :os "windows" :arch "x86_64"
                :mem-mib 8192 :cpus 8 :disk-mib 65536 :ip nil :uptime-secs 0}]
         :logs [{:ts "2026-12-19T20:00:01Z" :level :info  :src "kernel"  :msg "boot complete"}
                {:ts "2026-12-19T20:00:02Z" :level :warn  :src "net"     :msg "dhcp lease 10.0.2.15"}
                {:ts "2026-12-19T20:05:11Z" :level :error :src "gpu"     :msg "drm modeset retry 1"}
                {:ts "2026-12-19T20:05:12Z" :level :info  :src "gpu"     :msg "modeset ok 1920x1080"}]
         :snapshots [{:id "snap-1" :vm-id vm-id :name "before-upgrade" :ts "2026-12-18T09:00:00Z" :size-mib 2048}
                     {:id "snap-2" :vm-id vm-id :name "clean-boot"     :ts "2026-12-19T08:30:00Z" :size-mib 2048}]
         :devices [{:id "dev-1" :vm-id vm-id :kind :disk :detail "8G qcow2"}
                   {:id "dev-2" :vm-id vm-id :kind :net  :detail "virtio-nic"}
                   {:id "dev-3" :vm-id vm-id :kind :gpu  :detail "virtio-gpu"}]
         :sandboxes [] :builds [] :tokens [] :policies [] :console ""}))

(def default-state @state)

(defn reset-fixture! [] (reset! state default-state))

(defn list-vms [] (:vms @state))
(defn get-vm [id] (first (filter #(= id (:id %)) (list-vms))))
(defn start-vm [id] (swap! state pure/start id) id)
(defn stop-vm  [id] (swap! state pure/stop id) id)
(defn delete-vm [id] (swap! state pure/delete id) id)
(defn tail-logs [id n] (pure/tail @state n))
(defn list-snapshots [id] (pure/snapshots-for @state id))
(defn save-snapshot! [id name]
  (swap! state #(-> % (update :snapshots conj {:id (str "snap-" (count (:snapshots %))) :vm-id id :name name :ts (str (java.util.Date.)) :size-mib 2048})))
  name)
(defn delete-snapshot! [id name]
  (swap! state #(update % :snapshots (fn [xs] (vec (remove (fn [s] (= (:name s) name)) xs)))))
  name)
(defn list-devices [id] (pure/devices-for @state id))
(defn console-text [id] (if (seq (:console @state)) (:console @state) "[stub console] alpine-dev login: root\n# "))
(defn settings [] {:theme :dark :log-level :info :refresh-ms 1000 :kitty-blit? true})

;; ---- action side effects, all via pure formalisms ----
(defn run-sandbox! [draft] (swap! state pure/run-sandbox draft) (last (:sandboxes @state)))
(defn cancel-sandbox! [id] (swap! state pure/cancel-sandbox id) id)
(defn rerun-sandbox! [id] (swap! state pure/rerun-sandbox id) id)
(defn create-vm! [name image] (swap! state pure/create-vm name image) (last (:vms @state)))
(defn build-flake! [f] (swap! state pure/build-flake) (last (:builds @state)))
(defn add-output! [] (swap! state pure/add-output) nil)
(defn create-token! [draft] (swap! state pure/create-token draft) (:name draft))
(defn mint-vm-token! [] (swap! state pure/mint-vm-token (System/currentTimeMillis)) (:minted @state))
(defn save-policy! [draft] (swap! state pure/save-policy draft) (:name draft))
(defn duplicate-policy! [draft] (swap! state pure/duplicate-policy draft) nil)
(defn revoke-token! [name] (swap! state pure/revoke-token name) name)
(defn device-toggle! [id] (swap! state pure/device-toggle id) id)
(defn send-key! [id k] (swap! state pure/send-key id k) k)
(defn set-validation-mode! [m] (swap! state pure/set-validation-mode m) m)
(defn set-principal-kind! [k] (swap! state pure/set-principal-kind k) k)
(defn choose-path! [] "/home/jm/flake.nix")
(defn copy-to-clipboard! [s] (println "clipboard:" s) s)

;; ---- image picker data (§5.1 of the remediation spec) -------------------
(def catalog
  [{:ref "alpine:3.20" :name "Alpine" :desc "Minimal musl base"
    :official? true :os :linux :arch ["amd64" "arm64"] :size "3.2 MB"
    :tags ["3.20" "3.19" "latest"]}
   {:ref "debian:bookworm-slim" :name "Debian" :desc "Stable glibc base"
    :official? true :os :linux :arch ["amd64" "arm64"] :size "74 MB"
    :tags ["bookworm-slim" "bookworm" "latest"]}
   {:ref "ubuntu:24.04" :name "Ubuntu" :desc "LTS desktop/server"
    :official? true :os :linux :arch ["amd64" "arm64"] :size "78 MB"
    :tags ["24.04" "24.10" "latest"]}
   {:ref "ghcr.io/owner/app:v1" :name "Owner App" :desc "Custom app image"
    :official? false :os :linux :arch ["amd64"] :size "120 MB"
    :tags ["v1" "v2" "latest"]}])

(defn catalog-images [] catalog)

(defn search-images [q]
  (let [q (clojure.string/lower-case (str q))]
    (filterv #(or (clojure.string/includes? (clojure.string/lower-case (:ref %)) q)
                  (clojure.string/includes? (clojure.string/lower-case (:name %)) q)
                  (clojure.string/includes? (clojure.string/lower-case (:desc %)) q))
             catalog)))

(defn local-images []
  [{:ref "alpine:3.20" :size "3.2 MB" :used-by 1
    :created-at "2026-12-20T09:00:00Z" :cached? true}])

(defn resolve-manifest [ref]
  (let [{:keys [digest]} (iref/split-ref ref)]
    {:ref ref
     :digest (or digest (str "sha256:" (apply str (take 64 (cycle "0123456789abcdef")))))
     :os :linux :arch "amd64" :size "3.2 MB" :entrypoint "/sbin/init"
     :mutable? (nil? digest)}))

(defn pull-image! [ref {:keys [on-progress on-done on-error]}]
  (try
    (when on-progress (on-progress 0.2 "resolving"))
    (when on-progress (on-progress 0.6 "pulling layers"))
    (when on-progress (on-progress 1.0 "done"))
    (when on-done (on-done {:ref ref}))
    true
    (catch Exception e (when on-error (on-error (ex-message e))) false)))
