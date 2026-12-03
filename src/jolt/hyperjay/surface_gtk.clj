;; surface-gtk — the GTK4 backend for jolt.hyperjay.surface. Delegates to the
;; existing GTK namespaces: display-window (top-level windows per warp),
;; display (the GL framebuffer canvas) and gtkx (modal windows, clipboard, a11y).
(ns jolt.hyperjay.surface-gtk
  (:require [jolt.hyperjay.surface :as surface]
            [jolt.hyperjay.display-window :as dw]
            [jolt.hyperjay.gtkx :as gtkx]))

(defn install! []
  (surface/install!
    {:window-open? dw/window-open?
     :raise!       dw/raise!
     :ensure-syncing! dw/ensure-syncing!
     :close-all!   dw/close-all!
     :copy!        gtkx/copy!
     :silence!     gtkx/silence-a11y!
     :modal-open!  (fn [opts] (gtkx/modal-open! (assoc opts :parent (gtkx/active-window))))
     :modal-close! gtkx/modal-close!
     :mount-fb!    (fn [_warp-id] nil)  ; framebuffer stays in the display window
     :close-fb!    (fn [_warp-id] nil)
     :send-input!  (fn [_warp-id _ev] nil)}))