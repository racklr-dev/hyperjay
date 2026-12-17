;; The bench — hyperjay's face, reshaped as a UTM-like three-pane product.
;;
;;   sidebar   — running vms (select to focus), the saved-vm library, and
;;               the card rack for starting new threads
;;   content   — the focused thread's framebuffer, drawn natively in a GL canvas
;;   inspector — the focused thread's details and the actions you can take on it
;;
;; One reactive atom, loom/focus, selects which vm the content and inspector
;; show; keyboard input routes to it too. Drawn by glimmer-gtk; the GL canvas is
;; glimmer-gl's :gl-area; reactive atoms are glimmer's.
(ns jolt.hyperjay.ui
  (:require [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.library :as lib]
            [jolt.hyperjay.wizard :as wizard]
            [jolt.hyperjay.surface :as surface]  ; backend-neutral display/window facade
            [jolt.hyperjay.fleet-ui :as fleet-ui]
            [jolt.hyperjay.detail :as detail]
            [jolt.hyperjay.pages :as pages]
            [jolt.hyperjay.tokens :as tok]
            [glimmer.ratom :as r]))

(defn- state-color [state]
  (case state
    :running "#3fb950"
    :failed  "#f85149"
    :booting "#d29922"
    "#8e939d"))

;; --- sidebar -----------------------------------------------------------------
(defn- vm-row
  "One running vm in the sidebar. Click to focus it."
  [[id e]]
  (let [focused? (= id @loom/focus)]
    [:button {:label (str (if focused? "▸ " "  ") (:name e) " — " (name (:state e)))
              :hexpand true :halign :fill
              :tooltip (:desc (:card e))
              :on-click #(reset! loom/focus id)}]))

(defn- library-row
  "One saved vm in the library: start it, or forget it."
  [{:keys [name recipe]}]
  [:hbox {:spacing 4}
   [:button {:label name
             :hexpand true :halign :fill
             :tooltip (str "start " recipe)
             :on-click #(let [id (loom/start-card! (cards/recipe->card recipe))]
                          (reset! loom/focus id))}]
   [:button {:label "✕"
             :tooltip "forget this saved vm"
             :on-click #(lib/remove! name)}]])

(defn- new-card-button
  "One card from the rack: starting it starts a fresh vm and focuses it."
  [id]
  (let [c (cards/card-by-id id)]
    [:button {:label (str "+ " (:name c))
              :hexpand true :halign :fill
              :tooltip (:desc c)
              :on-click #(let [vm-id (loom/start! id)]
                           (reset! loom/focus vm-id))}]))

(defn sidebar
  "The left pane: running vms, saved vms, and the card rack."
  []
  [:vbox {:spacing 8 :margin 8 :width-request 250}
   [:frame {:label "Running"}
    [:scrolled {:vexpand true}
     [:vbox {:spacing 2 :margin 4}
      (if (seq @loom/vms)
        (for [[id e] @loom/vms]
          [vm-row [id e]])
        [:label {:markup [:i "Nothing running yet."] :wrap true :xalign 0.0}])]]]
   [:frame {:label "Library"}
    [:scrolled {:vexpand true}
     [:vbox {:spacing 2 :margin 4}
      (if (seq @lib/saved)
        (for [w @lib/saved]
          [library-row w])
        [:label {:markup [:i "No saved vms — focus one and Save."] :wrap true :xalign 0.0}])]]]
   [:frame {:label "New"}
    [:vbox {:spacing 2 :margin 4}
     (for [id (cards/card-ids)]
       [new-card-button id])]]
   [:frame {:label "New from registry"}
    [:vbox {:spacing 2 :margin 4}
     [:button {:label "+ New from registry…"
               :hexpand true :halign :fill
               :tooltip "guided creation from any docker image:tag (opens a dialog)"
               :on-click #(wizard/open-modal!)}]]]])

;; --- content -----------------------------------------------------------------
(defn- empty-content []
  [:vbox {:spacing 8 :margin 12 :hexpand true :vexpand true
          :valign :center :halign :center}
   [:label {:markup [:span {:foreground "#8e939d"}
                     (cond
                       (empty? @loom/vms)
                       "Weave a card from the sidebar to begin."

                       (nil? @loom/focus)
                       "Select a running vm to see its display."

                       (= :booting (:state (get @loom/vms @loom/focus)))
                       "Booting the desktop…"

                       (= :failed (:state (get @loom/vms @loom/focus)))
                       "Boot failed — details in the inspector."

                       :else
                       "This thread has no display; attach its console from the inspector.")]
            :wrap true :xalign 0.5}]])

(defn content-pane
  "The middle pane: a pointer to the focused thread's detached display window,
  or guidance when there is nothing to show."
  []
  (let [sel @loom/focus
        entry (get @loom/vms sel)]
    [:frame {:label "Display" :hexpand true :vexpand true}
     (if (and sel entry (= :running (:state entry)) (:display entry))
       (or (surface/framebuffer sel entry) [empty-content])
       [empty-content])]))

;; --- inspector ---------------------------------------------------------------
(defonce save-name (r/atom ""))

;; Snapshot state. snap-version is a counter the snapshots section derefs so it
;; re-renders (and re-lists the directory) after a snapshot action; snap-msg is
;; a [vm-id message] pair, scoped so a stale message never shows under another
;; vm. Snapshot saves/deletes copy whole rootfs trees, so they run on a future
;; off the GTK main thread; glimmer-gtk marshals the resulting ratom writes back
;; onto the main loop.
(defonce snap-name (r/atom ""))
(defonce snap-version (r/atom 0))
(defonce snap-msg (r/atom nil))

(defn- action-buttons [{:keys [id state card]}]
  [:vbox {:spacing 4}
   (when (= :running state)
     [:button {:label "Attach console" :hexpand true :on-click #(loom/attach! id)}])
   (when (= :running state)
     [:button {:label "Reboot" :hexpand true :on-click #(loom/reboot! id)}])
   (when (= :running state)
     [:button {:label "Refresh desktop" :hexpand true :on-click #(loom/refresh! id)}])
   (when (= :running state)
     [:button {:label "Cut" :hexpand true :on-click #(loom/stop! id)}])
   (when (= :failed state)
     [:button {:label "Re-start" :hexpand true
               :on-click #(let [nid (loom/start-card! card)]
                            (reset! loom/focus nid))}])
   (when (= :failed state)
     [:button {:label "Discard" :hexpand true :on-click #(loom/stop! id)}])])

(defn- save-form [{:keys [name recipe]}]
  [:vbox {:spacing 4}
   [:label {:markup [:b "Save to library"]}]
   [:entry {:placeholder (str "name (default: " name ")")
            :text @save-name
            :on-change #(reset! save-name %)}]
   [:button {:label "Save"
             :hexpand true
             :on-click #(let [n (or (seq @save-name) name)]
                          (lib/save! n recipe)
                          (reset! save-name ""))}]])

(defn- snapshots-section [{:keys [id state]}]
  (when (= :running state)
    @snap-version ; subscribe: re-render when a snapshot action finishes
    (let [snaps (loom/snapshots id)]
      [:vbox {:spacing 4}
       [:separator]
       [:label {:markup [:b "Snapshots"]}]
       (when (and @snap-msg (= id (first @snap-msg)))
         [:selectable-label {:label (second @snap-msg) :wrap true}])
       [:button {:label "Stamp now" :hexpand true
                 :tooltip "save a timestamped snapshot of this vm"
                 :on-click #(future
                              (try
                                (let [n (loom/stamp! id)]
                                  (reset! snap-msg [id (str "stamped " n)])
                                  (swap! snap-version inc))
                                (catch Exception e
                                  (reset! snap-msg [id (str "stamp failed: " (or (ex-message e) (str e)))]))))}]
       [:hbox {:spacing 4}
        [:entry {:placeholder "snapshot name" :text @snap-name :hexpand true
                 :on-change #(reset! snap-name %)}]
        [:button {:label "Save"
                  :tooltip "save a named snapshot of this vm"
                  :on-click #(future
                               (try
                                 (let [n (loom/snapshot! id @snap-name)]
                                   (reset! snap-name "")
                                   (reset! snap-msg [id (str "saved " n)])
                                   (swap! snap-version inc))
                                 (catch Exception e
                                   (reset! snap-msg [id (str "save failed: " (or (ex-message e) (str e)))]))))}]]
       (if (seq snaps)
         [:vbox {:spacing 2}
          (for [s snaps]
            [:hbox {:spacing 4}
             [:label {:label s :hexpand true :xalign 0.0}]
             [:button {:label "Restore"
                       :tooltip (str "restore " s " — stops and re-boots this vm")
                       :on-click #(try
                                    (loom/restore-snapshot! id s)
                                    (catch Exception e
                                      (reset! snap-msg [id (str "restore failed: " (or (ex-message e) (str e)))])))}]
             [:button {:label "✕"
                       :tooltip (str "delete " s)
                       :on-click #(future
                                    (try
                                      (loom/delete-snapshot! id s)
                                      (reset! snap-msg [id (str "deleted " s)])
                                      (swap! snap-version inc)
                                      (catch Exception e
                                        (reset! snap-msg [id (str "delete failed: " (or (ex-message e) (str e)))]))))}]])]
         [:label {:markup [:i "No snapshots yet — stamp one."] :wrap true :xalign 0.0}])])))

(defn- input-section [{:keys [id state]}]
  "Live input telemetry: whether the keyboard/mouse are attached and how many
  events have flowed, so you can tell if input is connected and reaching the VM."
  (when (= :running state)
    (let [dev (loom/device-status id)
          act (get @loom/input-activity id)]
      [:vbox {:spacing 0}
       [:label {:markup [:b "Input"]}]
       [:selectable-label {:label (str "keyboard: " (if (:keyboard? dev) "attached" "not attached")
                                       (when-let [n (get act :key)] (str " · " n " key events")))}]
       [:selectable-label {:label (str "mouse:    " (if (:mouse? dev) "attached" "not attached")
                                       (when-let [n (get act :mouse)] (str " · " n " events")))}]])))

(defn inspector
  "The right pane: the focused vm's details and actions."
  []
  [:frame {:label "Inspector"}
   [:vbox {:spacing 4 :margin 6 :width-request 270}
    (if-let [entry (get @loom/vms @loom/focus)]
      [:vbox {:spacing 4}
       [:label {:markup [:b (:name entry)] :wrap true}]
       [:selectable-label {:label (str "state:  " (name (:state entry)))}]
       [:selectable-label {:label (str "card:   " (:card-id entry))}]
       [:selectable-label {:label (str "arch:   " (or (:arch entry) "ARM64"))}]
       [:selectable-label {:label (str "machine:" (or (:machine entry) "virt"))}]
       [:selectable-label {:label (str "memory: " (or (:memory entry) "4G"))}]
       [:selectable-label {:label (str "size:   " (or (:size entry) "-"))}]
       [:selectable-label {:label (str "shared: " (or (:shared-dir entry) "-"))}]
       [:selectable-label {:label (str "cd/dvd: " (or (:iso entry) "-"))}]
       (when-let [d (:display entry)]
         [:vbox {:spacing 0}
          [:selectable-label {:label (str "ip:     " (:ip d))}]
          [:selectable-label {:label (str "frame:  " (:width d) "×" (:height d))}]])
       (when (:error entry)
         [:selectable-label {:label (str "error:  " (:error entry)) :wrap true}])
       [input-section entry]
       [:separator]
       [action-buttons entry]
       [:separator]
       [save-form entry]
       [snapshots-section entry]]
      [:label {:markup [:i "Select a vm from the sidebar."] :wrap true :xalign 0.5}])]])

;; --- the bench ---------------------------------------------------------------
(defn- start-section
  "The card rack: start a card into a new vm (and focus it), or open the
  registry wizard."
  []
  [:vbox {:spacing 4}
   [:label {:markup [:b "Weave"]}]
   (for [id (cards/card-ids)]
     [:button {:label (str "+ " (:name (cards/card-by-id id)))
               :on-click #(let [w (loom/start! id)] (reset! loom/focus w))}])
   [:button {:label "+ New from registry\u2026"
             :on-click #(wizard/open-modal!)}]])

(defn- nav-bar []
  [:row {:gap 8 :pad 4}
   [:button {:label "Home" :on-click #(do (reset! pages/current-page :home) (reset! loom/focus nil))}]
   [:button {:label "Settings" :on-click #(reset! pages/current-page :settings)}]
   [:button {:label "Server" :on-click #(reset! pages/current-page :server)}]
   [:button {:label "USB" :on-click #(reset! pages/current-page :usb)}]])

(defn- fleet-sidebar []
  [:vbox {:gap 4 :width 220 :pad 8}
   [:label {:label "Fleet"}]
   (into [:vbox {:gap 2}]
         (map (fn [id]
                (let [e (get @loom/vms id) st (:state e)]
                  ^{:key id}
                  [:row {:gap 6 :align :center}
                   [:box {:width 8 :height 8 :radius 4
                          :bg (case st :running (tok/colors :vm-running) :booting (tok/colors :vm-starting) :paused (tok/colors :vm-paused) :failed (tok/colors :vm-error) (tok/colors :vm-stopped))}]
                   [:button {:label (str (:name e))
                             :on-click #(reset! loom/focus id)}]]))
              (keys @loom/vms)))
   [:button {:label "+ New VM" :on-click #(wizard/open-modal!)}]])

(defn bench
  "Master-detail: permanent fleet sidebar beside the focused vm's workspace or a
  nav page. Nav pages render in the detail column; sidebar stays."
  []
  (let [content
        (cond
          @wizard/open?
          [:vbox {:spacing 8 :margin 8 :hexpand true}
           (wizard/wizard-dialog)]
          (#{:settings :settings-system :settings-network :server :usb :gallery} @pages/current-page)
          [:vbox {:spacing 8 :margin 8 :hexpand true}
           (nav-bar)
           (pages/page-view)]
          (and @pages/fullscreen? @loom/focus)
          (detail/detail-view @loom/focus)
          @loom/focus
          [:vbox {:spacing 8 :margin 8 :hexpand true}
           (nav-bar)
           (detail/detail-view @loom/focus)]
          :else
          [:vbox {:spacing 8 :margin 8 :hexpand true}
           [:secondary {:text "Select or create a VM."}]])]
    (if @pages/fullscreen?
      content
      [:row {:gap 8 :margin 8 :hexpand true}
       (fleet-sidebar)
       content])))
