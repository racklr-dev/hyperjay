(ns jolt.hyperjay.vm-window
  "A detached VM window: its own CUI rendering one vm's framebuffer with
  keyboard/mouse forwarded to the guest. Spawned by the bench's Detach button."
  (:require [glimmer.core :as ui]
            [jolt.hyperjay.cui :as cui]
            [jolt.hyperjay.surface-cui :as sc]
            [jolt.hyperjay.vm :as loom]))

(defn -main [id & _]
  (cui/install!)
  (sc/install!)
  (reset! loom/focus (keyword id))
  (ui/run (fn [] [:vbox {:spacing 4 :margin 4 :hexpand true :vexpand true}
                  [:label {:label (str "VM " id " — esc to close")}]
                  (jolt.hyperjay.surface/framebuffer (keyword id) nil)])
          :title (str "vm-" id) :width 1080 :height 720 :theme :dark))
