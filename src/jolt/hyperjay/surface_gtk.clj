;; surface-gtk — the GTK4 backend for jolt.hyperjay.surface. Delegates to the
;; existing GTK namespaces: display-window (top-level windows per warp),
;; display (the GL framebuffer canvas) and gtkx (modal windows, clipboard, a11y).
(ns jolt.hyperjay.surface-gtk
  (:require [jolt.hyperjay.surface :as surface]
            [jolt.hyperjay.display-window :as dw]
            [jolt.hyperjay.gtkx :as gtkx]))

(defn- detached-display [id entry]
  "The middle pane for a running display thread: the framebuffer lives in its own
  top-level window, so this is a pointer back to it."
  [:vbox {:spacing 8 :margin 12 :hexpand true :vexpand true :valign :center :halign :center}
   [:label {:markup [:span {:foreground "#8e939d"} (str "The guest display for " (:name entry) " is shown in its own window.")] :wrap true :xalign 0.5}]
   [:button {:label "Raise display window" :on-click #(surface/raise! id)}]])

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
     :send-input!  (fn [_warp-id _ev] nil)
     :framebuffer  (fn [id entry] (when (dw/window-open? id) (detached-display id entry)))}))