;; jolt.hyperjay.ui.display — framebuffer surface, four explicit phases.
(ns jolt.hyperjay.ui.display
  (:require [jolt.hyperjay.vm.display :as vd]
            [jolt.hyperjay.ui.components.controls :as ctl]
            [jolt.hyperjay.ui.components.feedback :as fb]
            [jolt.hyperjay.ui.components.data :as data]))

(defn overlay-toolbar []
  [:row {:gap 4}
   (ctl/icon-button "fs" [:fullscreen] "Fullscreen")
   (ctl/icon-button "rel" [:release] "Release input")
   (ctl/icon-button "usb" [:usb] "USB devices")
   (ctl/icon-button "snap" [:snapshot] "Snapshot")])

(defn render [vm]
  (case (:phase vm)
    :stopped (fb/empty-state "Stopped" "Guest is off" "Start" (:cta vm))
    :booting [:vbox {:gap 8}
              (fb/status-spinner (:phase-text vm))
              (ctl/button "Cancel boot" (:cancel vm))]
    :running [:vbox {:gap 4}
              [:canvas {:width (:width vm) :height (:height vm) :surface true}]
              (overlay-toolbar)]
    :error   [:vbox {:gap 8}
              (data/table ["problem"] (mapv (fn [p] [p]) (:problems vm)))
              (ctl/button "Retry" (:retry vm))
              (ctl/button "Edit settings" (:edit vm))]))

(defn statusbar-items [vm]
  [{:label (str "phase " (name (:phase vm)))}
   {:label (str "input " (if (:input-capture vm) "captured" "free"))}])
