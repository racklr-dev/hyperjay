;; jolt.hyperjay.detail — the VM detail page, UTM-style: header + status badge,
;; grouped state-driven toolbar, scanout viewport with loading state, segmented
;; mode switcher, inspector tabs, snapshots tab, and a diagnostics drawer.
(ns jolt.hyperjay.detail
  (:require [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.surface-cui :as sc]
            [jolt.hyperjay.pages :as pages]
            [jolt.hyperjay.tokens :as tok]))

(defn- col [k] (get tok/colors k))

(defonce display-mode (atom :gui))
(defonce viewport-size (atom nil))   ; last onResize (w h), for multipleDisplays layout
(defonce inspector-tab (atom :overview))
(defonce show-snapshots (atom false))
(defonce confirm-delete (atom nil))
(defonce input-captured? (atom true))   ; cr-8: explicit input-capture state
(sc/add-escape-handler! #(reset! confirm-delete nil))

;; --- DTO (fx-2/fx-11): strip #object/futures/refs, keep user-meaningful fields
(defn vm->dto [id]
  (let [e (get @loom/vms id)]
    (when e
      {:id (name id) :name (:name e) :image (get-in e [:recipe :image])
       :state (:state e)
       :resources {:vcpus (get-in e [:card :opts :cpus])
                   :memory-mib (get-in e [:card :opts :memory-mib])}
       :display {:type (when (:display e) :gui) :ready? (boolean (:display e))}
       :error (:error e)})))

(defn- state-badge [state]
  [:row {:gap 6}
   [:box {:width 10 :height 10 :radius 5
          :bg (case state :running (col :vm-running) :booting (col :vm-starting)
                 :queued (col :vm-starting) :paused (col :vm-paused)
                 :failed (col :vm-error) (col :vm-stopped))}]
   [:secondary {:text (str " " (name (or state :stopped)))}]])

;; --- toolbar (fx-4/fx-5): grouped, state-driven
(defn- toolbar [id]
  (let [st (:state (get @loom/vms id))
        btn (fn [label preds action] (when (contains? preds st) [:button {:label label :on-click action}]))]
    (into [:row {:gap 8}]
          (remove nil?
            [(btn "Cancel" #{:booting} #(loom/stop! id))
             (btn "Start" #{:stopped :paused} #(loom/start-card! id))
             (btn "Pause" #{:running} #(loom/pause! id))
             (btn "Resume" #{:paused} #(loom/resume! id))
             (btn "Reboot" #{:running} #(loom/reboot! id))
             (btn "Stop" #{:running :paused :booting} #(loom/stop! id))
             [:button {:label "Fullscreen" :on-click #(swap! pages/fullscreen? not)}]
             [:button {:label "Detach" :on-click #(clojure.java.shell/sh "xterm" "-e" "jolt" "-Sdeps" "{:paths [\"src\"]}" "-m" "jolt.hyperjay.vm-window" (name id))}]
             [:button {:label "Snapshots" :on-click #(swap! show-snapshots not)}]
             [:button {:label "Settings" :on-click #(reset! pages/current-page :settings)}]
             [:button {:label "USB" :on-click #(reset! pages/current-page :usb)}]
             [:button {:label "Delete" :on-click #(reset! confirm-delete id)}]]))))

;; --- segmented mode switcher (fx-6)
(defn- mode-switcher []
  (into [:row {:gap 4}]
        (map (fn [m] ^{:key m}
               [:button {:label (name m)
                         :bg (when (= @display-mode m) (col :accent))
                         :on-click #(reset! display-mode m)}])
             [:gui :terminal :headless])))

;; --- viewport (fx-1): scanout canvas or bordered loading state
(defn- console-view [id]
  (let [e (get @loom/vms id) st (:state e) md (boolean (:multiple-displays e))]
    [:box {:width 480 :height 400 :bg (col :surface) :pad 8 :radius 8
           :on-resize (fn [_area w h] (reset! viewport-size [w h]))}
     (cond
       (= st :booting)
       [:vbox {:gap 8 :align :center :justify :center}
        [:secondary {:text (str "Starting " (:name e) "…")}]
        [:secondary {:text "Allocating VM > Starting Xorg > Waiting for scanout"}]
        [:button {:label "Cancel Boot" :on-click #(loom/stop! id)}]]
       (and (= st :running) (:display e) (= @display-mode :gui))
       [:vbox {:gap 4}
        [:row {:gap 6 :align :center}
         [:badge {:text (if @input-captured? "Input captured" "Input released")}]
         (when md [:secondary {:text "multi-display"}])
         [:button {:label "Release Input" :on-click #(do (reset! input-captured? false) (reset! display-mode :terminal))}]]
        (or (when-let [s (sc/ascii-for id)] (do @loom/frame-tick [:label {:label s}]))
            [:secondary {:text "Waiting for virtio-gpu scanout…"}])]
       (= @display-mode :terminal)
       [:vbox {:gap 4}
        [:row {:gap 6 :align :center}
         [:secondary {:text "Serial console attached"}]
         [:button {:label "Detach" :on-click #(reset! display-mode :gui)}]]
        (do (loom/attach! id) [:label {:label (str "console: " (:name e) " — jolt-pty serial")}])]
       (and (= @display-mode :headless) (= st :running))
       nil   ; headless unmounts the viewport while the VM runs
       (= @display-mode :headless)
       [:secondary {:text "Headless — display hidden"}]
       :else
       [:secondary {:text (str "console (" (name @display-mode) ")")}])]))

;; --- inspector tab body (fx-8)
(defn- inspector-body [id]
  (case @inspector-tab
    :overview
    (let [d (vm->dto id)]
      [:vbox {:gap 4}
       [:secondary {:text (str "name: " (:name d))}]
       [:secondary {:text (str "image: " (:image d))}]
       [:secondary {:text (str "state: " (name (or (:state d) :stopped)))}]
       [:secondary {:text (str "vcpu: " (get-in d [:resources :vcpus]))}]
       [:secondary {:text (str "ram: " (get-in d [:resources :memory-mib]) " MiB")}]])
    :recipe
    [:secondary {:text (str "packages: " (clojure.string/join ", " (get-in (get @loom/vms id) [:card :opts :packages])))}]
    :devices
    [:vbox {:gap 4}
     [:secondary {:text (str "display: " (if (get-in (vm->dto id) [:display :ready?]) "virtio-gpu (ready)" "none"))}]
     [:secondary {:text "keyboard: yes"}]
     [:secondary {:text "mouse: yes"}]]
    :drives
    (let [disks (get-in (get @loom/vms id) [:card :opts :disks] [])]
      (into [:vbox {:gap 4}]
            (cons [:secondary {:text (if (seq disks) (str (count disks) " drive(s)") "No drives attached.")}]
                  (map (fn [d] ^{:key (str d)} [:row {:gap 4} [:secondary {:text (str d)}] [:button {:label "Remove" :on-click #(nil)}]]) disks))))
    :logs
    (let [p (str (System/getProperty "user.home") "/.cache/faraday/boot.log")
          txt (try (clojure.string/join "\n" (take 20 (reverse (clojure.string/split-lines (slurp p)))))
                   (catch Exception _ "(no boot log yet)"))]
      [:vbox {:gap 4}
       [:secondary {:text (str "log: " p)}]
       [:label {:label txt :wrap true}]])
    :diagnostics
    [:vbox {:gap 4}
     [:secondary {:text (pr-str (vm->dto id))}]
     [:button {:label "Copy EDN" :on-click #(nil)}]]))

(defn- inspector [id]
  [:vbox {:gap 6 :width 360 :pad 8}
   (into [:row {:gap 4}]
         (map (fn [t] ^{:key t}
                [:button {:label ({:overview "Info" :recipe "Recipe" :devices "Devs" :drives "Drives" :logs "Logs" :diagnostics "Diag"} t)
                          :bg (when (= @inspector-tab t) (col :accent))
                          :on-click #(reset! inspector-tab t)}])
              [:overview :recipe :devices :drives :logs :diagnostics]))
   (inspector-body id)])

;; --- snapshots tab (fx-7)
(defn- snapshots-view [id]
  [:vbox {:gap 8 :pad 8}
   [:label {:label "Snapshots"}]
   [:button {:label "Create Snapshot" :on-click #(loom/stamp! id)}]
   (if-let [snaps (seq (loom/snapshots id))]
     (into [:vbox {:gap 4}]
           (map (fn [s] ^{:key s}
                  [:row {:gap 4}
                   [:secondary {:text s}]
                   [:button {:label "Restore" :on-click #(loom/restore-snapshot! id s)}]
                   [:button {:label "Rename" :on-click #(nil)}]
                   [:button {:label "Delete" :on-click #(loom/delete-snapshot! id s)}]])
                snaps))
     [:secondary {:text "No snapshots yet — create one to capture this VM's state."}])])

(defn detail-view [id]
  (let [e (get @loom/vms id)]
    [:vbox {:gap 8 :pad 8}
     [:row {:gap 8}
      (state-badge (:state e))
      [:label {:label (str "   " (:name e))}]]
     (toolbar id)
     (mode-switcher)
     [:row {:gap 8}
      (console-view id)
      (inspector id)]
     (when @show-snapshots (snapshots-view id))
     (when-let [cid @confirm-delete]
       [:row {:gap 8}
        [:secondary {:text (str "Delete " (:name (get @loom/vms cid)) "?")}]
        [:button {:label "Confirm" :on-click #(do (loom/delete! cid) (reset! confirm-delete nil))}]
        [:button {:label "Cancel" :on-click #(reset! confirm-delete nil)}]])])
)