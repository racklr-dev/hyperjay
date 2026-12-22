(ns hyperjay.wire-frames.app
  "The full wire-frame CUI app: one screen per spec/wire-frames/*.md, over the
  stubbed VM (hyperjay.wire-frames.stub-vm) or the live jolt backend through
  hyperjay.wire-frames.backend. Renders natively through glimmer-cui (g/run)
  and headless for shots."
  (:require [glimmer.ratom :as r]
            [hyperjay.wire-frames.backend :as vm]
            [hyperjay.wire-frames.gl :as gl]
            [hyperjay.wire-frames.screens :as stubs]
            [hyperjay.wire-frames.image-ref :as iref]
            [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.vm :as loom]
            [clojure.string :as str]))

;; ---- navigation state -----------------------------------------------------

(def screens
  [:app-shell :fleet-home :create-vm :vm-toolbar :display :console
   :inspector :snapshots :devices :logs :command-palette :settings
   :feedback-patterns :sandboxes-tab :sandbox-run-dialog :flake-builder
   :agent-access-settings :agent-access-tab :cedar-policy-manager
   :cedar-policy-editor])

(defonce nav
  (r/atom {:screen :fleet-home :selected-vm vm/vm-id :wizard-step 0
           :palette-open? false :settings-section :general :toast nil}))

(defn go! [s] (swap! nav assoc :screen s))
(defonce console-mode (r/atom :serial))
(defonce console-buffer (r/atom ""))
(defonce dev-filter (r/atom :all))

(defonce lease-line (atom ""))

(defonce wiz-name-ref (atom nil))
(defonce wiz-back-ref (atom nil))
(defonce wiz-next-ref (atom nil))
(defonce wiz-cancel-ref (atom nil))
(defonce wizard-create-ref (atom nil))

(defn lease-ip-from
  "IP field (3rd) of a dnsmasq-style lease line."
  [line]
  (nth (str/split (str/trim line) #"\s+") 2 nil))
(defonce log-level (r/atom :all))
(defonce follow? (r/atom true))

(defn select-vm! [id] (swap! nav assoc :selected-vm id :screen :display))
(defn toast! [msg] (swap! nav assoc :toast msg))

(defn- sel [] (or (vm/get-vm (:selected-vm @nav)) (first (vm/list-vms))))

;; ---- 00 app shell ---------------------------------------------------------

(defn- title-bar []
  [:row {:pad 8 :gap 8 :align :center}
   [:heading {:text "Hyperjay" :level 2}]
   [:badge {:text (if (vm/available?) "live VM" "stub VM")}]
   [:spacer]
   [:button {:label "Cmd+K" :variant :ghost
             :on-click #(swap! nav assoc :palette-open? true)}]])

(defn- sidebar []
  [:column {:pad 12 :gap 2 :min-width 220}
   [:nav-section {:title "Fleet"}]
   [:nav-item {:label "Home" :icon :house :selected (= :fleet-home (:screen @nav))
               :on-click #(go! :fleet-home)}]
   [:nav-item {:label "Create VM" :icon :plus :selected (= :create-vm (:screen @nav))
               :on-click #(go! :create-vm)}]
   (let [vms (vm/list-vms)]
     (when (seq vms)
       [:nav-section {:title "Virtual Machines"}]
       (doall (for [v vms]
                ^{:key (:id v)}
                [:nav-item {:label (:name v)
                            :icon  (case (:state v)
                                     :running :play
                                     :booting :square
                                     :paused :pause
                                     :failed :alert-triangle
                                     :square)
                            :selected (= (:id v) (:selected-vm @nav))
                            :on-click #(do (swap! nav assoc :selected-vm (:id v) :screen :display))}]))))
   [:nav-section {:title "VM"}]
   [:nav-item {:label "Display" :icon :monitor :selected (= :display (:screen @nav))
               :on-click #(go! :display)}]
   [:nav-item {:label "Console" :icon :terminal :selected (= :console (:screen @nav))
               :on-click #(go! :console)}]
   [:nav-item {:label "Inspector" :icon :search :selected (= :inspector (:screen @nav))
               :on-click #(go! :inspector)}]
   [:nav-item {:label "Snapshots" :icon :camera :selected (= :snapshots (:screen @nav))
               :on-click #(go! :snapshots)}]
   [:nav-item {:label "Devices" :icon :cpu :selected (= :devices (:screen @nav))
               :on-click #(go! :devices)}]
   [:nav-item {:label "Logs" :icon :list :selected (= :logs (:screen @nav))
               :on-click #(go! :logs)}]
   [:separator]
   [:nav-item {:label "Settings" :icon :settings :selected (= :settings (:screen @nav))
               :on-click #(go! :settings)}]
   [:nav-item {:label "Feedback" :icon :bell :selected (= :feedback-patterns (:screen @nav))
               :on-click #(go! :feedback-patterns)}]])

(defn- status-bar []
  [:status-bar {:id "hyperjay-status"}
   [:status-bar-text {:text (str (count (vm/list-vms)) " VMs")}]
   [:status-bar-text {:text (if (vm/available?) "live backend" "stub backend") :icon :zap :tone :info}]
   [:status-bar-spacer]
   [:status-bar-item {:label "100%" :icon :battery :tooltip "host power"}]])

(defn app-shell [body]
  [:column {:pad 0 :gap 0 :width :fill :height :fill}
   [title-bar]
   [:separator]
   [:row {:gap 0 :height :fill}
    [sidebar]
    [:separator]
    [:scroll {:id "main" :height :fill :pad 16} body]]
   [status-bar]])

;; ---- 02 fleet home --------------------------------------------------------

(defn- vm-row [v]
  [[:table-row {:selected (= (:id v) (:selected-vm @nav))}]
   [:table-cell-text {:text (:name v)}]
   [:table-cell-text {:text (name (:state v))}]
   [:table-cell-text {:text (str (:mem-mib v))}]
   [:table-cell-text {:text (str (:cpus v))}]
   [:table-cell-text {:text (or (:ip v) "-")}]])

(declare vm-toolbar)

(defn fleet-home []
  [:column {:pad 16 :gap 12}
   [:row {:gap 8 :align :center}
    [:heading {:text "Fleet" :level 2}]
    [:status-tag {:label (str (count (vm/list-vms)) " running") :status :success}]
    [:spacer]
    [:button {:test-id :new-vm :label "New VM" :icon :plus :variant :primary :on-click #(go! :create-vm)}]]
   (if (seq (vm/list-vms))
     [:table {:id "fleet"
              :columns [{:title "Name" :width 220 :sortable true}
                        {:title "State" :width 120}
                        {:title "Mem MiB" :width 100}
                        {:title "CPUs" :width 80}
                        {:title "IP" :width 160}]}
      (doall (mapcat vm-row (vm/list-vms)))]
     [:empty-state {:title "No VMs" :icon :server :description "Create one to see it here."
                    :action "New VM"}])
   (vm-toolbar)])

;; ---- vm-toolbar fragment --------------------------------------------------

(defn vm-toolbar []
  (let [v (sel)]
    [:toolbar {:id "vm-toolbar"}
     [:toolbar-button {:icon :play :tooltip "Start" :on-click #(vm/start-vm (:id v))}]
     [:toolbar-button {:icon :square :tooltip "Stop" :on-click #(vm/stop-vm (:id v))}]
     [:toolbar-button {:icon :trash-2 :tooltip "Delete" :on-click #(vm/delete-vm (:id v))}]
     [:toolbar-separator]
     [:menu {:label "More" :icon :ellipsis}
      [:menu-item {:label "Restart"}]
      [:menu-item {:label "Duplicate"}]
      [:menu-separator]
      [:menu-item {:label "Rename"}]]]))

;; ---- 01 create-vm wizard --------------------------------------------------

(def default-wizard
  {:name "vm-1" :image "alpine:3.20"
   :image-source :catalog :image-os-filter :all :image-search ""
   :image-search-status :idle :image-search-results []
   :image-resolved nil :image-digest nil :manifest-open? false
   :pull-state :not-pulled :pull-progress 0.0 :pull-phase "" :pull-error nil
   :pull-platform :auto :pull-policy :if-not-present :pull-credentials :none
   :pull-verify-signature? false :pull-prepull? false
   :profile :desktop-x11 :mode :virtualize :cpus 2 :mem-mib 2048
   :storage? true :storage-mib 2048 :storage-format :qcow2
   :share? false :shares [] :share-readonly? true
   :step 0 :creating? false :create-error nil})

(defonce wizard (r/atom default-wizard))

(def wizard-steps
  [:basics :image :profile :resources :storage :sharing :review])

(def wizard-step-labels ["Basics" "Image" "Profile" "Resources" "Storage" "Sharing" "Review"])

(defn fresh-wizard []
  (assoc default-wizard :name (str "vm-" (inc (count (vm/list-vms))))))

(def wizard-images
  "Fallback image list; live mode replaces it with jolt-oci tags."
  ["alpine:3.20" "debian:bookworm-slim" "ubuntu:24.04" "ghcr.io/owner/app:v1"])

(defn- wizard-image-list []
  (let [live (vm/images)] (if (seq live) live wizard-images)))

(defn- os-from-image [img]
  (cond
    (str/blank? img)             :unknown
    (re-find #"(?i)windows" img) :windows
    (re-find #"(?i)macos" img)   :macos
    :else                        :linux))

(defn- step-valid? [step]
  (let [w @wizard]
    (case step
      0 (not (str/blank? (:name w)))
      1 (and (seq (:image w))
             (iref/valid-ref? (:image w))
             (not= :pulling (:pull-state w))
             (or (not= :manual (:image-source w))
                 (some? (:image-resolved w))))
      2 (some? (:profile w))
      3 (and (<= 1 (:cpus w) 16) (<= 128 (:mem-mib w) 65536))
      4 true
      5 true
      6 (every? step-valid? (range 6)))))

(defn- all-valid? [] (step-valid? 6))

(defn wizard-next-enabled?
  "True when the Next button should be enabled on the current step."
  []
  (let [step (:step @wizard)]
    (and (< step 6)
         (step-valid? step)
         (not (:creating? @wizard)))))

(defn wizard-next! [] (when (wizard-next-enabled?) (swap! wizard update :step inc)))
(defn wizard-back! [] (when (> (:step @wizard) 0) (swap! wizard update :step dec)))
(defn wizard-cancel! [] (reset! wizard (fresh-wizard)) (go! :fleet-home))
(defn- select-image! [ref]
  (swap! wizard assoc :image ref :image-digest nil :image-resolved nil
         :pull-state :not-pulled :pull-progress 0.0 :pull-phase ""
         :pull-error nil :manifest-open? false))

(defn wizard-create-enabled?
  "True when the Create button should be enabled on the current step."
  []
  (and (= (:step @wizard) 6)
       (all-valid?)
       (not (:creating? @wizard))))

(defn create-from-wizard! []
  (let [w @wizard]
    (when (and (not (:creating? w))
               (seq (:name w))
               (:image w)
               (:profile w))
      (swap! wizard assoc :creating? true :create-error nil)
      (try
        (let [{:keys [id]} (vm/create-vm!
                             {:name       (:name w)
                              :profile    (:profile w)
                              :image      (:image w)
                              :cpus       (:cpus w)
                              :memory-mib (:mem-mib w)})]
          (swap! wizard (constantly default-wizard))
          (swap! nav assoc :selected-vm id :screen :display))
        (catch Exception e
          (swap! wizard assoc :creating? false
                             :create-error (or (ex-message e) (str e))))))))

(defn- stepper []
  [:stepper {:id "wiz" :current (:step @wizard) :steps wizard-step-labels}])

(defn- catalog-choice [img]
  {:title (:name img)
   :description (str (:desc img) " · " (:size img)
                     " · " (str/join "," (:arch img))
                     (when (:official? img) " · Official"))})

(defn- catalog-section []
  (let [w    @wizard
        all  (vm/catalog-images)
        imgs (if (= :all (:image-os-filter w))
               all
               (filterv #(= (:image-os-filter w) (:os %)) all))
        refs (mapv :ref imgs)
        ix   (or (.indexOf ^java.util.List refs (:image w)) 0)
        cur  (or (first (filter #(= (:ref %) (:image w)) imgs))
                 (first imgs))]
    [:column {:gap 8}
     [:row {:gap 8 :align :center}
      [:text {:text "OS filter"}]
      [:segmented {:id "wiz-image-os" :test-id :wiz-image-os
                   :items ["All" "Linux" "Windows"]
                   :index ({:all 0 :linux 1 :windows 2} (:image-os-filter w))
                   :on-change #(swap! wizard assoc :image-os-filter
                                      ([:all :linux :windows] %))}]]
     [:radio-cards {:id "wiz-image-catalog" :test-id :wiz-image-catalog
                    :choices (mapv catalog-choice imgs)
                    :index ix
                    :on-change #(select-image! (nth refs %))}]
     (when cur
       (let [tags (:tags cur)
             cur-tag (:tag (iref/split-ref (:image w)))
             tix (or (.indexOf ^java.util.List (vec tags) cur-tag) 0)]
         [:row {:gap 8 :align :center}
          [:text {:text "Tag"}]
          [:select {:id "wiz-image-tag" :test-id :wiz-image-tag
                    :items (vec tags) :index tix
                    :on-change #(select-image! (iref/replace-tag (:ref cur) (nth tags %)))}]]))]))

(defn- registry-section []
  (let [w @wizard]
    [:column {:gap 8}
     [:row {:gap 8 :align :center}
      [:input {:id "wiz-image-search" :test-id :wiz-image-search
               :label "Search images" :value (:image-search w)
               :placeholder "alpine, ghcr.io/owner/app:tag"
               :on-change #(swap! wizard assoc :image-search %)}]
      [:button {:test-id :wiz-image-search-btn :label "Search" :variant :primary
                :on-click #(do (swap! wizard assoc :image-search-status :loading
                                      :image-search-results [])
                               (let [res (vm/search-images (:image-search w))]
                                 (swap! wizard assoc
                                        :image-search-results res
                                        :image-search-status (if (seq res) :loaded :empty))))}]]
     (case (:image-search-status w)
       :loading [:skeleton-group {} [:skeleton {:height 16}] [:skeleton {:height 16}]]
       :error   [:alert {:title "Search failed" :tone :danger}]
       :empty   [:text {:text "No matching images. Try a repo:tag or use Manual."}]
       :loaded
       [:table {:id "wiz-image-results"}
        (doall (mapcat (fn [r]
                         [[:table-row false]
                          [:table-cell-text {:text (:ref r)}]
                          [:table-cell-text {:text (:size r)}]
                          [:table-cell-text {:text (str/join "," (:arch r))}]
                          [:button {:test-id (keyword (str "use-" (:ref r)))
                                    :label "Use"
                                    :on-click #(select-image! (:ref r))}]])
                       (:image-search-results w)))]
       nil)]))

(defn- local-section []
  (let [imgs (vm/local-images)]
    (if (seq imgs)
      [:table {:id "wiz-local-images"}
       (doall (mapcat (fn [r]
                        [[:table-row false]
                         [:table-cell-text {:text (:ref r)}]
                         [:table-cell-text {:text (:size r)}]
                         [:table-cell-text {:text (str (:used-by r))}]
                         [:button {:test-id (keyword (str "local-" (:ref r)))
                                   :label "Use"
                                   :on-click #(do (select-image! (:ref r))
                                                  (swap! wizard assoc :pull-state :pulled))}]])
                      imgs))]
      [:empty-state {:title "No cached images" :icon :drive
                     :description "Pulled images appear here for reuse."}])))

(defn- manual-section []
  (let [w @wizard
        ref (:image w)
        valid? (iref/valid-ref? ref)]
    [:column {:gap 8}
     [:input {:id "wiz-manual-ref" :test-id :wiz-manual-ref
              :label "Image reference" :value ref
              :placeholder "docker.io/library/alpine:3.20@sha256:…"
              :on-change #(swap! wizard assoc :image % :image-resolved nil
                                 :image-digest nil :pull-state :not-pulled)}]
     (if valid?
       [:text {:text (str "Reference parses: registry " (:registry (iref/split-ref ref))
                          ", repo " (:repo (iref/split-ref ref))
                          ", tag " (:tag (iref/split-ref ref)))}]
       [:alert {:title "Invalid reference" :tone :danger
                :description "Use [registry/]repo[:tag][@sha256:digest]."}])
     [:row {:gap 8}
      [:button {:test-id :wiz-resolve
                :label "Resolve manifest" :variant :primary
                :disabled (not valid?)
                :on-click #(when-let [m (vm/resolve-manifest ref)]
                             (swap! wizard assoc :image-resolved m
                                    :image-digest (:digest m)))}]]]))

(defn- image-preview []
  (let [w @wizard
        ref (:image w)
        m (:image-resolved w)
        os (:os m)
        arch (:arch m)
        size (:size m)]
    [:column {:gap 8}
     [:row {:gap 8 :align :center}
      [:text {:text ref :weight :semibold}]
      [:icon-button {:test-id :wiz-image-copy :icon :copy :tooltip "Copy reference"
                     :on-click #(do (vm/copy-to-clipboard! ref)
                                    (toast! "Reference copied"))}]]
     [:row {:gap 8}
      [:badge {:text (name (or os (iref/ref->os ref)))}]
      (when arch [:badge {:text arch}])
      (when size [:badge {:text size}])]
     (when (:image-digest w)
       [:text {:text (str "digest " (:image-digest w))}])
     (when (iref/mutable-tag? ref)
       [:alert {:title "Mutable tag" :tone :warning
                :description "The tag may point to different content later. Pin the digest for reproducibility."}
        [:row {:gap 8}
         (if (or (:image-digest w) (:digest m))
           [:button {:test-id :wiz-pin-digest :label "Pin digest"
                     :on-click #(swap! wizard assoc
                                       :image (iref/with-digest ref
                                                (or (:image-digest w) (:digest m))))}]
           [:button {:test-id :wiz-resolve-digest :label "Resolve digest"
                     :on-click #(when-let [mm (vm/resolve-manifest ref)]
                                  (swap! wizard assoc :image-digest (:digest mm)
                                         :image-resolved mm))}])]])
     (case (:pull-state w)
       :not-pulled [:row {:gap 8}
                    [:button {:test-id :wiz-pull-now :label "Pull now" :variant :primary
                              :on-click #(do (swap! wizard assoc :pull-state :pulling
                                                    :pull-progress 0.0 :pull-error nil)
                                             (vm/pull-image! ref
                                                             {:on-progress (fn [p phase]
                                                                             (swap! wizard assoc
                                                                                    :pull-progress p
                                                                                    :pull-phase phase))
                                                              :on-done (fn [_] (swap! wizard assoc :pull-state :pulled :pull-progress 1.0))
                                                              :on-error (fn [e] (swap! wizard assoc :pull-state :error :pull-error e))}))}]]
       :pulling    [:column {:gap 4}
                    [:progress {:value (:pull-progress w)}]
                    [:row {:gap 8 :align :center}
                     [:status-spinner {:label (or (:pull-phase w) "pulling…")}]
                     [:button {:test-id :wiz-pull-cancel :label "Cancel pull"
                               :on-click #(swap! wizard assoc :pull-state :not-pulled)}]]]
       :pulled     [:status-tag {:label "Pulled" :status :success}]
       :error      [:column {:gap 4}
                    [:alert {:title "Pull failed" :tone :danger
                             :description (or (:pull-error w) "unknown error")}]
                    [:button {:test-id :wiz-pull-retry :label "Retry pull"
                              :on-click #(swap! wizard assoc :pull-state :not-pulled)}]])
     [:row {:gap 8}
      [:button {:test-id :wiz-manifest-toggle :label "Inspect manifest"
                :on-click #(swap! wizard update :manifest-open? not)}]
      [:button {:test-id :wiz-image-clear :label "Clear"
                :on-click #(swap! wizard assoc :image "" :image-digest nil
                                   :image-resolved nil :pull-state :not-pulled)}]]
     (when (:manifest-open? w)
       [:code-block {:code (pr-str (or m {:ref ref}))}])]))

(defn- advanced-pull-options []
  (let [w @wizard]
    [:accordion {:title "Advanced pull options" :open false}
     [:row {:gap 8 :align :center}
      [:text {:text "Platform"}]
      [:select {:test-id :wiz-pull-platform
                :items ["auto" "linux/amd64" "linux/arm64" "windows/amd64"]
                :index ({:auto 0 :linux-amd64 1 :linux-arm64 2 :windows-amd64 3} (:pull-platform w))
                :on-change #(swap! wizard assoc :pull-platform
                                   ([:auto :linux-amd64 :linux-arm64 :windows-amd64] %))}]]
     [:row {:gap 8 :align :center}
      [:text {:text "Pull policy"}]
      [:select {:test-id :wiz-pull-policy
                :items ["if-not-present" "always" "never"]
                :index ({:if-not-present 0 :always 1 :never 2} (:pull-policy w))
                :on-change #(swap! wizard assoc :pull-policy
                                   ([:if-not-present :always :never] %))}]]
     [:switch {:test-id :wiz-pull-verify :label "Verify signature (cosign)"
               :checked (:pull-verify-signature? w)
               :on-change #(swap! wizard assoc :pull-verify-signature? %)}]
     [:switch {:test-id :wiz-pull-prepull :label "Pre-pull during wizard"
               :checked (:pull-prepull? w)
               :on-change #(swap! wizard assoc :pull-prepull? %)}]]))

(defn- image-step []
  (let [w @wizard]
    [:column {:gap 12}
     [:row {:gap 8 :align :center}
      [:text {:text "Source"}]
      [:segmented {:id "wiz-image-source" :test-id :wiz-image-source
                   :items ["Catalog" "Registry" "Local" "Manual"]
                   :index ({:catalog 0 :registry 1 :local 2 :manual 3} (:image-source w))
                   :on-change #(swap! wizard assoc :image-source
                                      ([:catalog :registry :local :manual] %))}]]
     (case (:image-source w)
       :catalog  (catalog-section)
       :registry (registry-section)
       :local    (local-section)
       :manual   (manual-section))
     (when (seq (:image w))
       (image-preview))
     (advanced-pull-options)]))

(defn create-vm []
  [:column {:pad 16 :gap 12 :max-width 720}
   [:heading {:text "Create VM" :level 2}]
   [stepper]
   (case (:step @wizard)
     0 [:column {:gap 8}
        [:input {:id "wiz-name" :test-id :wiz-name :label "Name" :ref #(reset! wiz-name-ref %) :value (:name @wizard)
                 :on-change #(swap! wizard assoc :name %)}]
        (when (str/blank? (:name @wizard))
          [:alert {:title "Name is required"
                   :description "Pick something memorable."
                   :tone :warning}])]
     1 (image-step)
     2 [:column {:gap 8}
        [:heading {:text "Profile" :level 4}]
        [:radio-cards {:id "wiz-profile"
                       :choices (mapv (fn [[k p]] {:title (:name p)
                                                   :description (:desc p)})
                                      cards/profiles)
                       :index (or ((zipmap (vec (keys cards/profiles)) (range))
                                  (:profile @wizard)) 0)
                       :on-change #(swap! wizard assoc
                                          :profile (nth (vec (keys cards/profiles)) %))}]]
     3 [:column {:gap 8}
        [:number {:id "wiz-mem" :label "Memory (MiB)" :value (:mem-mib @wizard)
                  :min 512 :max 65536 :step 512
                  :on-change #(swap! wizard assoc :mem-mib %)}]
        [:number {:id "wiz-cpus" :label "CPUs" :value (:cpus @wizard)
                  :min 1 :max 16 :step 1
                  :on-change #(swap! wizard assoc :cpus %)}]]
     4 [:column {:gap 8}
        [:switch {:label "Custom disk size / format"
                  :checked (:storage? @wizard)
                  :on-change #(swap! wizard assoc :storage? %)}]
        [:text {:text (if (:storage? @wizard)
                        "qcow2, 2048 MiB"
                        "Default disk image; created on first boot.")}]]
     5 [:column {:gap 8}
        [:switch {:label "Share with host"
                  :checked (:share? @wizard)
                  :on-change #(swap! wizard assoc :share? %)}]
        [:checkbox {:label "Read-only"
                    :checked (:share-readonly? @wizard)
                    :on-change #(swap! wizard assoc :share-readonly? %)}]]
     6 [:column {:gap 8}
        [:inspector {:id "wiz-review"}
         [:prop-text {:label "Name"    :value (:name @wizard)}]
         [:prop-text {:label "Image"   :value (:image @wizard)}]
         [:prop-text {:label "OS"      :value (name (os-from-image (:image @wizard)))}]
         [:prop-text {:label "Profile" :value (name (:profile @wizard))}]
         [:prop-text {:label "Memory"  :value (str (:mem-mib @wizard) " MiB")}]
         [:prop-text {:label "vCPUs"   :value (str (:cpus @wizard) " cores")}]
         [:prop-text {:label "Storage" :value (if (:storage? @wizard)
                                           "qcow2, 2048 MiB"
                                           "default")}]
         [:prop-text {:label "Shares"  :value (str (count (:shares @wizard)))}]]
        (when (:create-error @wizard)
          [:alert {:title "Could not create VM"
                   :description (:create-error @wizard)
                   :tone :danger}])])
   [:row {:gap 8 :justify :end}
    [:button {:test-id :wiz-back :ref #(reset! wiz-back-ref %) :label "Back" :variant :ghost
              :disabled (or (= 0 (:step @wizard)) (:creating? @wizard))
               :on-click wizard-back!}]
    (when (< (:step @wizard) 6)
      [:button {:test-id :wiz-next :ref #(reset! wiz-next-ref %) :label "Next" :variant :primary
                :disabled (or (not (step-valid? (:step @wizard))) (:creating? @wizard))
                :on-click wizard-next!}])
    [:confirm-button {:test-id :wizard-create :ref #(reset! wizard-create-ref %)
                      :label (if (:creating? @wizard) "Creating…" "Create Virtual Machine")
                      :variant :primary
                      :icon (when-not (:creating? @wizard) :check)
                      :disabled (not= 6 (:step @wizard))
                      :on-click create-from-wizard!}]
    [:button {:test-id :wiz-cancel :ref #(reset! wiz-cancel-ref %) :label "Cancel" :variant :ghost :disabled (:creating? @wizard)
              :on-click wizard-cancel!}]]])

;; ---- 03 display tab -------------------------------------------------------

(def test-state
  "Atom the headless matrix reads via :expect :state; display-tab sets
  :renderer from gl availability."
  (atom {:renderer :sw}))

(defn display-tab []
  (let [v (sel)]
    [:column {:pad 16 :gap 12}
     [:row {:gap 8 :align :center}
      [:heading {:text (str "Display — " (:name v)) :level 3}]
      [:status-tag {:label (name (or (:state v) :unknown))
                    :status (case (:state v)
                              :running :success
                              :stopped :pending
                              :error :failed
                              :custom)}]]
     (case (:state v)
       :running [:box {:width 960 :height 540} [:canvas-controls {:id "scanout"}
                 (cond
                   (gl/available?)
                   (do (swap! test-state assoc :renderer :gl)
                       [:image {:tex (gl/ensure-tex 1920 1080)
                                :width {:kind 1 :value 1920}
                                :height {:kind 1 :value 1080}}])
                   (some? (vm/frame (:id v)))
                   [:text {:text (str "[guest frame "
                                      (let [f (vm/frame (:id v))]
                                        (if (map? f)
                                          (str (:width f) "x" (:height f))
                                          "live"))
                                      "]")}]
                   :else
                   [:text {:text "[waiting for first scanout…"}])]]
       :booting [:column {:gap 8 :align :center}
                 [:spinner {:size 32}]
                 [:text {:text "booting..."}]
                 [:button {:label "Cancel" :variant :ghost :on-click #(go! :fleet-home)}]]
       :queued [:column {:gap 8 :align :center}
                [:spinner {:size 32}]
                [:text {:text "queued…"}]]
       :paused [:column {:gap 8 :align :center}
                [:status-tag {:label "Paused" :status :warning}]
                [:button {:label "Resume" :variant :primary
                          :on-click #(vm/resume-vm (:id v))}]
                [:button {:label "Stop" :variant :ghost
                          :on-click #(vm/stop-vm (:id v))}]]
       :failed [:column {:gap 8}
                [:alert {:title "Boot failed"
                         :description (or (:error v) "See logs.")
                         :tone :danger}]
                [:button {:label "Retry" :variant :primary :icon :refresh-cw
                          :on-click #(vm/start-vm (:id v))}]
                [:button {:label "View logs" :variant :ghost
                          :on-click #(swap! nav assoc :screen :logs)}]]
       [:empty-state {:title "VM stopped" :icon :monitor
                      :description "Start the VM to see its display." :action "Start"}])
     [:row {:gap 8}
      [:kbd {:keys "Ctrl+Alt"}]
      [:text {:text " release input"}]
      [:status-tag {:label "Input captured" :status :in-progress :icon :keyboard}]]]))

;; ---- 04 console tab -------------------------------------------------------

(defn console-tab []
  [:column {:pad 16 :gap 8}
   [:row {:gap 8 :align :center}
    [:heading {:text "Console" :level 3}]
    [:segmented {:id "console-mode" :items ["serial" "gui"] :index ({:serial 0 :gui 1} @console-mode) :on-change #(reset! console-mode ([:serial :gui] %))}]
    [:spacer]
    [:icon-button {:icon :copy :label "Copy console" :tooltip "Copy" :on-click #(vm/copy-to-clipboard! (vm/console-text (:selected-vm @nav)))}]
    [:icon-button {:icon :x :label "Clear console" :tooltip "Clear" :on-click #(reset! console-buffer "")}]]
   [:scroll {:id "console" :height 320}
    [:text {:text (vm/console-text (:selected-vm @nav))}]]
   [:input {:id "console-key" :placeholder "send key to guest" :value ""
            :on-submit #(vm/send-key! (:selected-vm @nav) %)}]])

;; ---- 05 inspector tab -----------------------------------------------------

(defn inspector-tab []
  (let [v (sel)]
    [:column {:pad 16 :gap 12 :max-width 760}
     [:heading {:text "Inspector" :level 3}]
     [:accordion {:title "Overview" :open true}
      [:inspector {:id "insp-overview"}
       [:text {:text (str "os " (:os v) "  arch " (:arch v))}]
       [:text {:text (str "mem " (:mem-mib v) " MiB  cpus " (:cpus v))}]
       [:text {:text (str "disk " (:disk-mib v) " MiB  ip " (or (:ip v) "-"))}]]]
     [:accordion {:title "Raw EDN" :open false}
      [:code-block {:id "insp-edn"
                    :code (pr-str (dissoc v :uptime-secs))}]]
     [:accordion {:title "Uptime" :open true}
      [:metric {:label "Uptime" :value (:uptime-secs v)}]]]))

;; ---- 06 snapshots tab -----------------------------------------------------

(defn snapshots-tab []
  (let [snaps (vm/list-snapshots (:selected-vm @nav))]
    [:column {:pad 16 :gap 12}
     [:row {:gap 8 :align :center}
      [:heading {:text "Snapshots" :level 3}]
      [:spacer]
      [:filter-bar {:id "snap-filter" :placeholder "Filter"}]
      [:button {:label "Take" :icon :camera :variant :primary
                :on-click #(vm/save-snapshot! (:selected-vm @nav) (str "snap-" (System/currentTimeMillis)))}]]
     (if (seq snaps)
       [:table {:id "snaps"
                :columns [{:title "Name" :width 240} {:title "Taken" :width 220}
                          {:title "Size MiB" :width 120} {:title "" :width 80}]}
        (doall (mapcat (fn [s]
                         [[:table-row false]
                          [:table-cell-text {:text (:name s)}]
                          [:table-cell-text {:text (:ts s)}]
                          [:table-cell-text {:text (str (:size-mib s))}]
                          [:confirm-popover {:id (str "del-" (:id s)) :title "Delete snapshot?"
                                             :confirm-label "Delete" :danger true
                                             :on-click #(vm/delete-snapshot! (:selected-vm @nav) (:name s))}]])
                       snaps))]
       [:empty-state {:title "No snapshots" :icon :camera
                      :description "Take one before the next upgrade." :action "Take"}])]))

;; ---- 07 devices tab -------------------------------------------------------

(defn devices-tab []
  (let [devs (vm/list-devices (:selected-vm @nav))]
    [:column {:pad 16 :gap 12}
     [:row {:gap 8 :align :center}
      [:heading {:text "Devices" :level 3}]
      [:segmented {:id "dev-filter" :items ["all" "usb" "net"] :index ({:all 0 :usb 1 :net 2} @dev-filter) :on-change #(reset! dev-filter ([:all :usb :net] %))}]]
     [:table {:id "devices"
              :columns [{:title "Kind" :width 140} {:title "Detail" :width 320}
                        {:title "Attached" :width 120}]}
      (doall (mapcat (fn [d]
               [[:table-row false]
                [:table-cell-text {:text (name (:kind d))}]
                [:table-cell-text {:text (:detail d)}]
                [:switch {:label (str "Enable " (:name d)) :checked true :on-change #(vm/device-toggle! (:id d))}]])
              devs))]]))

;; ---- 08 logs tab ----------------------------------------------------------

(defn logs-tab []
  [:column {:pad 16 :gap 8}
   [:row {:gap 8 :align :center}
    [:heading {:text "Logs" :level 3}]
    [:segmented {:id "log-level" :items ["all" "info" "warn" "error"] :index ({:all 0 :info 1 :warn 2 :error 3} @log-level) :on-change #(reset! log-level ([:all :info :warn :error] %))}]]
   [:filter-bar {:id "log-filter" :placeholder "grep"}]
   [:scroll {:id "logs" :height 360}
    (doall (for [l (vm/tail-logs (:selected-vm @nav) 50)]
             ^{:key (:ts l)}
             [:text {:text (str (:ts l) " " (name (:level l)) " " (:src l) ": " (:msg l))}]))]
   [:row {:gap 8}
    [:switch {:label "Follow" :checked @follow? :on-change #(reset! follow? %)}]]])

;; ---- 09 command palette ---------------------------------------------------

(def palette-commands
  [{:title "Go: Fleet" :icon :house :group "Navigate" :shortcut "Cmd+1"}
   {:title "Go: Create VM" :icon :plus :group "Navigate"}
   {:title "Go: Display" :icon :monitor :group "Navigate"}
   {:title "Go: Console" :icon :terminal :group "Navigate"}
   {:title "Go: Logs" :icon :list :group "Navigate"}
   {:title "Go: Settings" :icon :settings :group "Navigate"}
   {:title "Start VM" :icon :play :group "VM"}
   {:title "Stop VM" :icon :square :group "VM"}
   {:title "Take snapshot" :icon :camera :group "VM"}
   {:title "Toggle theme" :icon :palette :group "View"}])

(declare settings-state)

(def palette-actions
  [#(go! :fleet-home) #(go! :create-vm) #(go! :display) #(go! :console)
   #(go! :logs) #(go! :settings)
   #(vm/start-vm (:selected-vm @nav)) #(vm/stop-vm (:selected-vm @nav))
   #(vm/save-snapshot! (:selected-vm @nav) (str "snap-" (System/currentTimeMillis)))
   #(swap! settings-state update :theme {:dark :light :light :dark})])

(defn command-palette []
  [:command-palette {:open (:palette-open? @nav) :commands palette-commands
                     :on-change #(swap! nav assoc :palette-open? %)
                     :on-result #(when (and (nat-int? %) (< % (count palette-actions)))
                                   ((nth palette-actions %)))}])

;; ---- 10 settings ----------------------------------------------------------

(defonce settings-state (r/atom (vm/settings)))

(defn settings []
  [:row {:pad 16 :gap 16 :height :fill}
   [:column {:gap 2 :min-width 200}
    [:nav-section {:title "Settings"}]
    [:nav-item {:label "General" :selected (= :general (:settings-section @nav))
                :on-click #(swap! nav assoc :settings-section :general)}]
    [:nav-item {:label "Display" :selected (= :display (:settings-section @nav))
                :on-click #(swap! nav assoc :settings-section :display)}]
    [:nav-item {:label "Shortcuts" :selected (= :shortcuts (:settings-section @nav))
                :on-click #(swap! nav assoc :settings-section :shortcuts)}]]
   [:column {:gap 12 :max-width 640}
    (case (:settings-section @nav)
      :general [:column {:gap 10}
                [:heading {:text "General" :level 3}]
                [:segmented {:id "set-theme" :items ["dark" "light"]
                             :index ({:dark 0 :light 1} (:theme @settings-state))
                             :on-change #(swap! settings-state assoc :theme ([:dark :light] %))}]
                [:switch {:label "kitty blit" :checked (:kitty-blit? @settings-state)
                          :on-change #(swap! settings-state assoc :kitty-blit? %)}]
                [:number {:id "set-refresh" :label "Refresh (ms)" :value (:refresh-ms @settings-state)
                          :min 250 :max 5000 :step 250}]
                [:button {:label "Save" :variant :primary
                          :on-click #(toast! "settings saved")}]]
      :display [:column {:gap 10}
                [:heading {:text "Display" :level 3}]
                [:text {:text "Framebuffer scale, vsync, scanout backend."}]]
      :shortcuts [:column {:gap 10}
                  [:heading {:text "Shortcuts" :level 3}]
                  [:shortcut-recorder {:id "set-cmdk" :combo {:mods 8 :key :k}
                                       :placeholder "record"}]
                  [:kbd {:keys "Ctrl+Alt"}]
                  [:text {:text " release input"}]])]])

;; ---- 11 feedback patterns -------------------------------------------------

(defn feedback-patterns []
  [:column {:pad 16 :gap 12 :max-width 720}
   [:heading {:text "Feedback patterns" :level 3}]
   [:text {:text (if (vm/available?) "backend: live (KVM up)" "backend: stub (KVM unavailable)")}]
   [:banner {:text "Update available" :open true :tone :info :action "Update" :dismissible true}]
   [:alert {:title "Disk nearly full" :description "8 GiB qcow2 at 92%." :tone :warning :dismissible true}]
   [:row {:gap 12 :align :center}
    [:status-spinner {:id "fb-busy" :status :busy}]
    [:status-spinner {:id "fb-ok" :status :success}]
    [:status-spinner {:id "fb-err" :status :error}]
    [:spinner {:size 24}]]
   [:row {:gap 8}
    [:status-tag {:label "pending" :status :pending}]
    [:status-tag {:label "success" :status :success}]
    [:status-tag {:label "failed" :status :failed}]
    [:badge {:text "3"}]]
   [:empty-state {:title "Nothing here" :icon :inbox :description "Empty region." :action "Reload"}]
   [:skeleton-group {}
    [:skeleton {:height 16}]
    [:skeleton {:height 16}]]
   [:problems {:id "fb-problems"
               :diags [{:severity :error :message "modeset failed" :file "gpu.c" :line 41}
                       {:severity :warning :message "dhcp retry" :file "net.c" :line 7}]}]])

;; ---- router ---------------------------------------------------------------

(defn app []
  (let [s (:screen @nav)]
    [:column {:width :fill :height :fill}
     (app-shell
      (case s
        :fleet-home (fleet-home)
        :create-vm (create-vm)
        :vm-toolbar (vm-toolbar)
        :display (display-tab)
        :console (console-tab)
        :inspector (inspector-tab)
        :snapshots (snapshots-tab)
        :devices (devices-tab)
        :logs (logs-tab)
        :settings (settings)
        :feedback-patterns (feedback-patterns)
        :sandboxes-tab (stubs/sandboxes-tab)
        :sandbox-run-dialog (stubs/sandbox-run-dialog)
        :flake-builder (stubs/flake-builder)
        :agent-access-settings (stubs/agent-access-settings)
        :agent-access-tab (stubs/agent-access-tab)
        :cedar-policy-manager (stubs/cedar-policy-manager)
        :cedar-policy-editor (stubs/cedar-policy-editor)
        (fleet-home)))
     (when (:palette-open? @nav) (command-palette))]))
