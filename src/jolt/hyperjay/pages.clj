;; jolt.hyperjay.pages — the nav-selected pages: Settings and Server, 1:1 with
;; spec/utm-ux-cui-spec.md. current-page atom selects which page renders.
(ns jolt.hyperjay.pages)

(defonce current-page (atom :home))

(defn- settings-view []
  [:vbox {:gap 8 :pad 8}
   [:label {:label "Settings"}]
   [:row {:gap 8}
    [:button {:label "System" :on-click #(reset! current-page :settings-system)}]
    [:button {:label "Network" :on-click #(reset! current-page :settings-network)}]]
   (case @current-page
     :settings-system
     [:vbox {:gap 8}
      [:label {:label "Architecture"}]
      [:secondary {:text "aarch64"}]
      [:label {:label "CPU Cores"}]
      [:secondary {:text "2"}]
      [:label {:label "Memory (MB)"}]
      [:secondary {:text "2048"}]]
     :settings-network
     [:vbox {:gap 8}
      [:label {:label "Network mode"}]
      [:secondary {:text "shared"}]
      [:secondary {:text "The guest shares a VLAN with the host."}]]
     [:secondary {:text "select a tab"}])])

(defn- server-view []
  [:vbox {:gap 8 :pad 8}
   [:label {:label "UTM Server"}]
   [:secondary {:text "Stream QEMU-backed VMs to remote clients"}]
   [:button {:label "Enable UTM Server"}]
   [:secondary {:text "Enable UTM Server to allow remote clients to stream VMs."}]])

(defn page-view []
  (case @current-page
    :settings (settings-view)
    :settings-system (settings-view)
    :settings-network (settings-view)
    :server (server-view)
    nil))
