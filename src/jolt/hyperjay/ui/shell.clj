;; jolt.hyperjay.ui.shell — the fixed frame: titlebar, 240px sidebar,
;; toolbar, tabs, status bar, main filling the remainder.
(ns jolt.hyperjay.ui.shell
  (:require [jolt.hyperjay.ui.theme :as theme]
            [jolt.hyperjay.ui.components.layout :as layout]
            [jolt.hyperjay.ui.components.controls :as ctl]))

(def nav-items [:fleet :new-vm :settings])

(defn render [app]
  (let [{:keys [title route tabs tab status main]} app]
    (layout/shell title
      (layout/sidebar (for [n nav-items] [:nav-item {:label (name n) :route n}]))
      (:toolbar-buttons app)
      tabs tab (fn [t] [:set-tab t])
      status
      main
      :bg (:bg theme/tokens))))

(defn toolbar-for [phase]
  [(ctl/button "Start" [:start] :sensitive (= phase :stopped))
   (ctl/button "Stop" [:stop] :sensitive (= phase :running))])

(defn view-model [state]
  {:title "hyperjay — the loom"
   :route (:route state)
   :tabs [:fleet]
   :tab :fleet
   :toolbar-buttons (toolbar-for (:phase state))
   :status [{:label (str "phase " (name (:phase state)))}
            {:label (str "input " (if (:input-capture state) "captured" "free"))}
            {:label (str "protocol " (name (:display-protocol state)))}]
   :main nil})
