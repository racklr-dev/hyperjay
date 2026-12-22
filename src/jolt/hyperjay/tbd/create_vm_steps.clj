(ns jolt.hyperjay.tbd.create-vm-steps
  "tbd step definitions for the Create VM wizard flow and image picker."
  (:require [tbd :as g]
            [hyperjay.wire-frames.app :as app]
            [hyperjay.wire-frames.backend :as vm]
            [hyperjay.wire-frames.stub-vm :as stub]
            [hyperjay.wire-frames.image-ref :as iref]
            [clojure.string :as str]))

(def assert! g/assert!)

(defn- reset-wizard! []
  (reset! vm/force-stub true)
  (reset! stub/state (assoc @stub/state :vms []))
  (reset! app/wizard app/default-wizard)
  (reset! app/nav {:screen :create-vm :selected-vm nil :wizard-step 0
                   :palette-open? false :settings-section :general :toast nil}))

(defn- find-prop [tree label]
  (some (fn [n]
          (when (and (vector? n) (contains? #{:prop :prop-text} (first n)))
            (let [a (second n)]
              (when (= label (:label a)) (:value a)))))
        (tree-seq coll? seq tree)))

(defn- node-labels [tree]
  (->> (tree-seq coll? seq tree)
       (filter vector?)
       (map (fn [n] (let [a (second n)] (when (map? a) (or (:text a) (:title a))))))
       (remove nil?)
       (into [])))

(defn- node-texts [tree]
  (->> (tree-seq coll? seq tree)
       (filter vector?)
       (map (fn [n] (when (= :text (first n)) (:text (second n)))))
       (remove nil?)
       (into [])))

(def defs
  [;; ─── setup ────────────────────────────────────────────────────────────
   [#"^(?:Given|When|Then|And) the fleet is empty$"
    (fn [] (reset! vm/force-stub true)
           (reset! stub/state (assoc @stub/state :vms []))
           (reset! app/wizard app/default-wizard)
           true)]

   [#"^(?:Given|When|Then|And) the wizard is reset and I am on the create-vm screen$"
    (fn [] (reset-wizard!) true)]

   [#"^(?:Given|When|Then|And) the wizard is advanced to step (\d+)$"
    (fn [n] (swap! app/wizard assoc :step (parse-long n)) true)]

   [#"^(?:Given|When|Then|And) I set image source to \"([^\"]+)\"$"
    (fn [s] (swap! app/wizard assoc :image-source (keyword s)) true)]

   [#"^(?:Given|When|Then|And) I pick catalog image \"([^\"]+)\"$"
    (fn [name]
      (let [img (first (filter #(= name (:name %)) (vm/catalog-images)))]
        (assert! img (str "no catalog image named " name))
        (swap! app/wizard assoc :image (:ref img)
               :image-digest nil :image-resolved nil :pull-state :not-pulled)
        true))]

   [#"^(?:Given|When|Then|And) I pick catalog tag \"([^\"]+)\"$"
    (fn [tag]
      (let [ref (:image @app/wizard)]
        (swap! app/wizard assoc :image (iref/replace-tag ref tag))
        true))]

   [#"^(?:Given|When|Then|And) I search registry for \"([^\"]+)\"$"
    (fn [q]
      (let [res (vm/search-images q)]
        (swap! app/wizard assoc :image-search q
               :image-search-results res
               :image-search-status (if (seq res) :loaded :empty)))
      true)]

   [#"^(?:Given|When|Then|And) I select registry result \"([^\"]+)\"$"
    (fn [ref]
      (swap! app/wizard assoc :image ref
             :image-digest nil :image-resolved nil :pull-state :not-pulled)
      true)]

   [#"^(?:Given|When|Then|And) I pick local image \"([^\"]+)\"$"
    (fn [ref]
      (swap! app/wizard assoc :image ref :pull-state :pulled
             :image-digest nil :image-resolved nil)
      true)]

   [#"^(?:Given|When|Then|And) I set manual ref to \"([^\"]*)\"$"
    (fn [r] (swap! app/wizard assoc :image r
                   :image-source :manual
                   :image-digest nil :image-resolved nil)
           true)]

   [#"^(?:Given|When|Then|And) I resolve the manual manifest$"
    (fn []
      (when-let [m (vm/resolve-manifest (:image @app/wizard))]
        (swap! app/wizard assoc :image-resolved m :image-digest (:digest m)))
      true)]

   [#"^(?:Given|When|Then|And) I resolve the current image digest$"
    (fn []
      (when-let [m (vm/resolve-manifest (:image @app/wizard))]
        (swap! app/wizard assoc :image-resolved m :image-digest (:digest m)))
      true)]

   [#"^(?:Given|When|Then|And) I click Pull now$"
    (fn []
      (swap! app/wizard assoc :pull-state :pulling :pull-progress 0.0 :pull-error nil)
      (vm/pull-image! (:image @app/wizard)
                      {:on-progress (fn [p ph] (swap! app/wizard assoc :pull-progress p :pull-phase ph))
                       :on-done (fn [_] (swap! app/wizard assoc :pull-state :pulled :pull-progress 1.0))
                       :on-error (fn [e] (swap! app/wizard assoc :pull-state :error :pull-error e))})
      true)]

   [#"^(?:Given|When|Then|And) I click Pin digest$"
    (fn []
      (let [w @app/wizard
            d (or (:image-digest w) (:digest (:image-resolved w)))]
        (when d (swap! app/wizard assoc :image (iref/with-digest (:image w) d))))
      true)]

   [#"^(?:Given|When|Then|And) I set the wizard name to \"([^\"]*)\"$"
    (fn [n] (swap! app/wizard assoc :name n) true)]

   [#"^(?:Given|When|Then|And) I click Next$"   (fn [] (app/wizard-next!) true)]
   [#"^(?:Given|When|Then|And) I click Back$"   (fn [] (app/wizard-back!) true)]
   [#"^(?:Given|When|Then|And) I click Cancel$" (fn [] (app/wizard-cancel!) true)]
   [#"^(?:Given|When|Then|And) I click Create$" (fn [] (app/create-from-wizard!) true)]

   [#"^(?:Given|When|Then|And) the pull state is set to \"([^\"]+)\"$"
    (fn [s] (swap! app/wizard assoc :pull-state (keyword s)) true)]

   [#"^(?:Given|When|Then|And) the pull state is \"([^\"]+)\"$"
    (fn [s] (assert! (= (keyword s) (:pull-state @app/wizard))
                     (str "pull-state " (:pull-state @app/wizard))) true)]

   ;; ─── assertions ───────────────────────────────────────────────────────
   [#"^(?:Given|When|Then|And) the wizard step is (\d+)$"
    (fn [n] (assert! (= (parse-long n) (:step @app/wizard))
                     (str "step " (:step @app/wizard))) true)]

   [#"^(?:Given|When|Then|And) the wizard name is \"([^\"]*)\"$"
    (fn [n] (assert! (= n (:name @app/wizard))
                     (str "name " (pr-str (:name @app/wizard)))) true)]

   [#"^(?:Given|When|Then|And) the wizard image is \"([^\"]+)\"$"
    (fn [ref] (assert! (= ref (:image @app/wizard))
                       (str "image " (pr-str (:image @app/wizard)))) true)]

   [#"^(?:Given|When|Then|And) the wizard image is not \"([^\"]+)\"$"
    (fn [ref] (assert! (not= ref (:image @app/wizard))
                       (str "image must not be " ref)) true)]

   [#"^(?:Given|When|Then|And) the step 1 picker uses source \"([^\"]+)\"$"
    (fn [s] (assert! (= (keyword s) (:image-source @app/wizard))
                     (str "source " (:image-source @app/wizard))) true)]

   [#"^(?:Given|When|Then|And) Next is enabled$"  (fn [] (assert! (app/wizard-next-enabled?) "Next disabled") true)]
   [#"^(?:Given|When|Then|And) Next is disabled$" (fn [] (assert! (not (app/wizard-next-enabled?)) "Next enabled") true)]
   [#"^(?:Given|When|Then|And) Next is not rendered$" (fn [] (assert! (not (app/wizard-next-enabled?)) "Next present") true)]
   [#"^(?:Given|When|Then|And) Create is enabled$" (fn [] (assert! (app/wizard-create-enabled?) "Create disabled") true)]
   [#"^(?:Given|When|Then|And) Back is disabled$"  (fn [] (assert! (= 0 (:step @app/wizard)) "Back enabled") true)]
   [#"^(?:Given|When|Then|And) Back is enabled$"   (fn [] (assert! (> (:step @app/wizard) 0) "Back disabled") true)]

   [#"^(?:Given|When|Then|And) the current screen is \"([^\"]+)\"$"
    (fn [s] (assert! (= (keyword s) (:screen @app/nav))
                     (str "screen " (:screen @app/nav))) true)]

   [#"^(?:Given|When|Then|And) the fleet has (\d+) VMs?$"
    (fn [n] (assert! (= (parse-long n) (count (vm/list-vms)))
                     (str "fleet " (count (vm/list-vms)))) true)]

   [#"^(?:Given|When|Then|And) the new VM state is \"([^\"]+)\"$"
    (fn [s]
      (let [v (vm/get-vm (:selected-vm @app/nav))]
        (assert! (and v (= (keyword s) (:state v)))
                 (str "state " (:state v))))
      true)]

   [#"^(?:Given|When|Then|And) the search results are not empty$"
    (fn [] (assert! (seq (:image-search-results @app/wizard)) "no results") true)]

   [#"^(?:Given|When|Then|And) every search result contains \":\"$"
    (fn [] (assert! (every? #(str/includes? (:ref %) ":")
                            (:image-search-results @app/wizard))
                    "bare tag in results") true)]

   [#"^(?:Given|When|Then|And) the image digest is set$"
    (fn [] (assert! (some? (:image-digest @app/wizard)) "no digest") true)]

   [#"^(?:Given|When|Then|And) the wizard image contains \"([^\"]+)\"$"
    (fn [sub] (assert! (str/includes? (:image @app/wizard) sub)
                       (str "image " (:image @app/wizard))) true)]

   [#"^(?:Given|When|Then|And) the preview shows \"([^\"]+)\"$"
    (fn [text]
      (assert! (some #(str/includes? (str %) text) (node-labels (app/create-vm)))
               (str "preview missing " text))
      true)]

   [#"^(?:Given|When|Then|And) the review shows label \"([^\"]+)\" with value \"([^\"]+)\"$"
    (fn [label value]
      (assert! (= value (find-prop (app/create-vm) label))
               (str "prop " label "=" value))
      true)]

   [#"^(?:Given|When|Then|And) the review does not contain raw concatenated text$"
    (fn []
      (assert! (not-any? #(and (string? %) (re-find #"name .* os .* mem .* cpus" %)) (node-texts (app/create-vm)))
               "raw text found in review")
      true)]])