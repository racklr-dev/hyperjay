(ns hyperjay.wire-frames.screens
  "Stub wire-frames: one screen per spec/wire-frames/*.md file, as pure
  glimmer component fns. Data comes through hyperjay.wire-frames.backend, so
  the same surface renders over the stub VM or the live jolt backend. Navigation
  is a ratom holding the current screen keyword."
  (:require [glimmer.ratom :as r]
            [hyperjay.wire-frames.backend :as vm]))

;; ---- navigation ----------------------------------------------------------

(def screens
  [:app-shell :create-vm :fleet-home :vm-toolbar :display :console
   :inspector :snapshots :devices :logs :command-palette :settings
   :feedback-patterns :sandboxes-tab :sandbox-run-dialog :flake-builder
   :agent-access-settings :agent-access-tab :cedar-policy-manager
   :cedar-policy-editor])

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
   [:button {:label "Create" :variant :primary :on-click #(do (vm/create-vm! (str "vm-" (inc (count (vm/list-vms)))) "alpine") (go! :fleet-home))}]
   [stub-note :create-vm]])

;; ---- 02 fleet-home + vm-toolbar ------------------------------------------

(defn fleet-home []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Fleet" :level 3}]
   [:button {:label "+ New" :on-click #(go! :create-vm)}]
   (for [v (vm/list-vms)]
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

(defonce palette-filter (r/atom ""))

(defn command-palette []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Command palette" :level 3}]
   [:input {:label "Filter" :value @palette-filter :on-change #(reset! palette-filter %)}]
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

;; ---- 12 sandboxes-tab / 13 sandbox-run-dialog -----------------------------

(defonce sandboxes-state
  (r/atom {:items [] :filter :all :search "" :sheet-tab :logs :sheet-open? false
           :run-dialog-open? false
           :draft {:name "" :runtime "python" :entrypoint "" :args-json "[]"
                   :kwargs-json "{}" :vcpus 1 :memory-mib 512 :timeout-sec 300
                   :network? false}}))

(defn sandboxes-tab []
  [:column {:pad 16 :gap 8}
   [:heading {:text "Sandboxes" :level 3}]
   [:row {:gap 8}
    [:button {:label "New sandbox" :variant :primary
              :on-click #(swap! sandboxes-state assoc :run-dialog-open? true)}]
    [:segmented {:items ["all" "running" "succeeded" "failed"]
                 :index ({:all 0 :running 1 :succeeded 2 :failed 3} (:filter @sandboxes-state))
                 :on-change #(swap! sandboxes-state assoc :filter ([:all :running :succeeded :failed] %))}]
    [:input {:label "Filter" :value (:search @sandboxes-state)
             :on-change #(swap! sandboxes-state assoc :search %)}]]
   (when (empty? (:items @sandboxes-state))
     [:text {:text "No sandboxes yet — run a jolt-sandbox forward microVM against this VM's image."}])
   (for [sb (:items @sandboxes-state)]
     ^{:key (:id sb)}
     [:row {:gap 8}
      [:text {:text (str (:name sb) " " (:runtime sb) " " (name (:phase sb)))}]
      [:icon-button {:icon "scroll" :tooltip "View logs/result" :on-click #(swap! sandboxes-state assoc :sheet-open? true :sheet-tab :logs)}]
      [:icon-button {:icon "x" :tooltip "Cancel" :on-click #(do (vm/cancel-sandbox! (:id sb)) (swap! sandboxes-state update :items (fn [xs] (remove (fn [i] (= (:id i) (:id sb))) xs))))}]
      [:icon-button {:icon "refresh-cw" :tooltip "Rerun" :on-click #(vm/rerun-sandbox! (:id sb))}]])
   [stub-note :sandboxes-tab]])

(defn sandbox-run-dialog []
  (let [d (:draft @sandboxes-state)]
    [:column {:pad 16 :gap 8}
     [:heading {:text "Run forward sandbox" :level 3}]
     [:input {:label "Name (optional)" :value (:name d)
              :on-change #(swap! sandboxes-state update :draft assoc :name %)}]
     [:row {:gap 12}
      [:segmented {:items ["python" "clojure" "node" "bash"]
                   :index ({"python" 0 "clojure" 1 "node" 2 "bash" 3} (:runtime d))
                   :on-change #(swap! sandboxes-state update :draft assoc :runtime ([:python :clojure :node :bash] %))}]
      [:input {:label "Library / entrypoint" :value (:entrypoint d)
               :on-change #(swap! sandboxes-state update :draft assoc :entrypoint %)}]]
     [:input {:label "Args (JSON array)" :value (:args-json d)
              :on-change #(swap! sandboxes-state update :draft assoc :args-json %)}]
     [:input {:label "Kwargs (JSON object)" :value (:kwargs-json d)
              :on-change #(swap! sandboxes-state update :draft assoc :kwargs-json %)}]
     [:switch {:label "Allow network" :checked (:network? d)
               :on-change #(swap! sandboxes-state update :draft assoc :network? %)}]
     [:text {:text "Off by default. Enable if the forward call downloads a model."}]
     [:row {:gap 8}
      [:button {:label "Cancel" :on-click #(swap! sandboxes-state assoc :run-dialog-open? false)}]
      [:button {:label "Run sandbox" :variant :primary
                :on-click #(do (vm/run-sandbox! (:draft @sandboxes-state)) (swap! sandboxes-state update :items conj (assoc (:draft @sandboxes-state) :id (str "sb-" (count (:items @sandboxes-state))) :phase :running)) (swap! sandboxes-state assoc :run-dialog-open? false))}]]
     [stub-note :sandbox-run-dialog]]))

;; ---- 14 flake-builder ------------------------------------------------------

(defonce flake-state
  (r/atom {:source-kind :url :url "" :path "" :inline-nix "" :outputs []
           :output-draft "" :allow-network? false :use-cache? true
           :substituters "" :building? false :log "" :error nil :result nil}))

(defn flake-builder []
  (let [f @flake-state]
    [:column {:pad 16 :gap 8}
     [:heading {:text "Extend image with Nix flake" :level 3}]
     [:segmented {:items ["url" "path" "inline"]
                  :index ({:url 0 :path 1 :inline 2} (:source-kind f))
                  :on-change #(swap! flake-state assoc :source-kind ([:url :path :inline] %))}]
     (case (:source-kind f)
       :url [:input {:label "Flake URL" :value (:url f) :on-change #(swap! flake-state assoc :url %)}]
       :path [:row {:gap 8} [:text {:text (str "path: " (:path f))} [:button {:label "Choose…" :on-click #(swap! flake-state assoc :path (vm/choose-path!))}]]]
       :inline [:input {:label "Inline flake.nix" :value (:inline-nix f) :on-change #(swap! flake-state assoc :inline-nix %)}])
     [:row {:gap 8}
      [:input {:label "Output" :value (:output-draft f)
               :on-change #(swap! flake-state assoc :output-draft %)}]
      [:button {:label "Add" :on-click #(swap! flake-state (fn [s] (-> s (update :outputs conj (:output-draft s)) (assoc :output-draft ""))))}]]
     (for [o (:outputs @flake-state)]
       ^{:key o} [:text {:text (str "output: " o)}])
     [:switch {:label "Allow network during build" :checked (:allow-network? f)
               :on-change #(swap! flake-state assoc :allow-network? %)}]
     [:text {:text "Builds run in a disposable sandbox microVM; network is off by default."}]
     [:row {:gap 8}
      [:button {:label "Close" :on-click #(swap! flake-state assoc :building? false :log "")}]
      [:button {:label "Build flake image" :variant :primary :on-click #(do (vm/build-flake! @flake-state) (swap! flake-state assoc :building? true :log "build started"))}]]
     [stub-note :flake-builder]]))

;; ---- 15 agent-access-settings / 16 agent-access-tab ------------------------

(defonce agent-state
  (r/atom {:enabled? false :bind-mode :loopback :port 8384 :tls-required? false
           :auth-mode :bearer :tokens [] :claims [] :audit []
           :create-token-open? false :token-draft {:name "" :scopes [] :expiry :24h}}))

(defn agent-access-settings []
  (let [a @agent-state]
    [:column {:pad 16 :gap 8}
     [:heading {:text "Agent access & metadata API" :level 3}]
     (when-not (:enabled? a) [:text {:text "Metadata API is disabled — enable it for agent harnesses such as Faraday."}])
     [:switch {:label "Enable metadata API" :checked (:enabled? a)
               :on-change #(swap! agent-state assoc :enabled? %)}]
     [:segmented {:items ["loopback" "unix" "lan"]
                  :index ({:loopback 0 :unix 1 :lan 2} (:bind-mode a))
                  :on-change #(swap! agent-state assoc :bind-mode ([:loopback :unix :lan] %))}]
     (when (#{:loopback :lan} (:bind-mode a))
       [:input {:label "Port" :value (str (:port a)) :on-change #(swap! agent-state assoc :port %)}])
     [:switch {:label "Require TLS" :checked (:tls-required? a)
               :on-change #(swap! agent-state assoc :tls-required? %)}]
     (when (and (= (:bind-mode a) :lan) (not (:tls-required? a)))
       [:text {:text "LAN exposure without TLS is blocked."}])
     [:row {:gap 8} [:button {:label "Create token" :variant :primary :on-click #(do (vm/create-token! (:token-draft @agent-state)) (swap! agent-state update :tokens conj (:token-draft @agent-state)) (swap! agent-state assoc :create-token-open? false))}]]
     (when (empty? (:tokens a)) [:text {:text "No API tokens — create a scoped token for Faraday."}])
     (for [t (:tokens @agent-state)]
       ^{:key (:name t)} [:row {:gap 8} [:text {:text (str (:name t) " " (:scopes t))} [:icon-button {:icon "trash" :tooltip "Revoke token" :on-click #(vm/revoke-token! (:name t))}]]])
     [:text {:text (str "Discovery URL: http://" (name (:bind-mode a)) ":" (:port a) "/.well-known/hyperjay-agent")}]
     [:text {:text "Copied Faraday configs reference env:HYPERJAY_AGENT_TOKEN, never the token value."}]
     [stub-note :agent-access-settings]]))

(defonce vm-access-state (r/atom {:eligible? false :labels {} :mint-token-open? false :minted nil}))

(defn agent-access-tab []
  (let [v @vm-access-state]
    [:column {:pad 16 :gap 8}
     [:heading {:text "Agent access" :level 3}]
     [:switch {:label "Allow agent access to this VM" :checked (:eligible? v)
               :on-change #(swap! vm-access-state assoc :eligible? %)}]
     [:text {:text "Faraday selects VMs by label and capability, e.g. role=forward-worker."}]
     (when (:eligible? v)
       [:column {:gap 4}
        [:text {:text "VM metadata / health / sandboxes / logs (SSE) endpoints listed here"}]
        [:row {:gap 8}
         [:button {:label "Copy Faraday target" :variant :primary :on-click #(vm/copy-to-clipboard! (str "http://" (name (:bind-mode @agent-state)) ":" (:port @agent-state) "/.well-known/hyperjay-agent"))}]
         [:button {:label "Mint VM token…" :on-click #(swap! vm-access-state assoc :minted (vm/mint-vm-token!) :mint-token-open? false)}]]])
     [stub-note :agent-access-tab]]))

;; ---- 17 cedar-policy-manager / 18 cedar-policy-editor ----------------------

(defonce cedar-state
  (r/atom {:store "hyperjay-default" :policies [] :schema-present? false
           :section :policies :filter :all :search "" :validation-mode :strict
           :editor-open? false :editor-tab :form :editor-mode :new
           :draft {:name "" :description "" :effect :permit :principal-kind :any
                   :principal-value "" :action "" :resource-kind :any :resource-value ""
                   :code "" :syntax-error? false}}))

(defn cedar-policy-manager []
  (let [c @cedar-state
        rows (fn [ps] (map (fn [p] ^{:key (:id p)}
                             [:row {:gap 8}
                              [:text {:text (str (:name p) " " (name (:effect p)) " " (:validation p))}]
                              [:icon-button {:icon "pencil" :tooltip "Edit" :on-click #(swap! cedar-state assoc :editor-mode :edit :editor-open? true)}]])
                           ps))]
    [:column {:pad 16 :gap 8}
     [:heading {:text "Cedar policies" :level 3}]
     [:row {:gap 8}
      [:text {:text (str "store " (:store c) " — " (count (:policies c)) " policies")}]
      [:status-tag {:label (name (:validation-mode c))}]]
     (when-not (:schema-present? c)
       [:text {:text "No schema loaded — invalid policies are ignored at runtime and can silently produce deny."}])
     [:segmented {:items ["policies" "schema" "test-bench" "settings"]
                  :index ({:policies 0 :schema 1 :test-bench 2 :settings 3} (:section c))
                  :on-change #(swap! cedar-state assoc :section ([:policies :schema :test-bench :settings] %))}]
     (case (:section c)
       :policies
       (into [:column {:gap 4}
              [:row {:gap 8}
               [:input {:label "Filter" :value (:search c) :on-change #(swap! cedar-state assoc :search %)}]
               [:segmented {:items ["all" "permit" "forbid" "invalid"]
                            :index ({:all 0 :permit 1 :forbid 2 :invalid 3} (:filter c))
                            :on-change #(swap! cedar-state assoc :filter ([:all :permit :forbid :invalid] %))}]
               [:button {:label "New policy" :variant :primary :on-click #(swap! cedar-state assoc :editor-open? true)}]]
              (when (empty? (:policies c))
                [:text {:text "No policies — default deny until a permit matches."}])]
             (rows (:policies @cedar-state)))
       :schema [:text {:text "[stub schema editor]"}]
       :test-bench [:column {:gap 4} [:text {:text "[stub test bench: principal/action/resource → allow/deny, default deny]"}]]
       :settings [:column {:gap 4} [:segmented {:items ["strict" "off"] :index ({:strict 0 :off 1} (:validation-mode c)) :on-change #(swap! cedar-state assoc :validation-mode ([:strict :off] %))}]])
     [stub-note :cedar-policy-manager]]))
(defn cedar-policy-editor []
  (let [c @cedar-state]
    (let [d (:draft c)]
    [:column {:pad 16 :gap 8}
     [:heading {:text "Cedar policy editor" :level 3}]
     [:segmented {:items ["form" "code"]
                  :index ({:form 0 :code 1} (:editor-tab c))
                  :on-change #(swap! cedar-state assoc :editor-tab ([:form :code] %))}]
     (case (:editor-tab c)
       :form
       [:column {:gap 4}
        [:input {:label "Policy name" :value (:name d) :on-change #(swap! cedar-state update :draft assoc :name %)}]
        [:input {:label "Description" :value (:description d) :on-change #(swap! cedar-state update :draft assoc :description %)}]
        [:segmented {:items ["permit" "forbid"] :index ({:permit 0 :forbid 1} (:effect d))
                     :on-change #(swap! cedar-state update :draft assoc :effect ([:permit :forbid] %))}]
        [:select {:label "Principal" :options ["any" "==" "in" "is"] :value (name (:principal-kind d)) :on-change #(swap! cedar-state update :draft assoc :principal-kind ([:any :== :in :is] %))}]
        [:input {:label "Action" :value (:action d) :on-change #(swap! cedar-state update :draft assoc :action %)}]
        [:input {:label "Resource" :value (:resource-value d) :on-change #(swap! cedar-state update :draft assoc :resource-value %)}]]
       :code [:input {:label "Cedar source" :value (:code d) :on-change #(swap! cedar-state update :draft assoc :code %)}])
     (when (:syntax-error? c) [:text {:text "Syntax error — save blocked in strict mode."}])
     [:row {:gap 8}
      [:button {:label "Cancel" :on-click #(swap! cedar-state assoc :editor-open? false)}]
      (when (= (:editor-mode c) :edit) [:button {:label "Duplicate" :on-click #(vm/duplicate-policy! (:draft @cedar-state))}])
      [:button {:label "Save policy" :variant :primary :on-click #(do (vm/save-policy! (:draft @cedar-state)) (swap! cedar-state update :policies conj (assoc (:draft @cedar-state) :id (str "pol-" (count (:policies @cedar-state))) :validation :valid)) (swap! cedar-state assoc :editor-open? false))}]]
     [stub-note :cedar-policy-editor]])))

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
(defmethod screen :sandboxes-tab [_] [sandboxes-tab])
(defmethod screen :sandbox-run-dialog [_] [sandbox-run-dialog])
(defmethod screen :flake-builder [_] [flake-builder])
(defmethod screen :agent-access-settings [_] [agent-access-settings])
(defmethod screen :agent-access-tab [_] [agent-access-tab])
(defmethod screen :cedar-policy-manager [_] [cedar-policy-manager])
(defmethod screen :cedar-policy-editor [_] [cedar-policy-editor])

(defn app []
  [:column {:pad 8 :gap 8}
   (screen (:screen @nav))])
