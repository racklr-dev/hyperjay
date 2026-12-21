(ns hyperjay.wire-frames.backend
  "Dispatch layer: the wire-frames app talks to this, which routes to the
  live jolt backend when KVM/preflight is up and to the stub otherwise, so
  the surface renders identically with or without a guest."
  (:require [hyperjay.wire-frames.live :as live]
            [hyperjay.wire-frames.stub-vm :as stub]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cards :as cards]))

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
(defn send-key! [id k] (if (available?) (live/send-key! id k) nil))
(defn images [] (if (available?) (live/images) []))
(defn lease-ip [mac] (if (available?) (live/lease-ip mac) nil))
(defn frame [& [id]] (if (available?) (live/frame) nil))  ; id reserved for per-vm frames
(defn settings [] (if (available?) (live/settings) (stub/settings)))

;; ---- action side effects: live where a guest effect exists, stub otherwise ----
;; ---- create: the wizard bridge. A spec map {:name :profile :image :cpus
;; :memory-mib} builds a card via cards/make-card and boots it through the
;; loom (jolt.hyperjay.vm/start-card!), returning {:id :state :booting}. The
;; legacy (name image) arity keeps the sandbox screens working. ----
(defn create-vm!
  ([{:keys [profile image cpus memory-mib name] :as spec}]
   (if-not (and profile image)
     (throw (ex-info "create-vm! needs :profile and :image" {:spec spec}))
     (if (available?)
       (let [card  (cards/make-card profile image)
             opts  (cond-> (merge (:opts card) {:name (or name (:name card))})
                     cpus       (assoc :cpus cpus)
                     memory-mib (assoc :memory-mib memory-mib))
             id    (str "vm-" (System/currentTimeMillis))]
         (live/start-vm id opts)
         {:id id :state :booting})
       (let [v (stub/create-vm! (or name "vm") (or image "alpine:3.20"))]
         {:id (:id v) :state :booting}))))
  ([name image] (if (available?) (live/create-vm! name image) (stub/create-vm! name image))))

(defn pause-vm  [id] (loom/pause!  id) id)
(defn resume-vm [id] (loom/resume! id) id)
(defn reboot-vm [id] (loom/reboot! id) id)
(defn send-mouse! [id ev] (loom/send-mouse-event! id ev))
(defn run-sandbox! [draft] (if (available?) (live/run-sandbox! draft) (stub/run-sandbox! draft)))
(defn cancel-sandbox! [id] (if (available?) (live/cancel-sandbox! id) (stub/cancel-sandbox! id)))
(defn rerun-sandbox! [id] (if (available?) (live/rerun-sandbox! id) (stub/rerun-sandbox! id)))
(defn build-flake! [f] (if (available?) (live/build-flake! f) (stub/build-flake! f)))
(defn add-output! [] (if (available?) (live/add-output!) (stub/add-output!)))
(defn create-token! [draft] (if (available?) (live/create-token! draft) (stub/create-token! draft)))
(defn mint-vm-token! [] (if (available?) (live/mint-vm-token!) (stub/mint-vm-token!)))
(defn save-policy! [draft] (if (available?) (live/save-policy! draft) (stub/save-policy! draft)))
(defn duplicate-policy! [draft] (if (available?) (live/duplicate-policy! draft) (stub/duplicate-policy! draft)))
(defn revoke-token! [name] (if (available?) (live/revoke-token! name) (stub/revoke-token! name)))
(defn device-toggle! [id] (if (available?) (live/device-toggle! id) (stub/device-toggle! id)))
(defn set-validation-mode! [m] (if (available?) (live/set-validation-mode! m) (stub/set-validation-mode! m)))
(defn set-principal-kind! [k] (if (available?) (live/set-principal-kind! k) (stub/set-principal-kind! k)))
(defn choose-path! [] (if (available?) (live/choose-path!) (stub/choose-path!)))


;; ---- image picker dispatch (§5.3) --------------------------------------
(defn catalog-images [] (if (available?) (live/catalog-images) (stub/catalog-images)))
(defn search-images [q] (if (available?) (live/search-images q) (stub/search-images q)))
(defn local-images [] (if (available?) (live/local-images) (stub/local-images)))
(defn resolve-manifest [ref] (if (available?) (live/resolve-manifest ref) (stub/resolve-manifest ref)))
(defn pull-image! [ref cbs] (if (available?) (live/pull-image! ref cbs) (stub/pull-image! ref cbs)))
