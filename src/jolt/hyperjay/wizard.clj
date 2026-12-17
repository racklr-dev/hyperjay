;; The registry wizard — guided creation from any docker image:tag.
;;
;; pick image:tag -> start (jolt-microvm pulls the image) -> the profile decides
;; what runs. The image entry is free text and accepts ANY OCI reference
;; (alpine:3.20, debian:12, ghcr.io/org/img:v1, …): jolt-microvm's rootfs pulls
;; any docker tag. "Browse tags" lists the tags of whatever registry/repo the
;; entry resolves to (jolt.oci/tags), fetched on a task thread so network I/O
;; never blocks the GTK main thread. Weave hands cards/make-card the image
;; verbatim; the profile decides the apk package set (so non-alpine images must
;; already carry those packages, or use the plain exec path).
(ns jolt.hyperjay.wizard
  (:require [clojure.string :as str]
            [jolt.oci :as oci]
            [jolt.hyperjay.cards :as cards]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.surface :as surface]
            [glimmer.ratom :as r]))

(declare close-modal! wizard-modal)

(defonce wizard
  "Wizard state: status in idle|loading|loaded|error, the free-text image, the
  fetched tags, and the selected profile keyword."
  (r/atom {:status :idle
           :error nil
           :image "alpine:3.20"   ; the default is a convenience, not a ceiling
           :tags []
           :tag-filter ""         ; client-side filter over the fetched tags
           :tag-show-all false    ; cap the rendered tag list until asked
           :profile :desktop-x11
           :name ""               ; the draft VM name; Save stays disabled while blank
           :os nil
           :storage? false
           :shares []
           :step 1}))             ; the chosen OS from the Gallery/OS section

(defn- clean-registry
  "Map oci/parse-ref's registry API host back to the clean registry name."
  [api]
  (if (= api "registry-1.docker.io") "docker.io" api))

(defn image-ref
  "Parse an image reference into {:registry :repo :tag} with a clean registry
  name (docker.io, ghcr.io, …). tag may be a digest (oci/parse-ref handles
  @sha256:...). Accepts alpine, alpine:3.20, library/alpine:3.21,
  docker.io/library/alpine:latest, ghcr.io/o/r:v1, debian:12, ubuntu, …"
  [image]
  (let [{:keys [registry-api repo tag]} (oci/parse-ref image)]
    {:registry (clean-registry registry-api) :repo repo :tag tag}))

(defn with-tag
  "Return image with its tag swapped for tag, keeping registry/repo (and the
  docker.io/library shorthand)."
  [image tag]
  (let [{:keys [registry repo]} (image-ref image)
        prefix (cond
                 (= registry "docker.io")
                 (if (str/starts-with? repo "library/") (subs repo (count "library/")) repo)
                 :else (str registry "/" repo))]
    (str prefix ":" tag)))

(defn tag-rank
  "Sort key: latest and edge first, then 3.x by descending minor, then the rest."
  [t]
  (cond
    (= t "latest") [0 0 ""]
    (= t "edge")   [1 0 ""]
    (re-matches #"3\.\d+.*" t)
    [2 (- (Long/parseLong (second (re-find #"3\.(\d+)" t)))) ""]
    :else [3 0 t]))

(defn load-tags!
  "Fetch tags for the registry/repo the current image resolves to, on a task
  thread."
  []
  (when-not (= :loading (:status @wizard))
    (let [{:keys [registry repo]} (image-ref (:image @wizard))]
      (swap! wizard assoc :status :loading :error nil :tag-filter "" :tag-show-all false)
      (future
        (try
          (let [tags (->> (oci/tags registry repo)
                          (sort-by tag-rank)
                          vec)]
            ;; guard: if the modal was closed while the fetch was in flight,
            ;; don't re-render into a destroyed tree (invalid-memory race)
            (when @wizard-modal
              (swap! wizard assoc :status :loaded :tags tags)))
          (catch Exception e
            (when @wizard-modal
              (swap! wizard assoc :status :error :error (or (ex-message e) (str e))))))))))

(defn start!
  "Start the selected profile on the selected image, focus the new vm, and
  dismiss the wizard modal."
  []
  (let [{:keys [image profile]} @wizard
        card (cards/make-card profile image)]
    (reset! loom/focus (loom/start-card! card)))
  (close-modal!))

;; --- pane --------------------------------------------------------------------
(defn- tag-row [tag]
  (let [selected? (= tag (:tag (image-ref (:image @wizard))))]
    [:button {:label (str (if selected? "▸ " "  ") tag)
              :hexpand true :halign :fill
              :on-click #(swap! wizard assoc :image (with-tag (:image @wizard) tag))}]))

(defn- profile-button [pid]
  (let [p (get cards/profiles pid)
        selected? (= pid (:profile @wizard))]
    [:button {:label (str (if selected? "▸ " "  ") (:name p))
              :hexpand true :halign :fill
              :tooltip (:desc p)
              :on-click #(swap! wizard assoc :profile pid)}]))

;; --- tag list (filter + cap) -------------------------------------------------
;; The registry can return hundreds of tags (alpine has ~232); rendering one
;; button per tag was the "laggy" complaint. matching-tags/visible-tags are pure
;; so the filter + cap are unit-testable (TDD), and the pane renders at most
;; tag-cap rows until the user asks for all of them.
(def ^:private tag-cap 40)

(defn matching-tags
  "Tags matching the substring filter (every tag when the filter is blank)."
  [tags tag-filter]
  (if (seq tag-filter)
    (filterv #(str/includes? % tag-filter) tags)
    (vec tags)))

(defn visible-tags
  "The tags to render: matching, capped at tag-cap unless show-all."
  [tags tag-filter show-all]
  (let [m (matching-tags tags tag-filter)]
    (if show-all m (subvec m 0 (min tag-cap (count m))))))

(defn wizard-pane
  "The guided-creation pane: type any image:tag, browse its tags, pick a profile,
  then start."
  []
  (let [{:keys [status error image tags profile tag-filter tag-show-all]} @wizard
        {:keys [registry repo]} (image-ref image)
        matching (matching-tags tags tag-filter)
        shown (visible-tags tags tag-filter tag-show-all)]
    [:vbox {:spacing 4 :margin 4}
     [:label {:markup [:i (str registry "/" repo)]
              :wrap true :xalign 0.0}]
     [:label {:markup [:b "Image"]}]
     [:entry {:placeholder "any docker image:tag (alpine:3.20, debian:12, ghcr.io/org/img:v1)"
              :text image
              :tooltip (str "jolt-microvm pulls any OCI image:tag. The profile apk-installs "
                            "its packages, so a non-alpine image must already carry them.")
              :on-change #(swap! wizard assoc :image %)}]
     [:button {:label (case status
                        :idle "Browse tags"
                        :loading "Loading…"
                        :loaded "Reload tags"
                        :error "Retry")
               :hexpand true
               :sensitive (not= :loading status)
               :on-click #(load-tags!)}]
     (when (= :error status)
       [:label {:markup [:span {:foreground "#f85149"} (str "error: " error)]
                :wrap true :xalign 0.0}])
     (when (seq tags)
       [:vbox {:spacing 2}
        [:entry {:placeholder "Filter tags…"
                 :text (or tag-filter "")
                 :on-change #(swap! wizard assoc :tag-filter %)}]
        [:scrolled {:vexpand true :height-request 120}
         [:vbox {:spacing 1}
          (for [t shown] (tag-row t))]]
        (when (> (count matching) (count shown))
          [:button {:label (str "Show all " (count matching) " tags")
                    :hexpand true
                    :on-click #(swap! wizard assoc :tag-show-all true)}])])
     [:label {:markup [:b "Profile"]}]
     [:vbox {:spacing 1}
      (for [pid (cards/card-ids)] (profile-button pid))]
     [:primary-button {:label (str "Weave " image)
                       :hexpand true
                       :sensitive (not= :loading status)
                       :on-click #(start!)}]]))

;; --- windowed modal ----------------------------------------------------------
(defonce wizard-modal
  "The open wizard modal's handle ({:window :root} from surface/modal-open!), or nil
  when no modal is up. Imperative state, not reactive: the pane inside re-renders
  on @wizard; this only records the window so it can be closed and released."
  (atom nil))

(defonce open?
  "Reactive flag: the bench renders the wizard inline when true. Works on the CUI
  surface where surface/modal-open! is a no-op."
  (r/atom false))

(defn close-modal!
  "Close the wizard modal and release its mounted tree."
  []
  (reset! open? false)
  (when-let [m @wizard-modal]
    (reset! wizard-modal nil)
    (surface/modal-close! m)))

(defonce wizard-mode
  "The create wizard's mode: :virtualize (jolt-microvm) or :emulate."
  (atom :virtualize))

(defn wizard-dialog
  "The windowed modal body: name, mode, OS, the registry pane, storage/sharing,
  then a name-gated Create."
  []
  [:vbox {:spacing 4 :margin 8 :width-request 400}
 (into [:row {:gap 4 :align :center}]
       (map (fn [s] ^{:key s}
              [:button {:label (str s)
                        :bg (when (= s (:step @wizard)) "#1f6feb")
                        :on-click #(swap! wizard assoc :step s)}])
            [1 2 3 4 5]))
 [:row {:gap 4}
  [:button {:label "Back" :sensitive (> (:step @wizard) 1) :on-click #(swap! wizard update :step dec)}]
  [:button {:label "Next" :sensitive (< (:step @wizard) 5) :on-click #(swap! wizard update :step inc)}]]
   [:label {:markup [:b "Name"]}]
   [:entry {:placeholder "VM name" :text (:name @wizard)
            :on-change #(swap! wizard assoc :name %)}]
   [:row {:spacing 8}
    [:button {:label "Virtualize" :bg (when (= @wizard-mode :virtualize) "#1f6feb") :on-click #(reset! wizard-mode :virtualize)}]
    [:button {:label "Emulate" :bg (when (= @wizard-mode :emulate) "#1f6feb") :on-click #(reset! wizard-mode :emulate)}]]
   [:label {:markup [:b "Operating System"]}]
   [:row {:spacing 4}
    (for [o ["Windows" "Linux" "macOS"]]
      ^{:key o}
      [:button {:label o :bg (when (= (str/lower-case o) (:os @wizard)) "#1f6feb")
                :on-click #(swap! wizard assoc :os (str/lower-case o))}])] 
   (wizard-pane)
   [:label {:markup [:b "Storage"]}]
   [:row {:gap 6 :align :center}
    [:switch {:checked (:storage? @wizard) :on-change #(swap! wizard assoc :storage? %)}]
    [:secondary {:text (if (:storage? @wizard) "Custom disk size/format" "Default disk image; created on first boot.")}]]
   (when (:storage? @wizard)
     [:slider {:min 512 :max 8192 :value 2048 :on-change #(swap! wizard assoc :storage-mib %)}])
   [:label {:markup [:b "Sharing"]}]
   (if (seq (:shares @wizard))
     (into [:vbox {:gap 2}]
           (map (fn [s] ^{:key (:path s)}
                 [:row {:gap 6 :align :center}
                  [:secondary {:text (:path s)}]
                  [:checkbox {:checked (:read-only? s) :on-change #(swap! wizard assoc :shares (mapv #(if (= (:path %) (:path s)) (assoc % :read-only? %) %) (:shares @wizard)))}]
                  [:button {:label "✕" :on-click #(swap! wizard assoc :shares (vec (remove #(= (:path %) (:path s)) (:shares @wizard))))}]])
                (:shares @wizard)))
     [:secondary {:text "No directories shared by default."}])
   [:button {:label "+ Add folder" :on-click #(swap! wizard assoc :shares (conj (:shares @wizard) {:path "~" :read-only? true}))}]
   [:row {:spacing 8}
    [:primary-button {:label "Create" :hexpand true
                      :sensitive (and (seq (:name @wizard)) (seq (:image @wizard)) (not= :loading (:status @wizard)))
                      :on-click #(start!)}]
    [:button {:label "Cancel" :on-click #(close-modal!)}]]])

(defn open-modal!
  "Open the wizard as a windowed modal, transient for the application's active
  window (the bench, when its button opened it). No-op if already open."
  []
  (reset! open? true)
  (when-not @wizard-modal
    (reset! wizard-modal
            (surface/modal-open! {:title "New from registry"
                                  :width 440 :height 540
                                  :hiccup [wizard-dialog]}))))
