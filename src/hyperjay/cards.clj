(ns hyperjay.cards
  "Card construction for the live backend (extracted from old.jolt)."
  (:require [hyperjay.wire-frames.stub-vm :as stub]))
(def profiles
  {:x11-desktop {:title "X11 desktop" :icon :monitor :description "Xorg + openbox + xterm"}
   :wayland-desktop {:title "Wayland desktop" :icon :monitor :description "Weston/Sway"}
   :single-x11-app {:title "Single X11 app" :icon :app-window :description "One app fullscreen"}
   :xfce4-desktop {:title "XFCE4 desktop" :icon :layout :description "Full desktop"}
   :headless {:title "Headless" :icon :terminal :description "Serial console only"}})
(defn make-card [profile image] {:profile profile :image image})
