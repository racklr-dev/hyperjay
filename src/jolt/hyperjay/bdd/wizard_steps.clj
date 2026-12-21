(ns jolt.hyperjay.bdd.wizard-steps
  "tbd step definitions for the Create VM wizard primary flow.
   Drives the app state atoms directly — pure state tier, no rendering."
  (:require [tbd :as g]
            [hyperjay.wire-frames.app :as app]
            [hyperjay.wire-frames.backend :as vm]
            [hyperjay.wire-frames.stub-vm :as stub]
            [clojure.string :as str]))

(def assert! g/assert!)

(defn reset-app! []
  (reset! app/wizard (assoc app/default-wizard :name "vm-1"))
  (reset! app/nav {:screen :create-vm :selected-vm nil :wizard-step 0
                   :palette-open? false :settings-section :general :toast nil})
  (reset! vm/force-stub true)
  (reset! stub/state (assoc @stub/state :vms [])))

(def wizard-step-defs
  [;; ─── setup ────────────────────────────────────────────────────────────
   [#"^(?:Given|When|Then|And) the wizard is reset and I am on the create-vm screen$"
    (fn [] (reset-app!) true)]

   [#"^(?:Given|When|Then|And) the fleet has (\d+) VMs?$"
    (fn [n]
      (assert! (= (parse-long n) (count (vm/list-vms)))
               (str "fleet has " (count (vm/list-vms)) " VMs")) true)]

   [#"^(?:Given|When|Then|And) the wizard is advanced to step (\d+)$"
    (fn [n]
      (swap! app/wizard assoc :step (parse-long n))
      true)]

   [#"^(?:Given|When|Then|And) the wizard step is (\d+)$"
    (fn [n]
      (assert! (= (parse-long n) (:step @app/wizard))
               (str "wizard step " (:step @app/wizard)))
      true)]

   [#"^(?:Given|When|Then|And) the wizard name is \"([^\"]*)\"$"
    (fn [name]
      (assert! (= name (:name @app/wizard))
               (str "wizard name " (pr-str (:name @app/wizard))))
      true)]

   [#"^(?:Given|When|Then|And) the wizard profile is a known profile$"
    (fn []
      (assert! (contains? #{:desktop-x11 :desktop-wayland :single-app :xfce}
                          (:profile @app/wizard))
               (str "profile " (:profile @app/wizard) " not in catalog"))
      true)]

   [#"^(?:Given|When|Then|And) the wizard image is not \"([^\"]+)\"$"
    (fn [bad]
      (assert! (not= bad (:image @app/wizard))
               (str "image must not be " bad))
      true)]

   ;; ─── actions ──────────────────────────────────────────────────────────
   [#"^(?:Given|When|Then|And) I set the wizard name to \"([^\"]*)\"$"
    (fn [name]
      (swap! app/wizard assoc :name name)
      true)]

   [#"^(?:Given|When|Then|And) I click Next$"
    (fn []
      (when (app/wizard-next-enabled?)
        (swap! app/wizard update :step inc))
      true)]

   [#"^(?:Given|When|Then|And) I click Create$"
    (fn []
      (let [w @app/wizard]
        (when (and (:name w) (:image w) (:profile w))
          (let [{:keys [id]} (vm/create-vm!
                              {:name (:name w) :profile (:profile w)
                               :image (:image w) :cpus (:cpus w)
                               :memory-mib (:mem-mib w)})]
            (when id
              (swap! app/wizard (constantly (assoc app/default-wizard :name "vm-1")))
              (swap! app/nav assoc :selected-vm id :screen :display)))))
      true)]

   [#"^(?:Given|When|Then|And) I click Cancel$"
    (fn []
      (reset! app/wizard (assoc app/default-wizard :name "vm-1"))
      (swap! app/nav assoc :screen :fleet-home)
      true)]

   ;; ─── assertions ───────────────────────────────────────────────────────
   [#"^(?:Given|When|Then|And) Next is enabled$"
    (fn []
      (assert! (app/wizard-next-enabled?)
               (str "Next should be enabled at step " (:step @app/wizard)))
      true)]

   [#"^(?:Given|When|Then|And) Next is disabled$"
    (fn []
      (assert! (not (app/wizard-next-enabled?))
               "Next should be disabled")
      true)]

   [#"^(?:Given|When|Then|And) Next is not rendered$"
    (fn []
      (assert! (not (app/wizard-next-enabled?))
               "Next should not be rendered on review")
      true)]

   [#"^(?:Given|When|Then|And) Create is enabled$"
    (fn []
      (assert! (app/wizard-create-enabled?)
               (str "Create should be enabled at step " (:step @app/wizard)))
      true)]

   [#"^(?:Given|When|Then|And) Back is disabled$"
    (fn []
      (assert! (= 0 (:step @app/wizard))
               "Back should be disabled on step 0")
      true)]

   [#"^(?:Given|When|Then|And) Back is enabled$"
    (fn []
      (assert! (> (:step @app/wizard) 0)
               "Back should be enabled after step 0")
      true)]

   [#"^(?:Given|When|Then|And) the current screen is \"([^\"]+)\"$"
    (fn [s]
      (assert! (= (keyword s) (:screen @app/nav))
               (str "screen " (:screen @app/nav)))
      true)]

   [#"^(?:Given|When|Then|And) the new VM state is \"([^\"]+)\"$"
    (fn [state]
      (let [id (:selected-vm @app/nav)
            v  (vm/get-vm id)]
        (assert! (and v (= (keyword state) (:state v)))
                 (str "new VM state " (:state v))))
      true)]

   [#"^(?:Given|When|Then|And) the wizard is reset to step 0 with name \"([^\"]*)\"$"
    (fn [name]
      (assert! (and (= 0 (:step @app/wizard)) (= name (:name @app/wizard)))
               (str "wizard not reset: " @app/wizard))
      true)]

   ;; ─── review screen shape ──────────────────────────────────────────────
   [#"^(?:Given|When|Then|And) the review shows label \"([^\"]+)\" with value \"([^\"]+)\"$"
    (fn [label value]
      (let [tree (app/create-vm)
            props (filter #(and (vector? %) (= :prop-text (first %)))
                          (tree-seq coll? seq tree))]
        (assert! (some (fn [[_ attrs]]
                         (and (= label (:label attrs))
                              (= value (:value attrs))))
                       props)
                 (str "review missing prop " label "=" value)))
      true)]

   [#"^(?:Given|When|Then|And) the review does not contain raw concatenated text$"
    (fn []
      (let [tree (app/create-vm)
            texts (filter #(and (vector? %) (= :text (first %)))
                          (tree-seq coll? seq tree))]
        (assert! (not-any? (fn [[_ attrs]]
                             (and (string? (:text attrs))
                                  (re-find #"name .* os .* mem .* cpus" (:text attrs))))
                           texts)
                 "review must use inspector props, not raw text"))
      true)]])

(def defs
  "Combined step defs — add to jolt.hyperjay.bdd.run or use alone."
  wizard-step-defs)
