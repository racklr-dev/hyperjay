(ns hyperjay.wire-frames.screens
  "Stub wire-frames: one screen per spec/wire-frames/*.md file, as pure
  glimmer component fns. No VM connection — data comes from
  hyperjay.wire-frames.stub-vm. Navigation is a ratom holding the current
  screen keyword.")
  (:require [glimmer.ratom :as r]
            [hyperjay.wire-frames.stub-vm :as vm]))

;; ---- navigation ----------------------------------------------------------

(def screens
  [:app-shell :create-vm :fleet-home :vm-toolbar :display :console
   :inspector :snapshots :devices :logs :command-palette :settings
   :feedback-patterns])

(defonce nav (r/atom {:screen :fleet-home :selected-vm vm/vm-id}))

(defn go! [s] (swap! nav assoc :screen s))
(defn select-vm! [id] (swap! nav assoc :selected-vm id))

;; ---- shared bits ---------------------------------------------------------

(defn nav-bar []
  [:row {:gap 4}
   (for [s screens]
     ^{:key (str s)}
     [:button {:label (name s)
               :variant (when (= s (:screen @nav)) :primary)
               :on-click #(go! s)}])])

(defn stub-note [s] [:text {:text (str "[stub] " (name s) " — surface only, no VM")}])

;; ---- 00 app-shell --------------------------------------------------------

(defn app-shell []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Hyperjay" :level 2}]
   [nav-bar]
   [stub-note :app-shell]])

;; ---- 01 create-vm --------------------------------------------------------

(defonce new-vm (r/atom {:name "" :os :linux :mem-mib 2048 :cpus 2}))

(defn create-vm []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Create VM" :level 3}]
   [:input {:label "Name" :value (:name @new-vm) :on-change #(swap! new-vm assoc :name %)}]
   [:segmented {:items ["linux" "windows"] :index ({:linux 0 :windows 1} (:os @new-vm))
                :on-change #(swap! new-vm assoc :os ([:linux :windows] %))}]
   [:text {:text (str "mem " (:mem-mib @new-vm) " MiB, " (:cpus @new-vm) " cpus")}]
   [:button {:label "Create" :variant :primary :on-click #(go! :fleet-home)}]
   [stub-note :create-vm]])

;; ---- 02 fleet-home + vm-toolbar ------------------------------------------

(defn fleet-home []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Fleet" :level 3}]
   [:button {:label "+ New" :on-click #(go! :create-vm)}]
   (for [v @vm/vms]
     ^{:key (:id v)}
     [:row {:gap 8}
      [:button {:label (:name v) :variant (when (= (:id v) (:selected-vm @nav)) :primary)
                :on-click #(select-vm! (:id v))}]
      [:text {:text (str (:state v) " " (:ip v "no-ip"))}]])
   [stub-note :fleet-home]])

(defn vm-toolbar []
  (let [v (vm/get-vm (:selected-vm @nav))]
    [:row {:gap 8}
     [:button {:label "Start" :on-click #(vm/start-vm (:id v))}]
     [:button {:label "Stop"  :on-click #(vm/stop-vm (:id v))}]
     [:button {:label "Delete" :on-click #(vm/delete-vm (:id v))}]
     [:text {:text (str (:name v) " " (:state v))}]
     [stub-note :vm-toolbar]]))

;; ---- 03 display / 04 console / 05 inspector ------------------------------

(defn display-tab []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Display" :level 3}]
   [:text {:text "[stub framebuffer 1920x1080]"}]
   [stub-note :display]])

(defn console-tab []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Console" :level 3}]
   [:text {:text (vm/console-text (:selected-vm @nav))}]
   [stub-note :console]])

(defn inspector-tab []
  (let [v (vm/get-vm (:selected-vm @nav))]
    [:column {:pad 16 :gap 8}
     [:heading {:text "Inspector" :level 3}]
     [:text {:text (str "os " (:os v) " arch " (:arch v) " mem " (:mem-mib v) "MiB")}]
     [stub-note :inspector]]))

;; ---- 06 snapshots / 07 devices / 08 logs ---------------------------------

(defn snapshots-tab []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Snapshots" :level 3}]
   (for [s (vm/list-snapshots (:selected-vm @nav))]
     ^{:key (:id s)} [:text {:text (str (:name s) " " (:ts s))}])
   [stub-note :snapshots]])

(defn devices-tab []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Devices" :level 3}]
   (for [d (vm/list-devices (:selected-vm @nav))]
     ^{:key (:id d)} [:text {:text (str (name (:kind d)) " " (:detail d))}])
   [stub-note :devices]])

(defn logs-tab []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Logs" :level 3}]
   (for [l (vm/tail-logs (:selected-vm @nav) 10)]
     ^{:key (:ts l)} [:text {:text (str (:ts l) " " (name (:level l)) " " (:src l) ": " (:msg l))}])
   [stub-note :logs]])

;; ---- 09 command-palette / 10 settings / 11 feedback-patterns -------------

(defonce palette-open? (r/atom false))

(defn command-palette []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Command palette" :level 3}]
   [:input {:label "Filter" :value "" :on-change (fn [_] nil)}]
   (for [s screens]
     ^{:key (str s "-cmd")} [:button {:label (str "go: " (name s)) :on-click #(go! s)}])
   [stub-note :command-palette]])

(defonce settings-state (r/atom (vm/settings)))

(defn settings []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Settings" :level 3}]
   [:segmented {:items ["dark" "light"] :index ({:dark 0 :light 1} (:theme @settings-state))
                :on-change #(swap! settings-state assoc :theme ([:dark :light] %))}]
   [:switch {:label "kitty blit" :checked (:kitty-blit? @settings-state)
             :on-change #(swap! settings-state assoc :kitty-blit? %)}]
   [stub-note :settings]])

(defn feedback-patterns []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Feedback patterns" :level 3}]
   [:text {:text "[stub] toasts, spinners, error banners live here"}]
   [stub-note :feedback-patterns]])

;; ---- router ---------------------------------------------------------------

(defmulti screen identity)

(defmethod screen :app-shell [_] [app-shell])
(defmethod screen :create-vm [_] [create-vm])
(defmethod screen :fleet-home [_] [fleet-home])
(defmethod screen :vm-toolbar [_] [vm-toolbar])
(defmethod screen :display [_] [display-tab])
(defmethod screen :console [_] [console-tab])
(defmethod screen :inspector [_] [inspector-tab])
(defmethod screen :snapshots [_] [snapshots-tab])
(defmethod screen :devices [_] [devices-tab])
(defmethod screen :logs [_] [logs-tab])
(defmethod screen :command-palette [_] [command-palette])
(defmethod screen :settings [_] [settings])
(defmethod screen :feedback-patterns [_] [feedback-patterns])

(defn app []
  [:column {:pad 8 :gap 8}
   (screen (:screen @nav))])
