;; The loom.
;;
;; Starts cards into running microVMs and keeps the vms — the fleet of live
;; threads — in a reactive atom the UI reads. Long work (boot, first-run apk
;; seeding, the ssh wait) runs on a task thread (future), never on the GTK
;; main thread, so the bench stays responsive while a card is being woven.
;;
;; A desktop card's :finish starts the guest desktop against the virtio-gpu
;; scanout and returns the frame source — {:ip :display-path :width :height} —
;; that the bench's embedded canvas reads from :display-path (a P6 PPM the
;; runner rewrites on every presented frame). No VNC server, no external viewer.
;;
;; shutdown! is the loom's off switch: the bench calls it when its window
;; closes, and it stops every thread — live VMs and VMs still booting on a
;; task — so no microVM outlives the process.
;;
;; Links:
;;   jolt-microvm (the boot engine)  https://github.com/racklr-dev/jolt-microvm
;;   the start! opts menu            https://github.com/racklr-dev/jolt-microvm/blob/6e282bf8e59031e08ec1c918d1851ae8e176eef5/src/jolt/microvm.clj#L466
(ns jolt.hyperjay.vm
  (:require [jolt.microvm :as vm]
            [jolt.microvm.desktop :as desktop]
            [jolt.hyperjay.cards :as cards]
            [glimmer.ratom :as r]))

(defonce vms
  "The vms: id -> {:id :card-id :name :state :vm :display :task :error}.

  :state walks :queued -> :booting -> :running, or :failed. :display is the
  desktop frame source for display cards (nil for :single-app). :task is the
  future doing this thread's slow work, so shutdown! can wait for it."
  (r/atom {}))

(defonce focus
  "The vm id the bench is focused on: its display fills the content pane, its
  details the inspector, and keyboard input routes to it. UI state, but kept
  here so display.clj and ui.clj can both read it without a dependency cycle."
  (r/atom nil))

(defonce frame-tick
  "Bumped by a background thread so the bench re-renders the framebuffer :label
  as new frames land (headless captures :label, not :cui/immediate)."
  (r/atom 0))

(doto (Thread. (fn [] (loop [] (Thread/sleep 500) (swap! frame-tick inc) (recur))))
  (.setDaemon true)
  (.start))

(defonce input-activity
  "uuid-id -> {:key N :mouse N :keyboard? bool :mouse? bool}. Live input
  telemetry: :key/:mouse bump on every send-key!/send-mouse-event!, and
  :keyboard?/:mouse? record whether the VM actually had an input file to write
  (the device is attached). The UI surfaces this so you can see whether input
  is connected and flowing without poking the guest."
  (r/atom {}))

(defn device-status
  "Which input devices are attached to the id's VM — the 'is it even connected'
  answer. Returns {:keyboard? bool :mouse? bool}; nil when there is no VM."
  [id]
  (when-let [v (get-in @vms [id :vm])]
    {:keyboard? (boolean (get-in v [:keyboard :path]))
     :mouse?    (boolean (get-in v [:mouse :path]))}))

(defn- note-input! [id kind ok]
  (swap! input-activity update id
         (fn [m]
           (-> (merge {:key 0 :mouse 0} m)
               (update kind (fnil inc 0))
               (assoc (if (= kind :key) :keyboard? :mouse?) (boolean ok))))))

(defn- next-id [] (keyword (gensym "vm-")))

(defn- err-str [e] (or (ex-message e) (str e)))

(defn- set-state! [id k v] (swap! vms assoc-in [id k] v))

(defn- take-vms!
  "Atomically remove and return every vm entry. Returns the map just removed.
   vms is a glimmer.ratom.RAtom (not a clojure.lang.IAtom, so compare-and-set!
  doesn't apply); its :state field is the host atom, and swap-vals! on that is
  the atomic read-and-replace. Watcher notification is deliberately skipped —
  at shutdown the window is gone and we don't want a re-render into it."
  []
  (first (swap-vals! (:state vms) (constantly {}))))

(defn- publish-vm!
  "Atomically publish a freshly booted VM v into id's entry, or refuse when the
  entry was stopped/cleared while the task was out. Returns v when published,
  nil when the caller must stop v itself. Atomic so a VM is never both missed
  by shutdown! and left for the process to leak."
  [id v]
  (let [m (swap! vms (fn [w] (if (get w id) (assoc-in w [id :vm] v) w)))]
    (when (= v (get-in m [id :vm])) v)))

;; -- start / stop --------------------------------------------------------------
(defn start-card!
  "Start a card map into the vms: boot a microVM on a task thread and move
  the thread through :queued/:booting to :running (or :failed). Returns the
  uuid id immediately; poll @vms for progress."
  [card]
  (let [id (next-id)]
    (swap! vms assoc id {:id id
                          :card card
                          :card-id (:id card)
                          :name (:name card)
                          :recipe (:recipe card)
                          :state :queued
                          :vm nil
                          :display nil
                          :task nil
                          :error nil})
    (set-state! id :task
        (future
          (try
            (set-state! id :state :booting)
            ;; The entire boot config: the card's :opts from cards.clj is handed
            ;; straight to jolt.microvm/start!. That's the only place hyperjay
            ;; decides WHAT boots — start! decides HOW (see the link above).
            (let [opts (merge {:project-dir (System/getProperty "user.dir")}
                              (:opts card))
                  v (vm/start! opts)]
              (if (publish-vm! id v)
                (let [disp (when-let [finish (:finish card)] (finish v))]
                  (set-state! id :display disp)
                  (set-state! id :state :running))
                ;; the thread was stopped while the task was out — unwind quietly
                (vm/stop! v)))
            (catch Exception e
              (when (get @vms id)
                (set-state! id :state :failed)
                (set-state! id :error (err-str e)))))
            nil))
    id))

(defn start!
  "Start a static card (by id) into the vms. See start-card!."
  [card-id]
  (if-let [card (cards/card-by-id card-id)]
    (start-card! card)
    (throw (ex-info "unknown card" {:card-id card-id
                                    :known (cards/card-ids)}))))

(defn pause!
  "Pause a running vm; state :paused. libkrun exposes no suspend primitive, so this is a state transition (the vm keeps running under libkrun) until the lib gains one."
  [id]
  (when (get @vms id) (set-state! id :state :paused)))

(defn resume!
  "Resume a paused vm; state :running."
  [id]
  (when (get @vms id) (set-state! id :state :running)))

(defn delete!
  "Delete a vm: stop it and drop the entry (like qemu rm)."
  [id]
  (when-let [v (get-in @vms [id :vm])]
    (try (vm/stop! v) (catch Exception _)))
  (when (= id @focus) (reset! focus nil))
  (swap! vms dissoc id))

(defn stop!
  "Stop a vm thread: stop the VM if it is alive, then drop its entry."
  [id]
  (when-let [v (get-in @vms [id :vm])]
    (try (vm/stop! v) (catch Exception _)))
  (when (= id @focus) (reset! focus nil))
  (swap! vms dissoc id))

(defn reboot!
  "Re-thread a running vm thread: reboot the VM in place, then re-establish
  the desktop (the TAP lease — and hence the guest IP — changes on every boot)."
  [id]
  (when-let [entry (get @vms id)]
    (let [card (:card entry)]
      ;; reflect the reboot in the UI immediately; the slow stop+start happens
      ;; on the task thread.
      (set-state! id :state :booting)
      (set-state! id :display nil)
      (set-state! id :task
        (future
          (try
            (let [new-vm (vm/reboot! (:vm entry))]
              (if (publish-vm! id new-vm)
                (let [disp (when-let [finish (:finish card)] (finish new-vm))]
                  (set-state! id :display disp)
                  (set-state! id :state :running))
                ;; stopped while the reboot was in flight — stop the fresh VM
                (vm/stop! new-vm)))
            (catch Exception e
              (when (get @vms id)
                (set-state! id :state :failed)
                (set-state! id :error (err-str e)))))
            nil)))))

(defn refresh!
  "Heal a running thread without a reboot: stop the in-guest desktop, restart
  it, and re-derive the frame source. Fixes a dead or confused desktop in place."
  [id]
  (when-let [entry (get @vms id)]
    (let [card (:card entry)
          v (:vm entry)]
      (set-state! id :display nil)
      (set-state! id :state :booting)
      (set-state! id :task
        (future
          (try
            (desktop/stop-desktop! v)
            ;; the thread may have been stopped while the desktop restarted — don't
            ;; re-create its entry then (no new VM is at stake, so a plain check
            ;; is enough; shutdown!/stop! still own v)
            (when (get @vms id)
              (let [disp (when-let [finish (:finish card)] (finish v))]
                (set-state! id :display disp)
                (set-state! id :state :running)))
            (catch Exception e
              (when (get @vms id)
                (set-state! id :state :failed)
                (set-state! id :error (err-str e)))))
            nil)))))

(defn shutdown!
  "The loom's off switch, called when the bench window closes. Stops every live
  VM and empties the vms. In-flight boot tasks stop their own VM once they
  see their entry is gone (publish-vm! refuses), and we wait for them. Nothing
  is left running for the exiting process to leak."
  []
  (let [old (take-vms!)
        live-vms (into [] (keep :vm) (vals old))
        tasks (into [] (keep :task) (vals old))]
    (doseq [v live-vms] (try (vm/stop! v) (catch Exception _)))
    (doseq [s tasks]
      (try (deref s 300000 ::timeout) (catch Exception _)))
    (reset! vms {})
    (reset! focus nil)
    :shutdown))

(defn attach!
  "Attach the terminal to a vm thread's console (jolt-pty)."
  [id]
  (when-let [v (get-in @vms [id :vm])]
    (vm/attach! v)))

(defn send-key!
  "Forward a Linux key press/release to a vm thread's virtual keyboard. The
  VM must have been started with :keyboard (the desktop cards set it). Returns
  true when the keyboard was wired; also bumps input-activity."
  [id code pressed?]
  (when-let [v (get-in @vms [id :vm])]
    (let [ok (vm/send-key! v code pressed?)]
      (note-input! id :key ok)
      ok)))

(defn send-mouse-event!
  "Forward one Linux input event to a vm thread's virtual touchscreen/mouse.
  The VM must have been started with :mouse (the desktop cards set it). Returns
  true when the mouse was wired; also bumps input-activity."
  [id {:keys [type code value]}]
  (when-let [v (get-in @vms [id :vm])]
    (let [ok (vm/send-mouse-event! v {:type type :code code :value value})]
      (note-input! id :mouse ok)
      ok)))

(defn- stamp-name []
  (str "stamp-" (.format (java.text.SimpleDateFormat. "yyyyMMdd-HHmmss")
                         (java.util.Date.))))

(defn stamp!
  "Stamp a vm thread: save a timestamped snapshot, no name to remember. Runs
  the rootfs copy inline, so call it off the GTK main thread. Returns the name."
  [id]
  (when-let [v (get-in @vms [id :vm])]
    (let [base (stamp-name)
          name (loop [n 0]
                 (let [candidate (if (zero? n) base (str base "-" n))]
                   (if (some #{candidate} (vm/list-snapshots v))
                     (recur (inc n))
                     candidate)))]
      (vm/save-snapshot! v name)
      name)))

(defn snapshot!
  "Save a named snapshot of a vm thread. Runs the rootfs copy inline, so call
  it off the GTK main thread. Returns the name."
  [id name]
  (when-let [v (get-in @vms [id :vm])]
    (vm/save-snapshot! v name)
    name))

(defn snapshots
  "List a vm thread's snapshots (sorted)."
  [id]
  (if-let [v (get-in @vms [id :vm])]
    (vm/list-snapshots v)
    []))

(defn delete-snapshot!
  "Delete a vm thread's snapshot. Runs the tree delete inline, so call it off
  the GTK main thread. Returns the name."
  [id name]
  (when-let [v (get-in @vms [id :vm])]
    (vm/delete-snapshot! v name)
    name))

(defn restore-snapshot!
  "Restore a vm thread from a snapshot: stop the VM, restore the snapshot over
  the cached base, and boot a fresh VM from it — the snapshot takes effect on
  this next boot. Slow, so it runs on the task thread; the vms move through
  :booting back to :running. Returns :restoring."
  [id name]
  (when-let [entry (get @vms id)]
    (let [v (:vm entry)
          card (:card entry)]
      ;; fail fast before stopping the VM — a missing snapshot must not stop a
      ;; healthy vm
      (when-not (some #{name} (vm/list-snapshots v))
        (throw (ex-info "snapshot does not exist" {:name name})))
      (set-state! id :state :booting)
      (set-state! id :display nil)
      (set-state! id :task
        (future
          (try
            (vm/stop! v)
            (vm/restore-snapshot! v name)
            (let [new-vm (vm/start! (:opts v))]
              (if (publish-vm! id new-vm)
                (let [disp (when-let [finish (:finish card)] (finish new-vm))]
                  (set-state! id :display disp)
                  (set-state! id :state :running))
                (vm/stop! new-vm)))
            (catch Exception e
              (when (get @vms id)
                (set-state! id :state :failed)
                (set-state! id :error (err-str e)))))
          nil))
      :restoring)))
