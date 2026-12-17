;; jolt.hyperjay.ui.components.layout — shell primitives over the CUI kit.
(ns jolt.hyperjay.ui.components.layout)

(defn title-bar [title] [:row {:gap 8 :pad 8} [:label {:label title}]])

(defn sidebar [nav-nodes]
  [:vbox {:width 240 :min-width 200 :pad 8 :gap 4} nav-nodes])

(defn toolbar [buttons] [:row {:gap 8 :pad 4} buttons])

(defn tabs [tabs current on-change]
  [:tab-bar {:value current :on-change on-change}
   (for [t tabs] [:tab-bar {:label (name t)}])])

(defn status-bar [items]
  [:row {:gap 8 :pad 4}
   (for [i items] [:status-bar-item {:label (str i)}])])

(defn stepper [steps current]
  [:stepper {:steps (mapv (fn [s] {:label (name s) :active (= s current)}) steps)}])

(defn shell [title nav toolbar-buttons tab-list current on-tab statusbar-items main & {:keys [bg] :as _o}]
  [:vbox {:gap 0 :bg bg}
   (title-bar title)
   [:row {:gap 8 :hexpand true}
    (sidebar nav)
    [:vbox {:gap 4 :hexpand true}
     (toolbar toolbar-buttons)
     (tabs tab-list current on-tab)
     main
     (status-bar statusbar-items)]]])
