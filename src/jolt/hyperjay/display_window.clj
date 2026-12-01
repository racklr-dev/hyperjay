;; The display windows — one native top-level GtkWindow per running warp thread
;; that has a desktop display.
;;
;; Where the bench used to embed a single :gl-area in its content pane and re-aim
;; it at loom/focus, each warp now owns its own window: a GtkWindow whose sole
;; child is a :gl-area wired by display/canvas-handlers to that warp id. This is
;; the same "mount a reactive tree into a raw window" seam the wizard modal uses
;; (gtkx/modal-open!), except the window is a plain top-level one, not a modal.
;;
;; Lifecycle follows the warp map, not the bench's focus: ensure-syncing! installs
;; a watch on loom/warp that schedules sync! onto the GTK main loop (via
;; glimmer.backend/schedule, the same marshalling glimmer uses for off-thread
;; ratom writes). sync! opens a window for every running display thread that
;; lacks one and closes every window whose thread is gone or no longer
;; presenting. Window state lives in a reactive atom so the bench's content pane
;; re-renders when a window appears or disappears.
(ns jolt.hyperjay.display-window
  (:require [glimmer.core :as ui]
            [glimmer.backend :as b]
            [glimmer.ratom :as r]
            [glimmer-gtk.ffi :as g]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.display :as display]
            [jolt.hyperjay.gtkx :as gtkx]))

(defonce windows
  "warp-id -> {:window GtkWindow* :root mounted-root-atom}. The open display
  windows, one per running display warp. Reactive so the bench re-renders as
  windows open and close."
  (r/atom {}))

(defn open!
  "Open a top-level GtkWindow showing warp-id's framebuffer, when the warp is
  running with a display and no window is open for it yet. Call on the GTK main
  loop. Idempotent."
  [warp-id]
  (when-not (get @windows warp-id)
    (let [entry (get @loom/warp warp-id)
          d (:display entry)]
      (when (and entry (= :running (:state entry)) d (:display-path d))
        (let [win (g/g-object-ref-sink (g/gtk-window-new))]
          (g/gtk-window-set-title win (str (:name entry) " — display"))
          (g/gtk-window-set-default-size win (long (or (:width d) 640))
                                             (long (or (:height d) 480)))
          (let [root (ui/mount win :window [:gl-area (display/canvas-handlers warp-id)])]
            (g/gtk-window-present win)
            (swap! windows assoc warp-id {:window win :root root})))))))

(defn close!
  "Close warp-id's display window, if one is open: unmount the tree (detaching
  its reactive subscriptions), then destroy the window. Idempotent."
  [warp-id]
  (when-let [{:keys [window root]} (get @windows warp-id)]
    (swap! windows dissoc warp-id)
    (when root
      (try (ui/unmount! root window :window)
           (catch Throwable _ nil)))
    (gtkx/gtk-window-destroy window)))

(defn close-all!
  "Close every open display window. The bench's shutdown hook, called after the
  GTK loop ends, so no display window outlives the process."
  []
  (doseq [id (keys @windows)]
    (close! id)))

(defn raise!
  "Present warp-id's display window (bring it to the front and focus it)."
  [warp-id]
  (when-let [{:keys [window]} (get @windows warp-id)]
    (g/gtk-window-present window)))

(defn window-open?
  "True when warp-id currently has an open display window."
  [warp-id]
  (boolean (get @windows warp-id)))

(defn sync!
  "Reconcile the open display windows with the warp map: open a window for every
  running display thread that lacks one, close every window whose thread is gone
  or no longer presenting. Runs on the GTK main loop (called via schedule)."
  []
  (let [wanted (into #{} (keep (fn [[id e]]
                                 (when (and (= :running (:state e))
                                            (get-in e [:display :display-path]))
                                   id)))
                     @loom/warp)]
    (doseq [id (keys @windows)]
      (when-not (contains? wanted id)
        (close! id)))
    (doseq [id wanted]
      (when-not (get @windows id)
        (open! id)))))

(defonce ^:private syncing? (atom false))

(defn ensure-syncing!
  "Install (once) a watch on loom/warp that schedules sync! onto the GTK main
  loop whenever the warp map changes, so display windows follow boot/cut/reboot
  without the UI tree owning the side effect. Safe to call before or after the
  GTK loop starts — the watch posts a g_idle_add that fires once it runs."
  []
  (when (compare-and-set! syncing? false true)
    (add-watch (:state loom/warp) ::display-windows
               (fn [_k _ref _old _new]
                 (b/schedule sync!)))))
