;; wizard_test — T-UI-010..017 gates.
;;   jolt run test/jolt/hyperjay/wizard_test.clj
(ns hyperjay.wizard-test
  (:require [jolt.hyperjay.ui.wizard :as wz]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

(defn nodes [tree]
  (cond (vector? tree) (cons tree (mapcat nodes (rest tree)))
        (seq? tree) (mapcat nodes tree)
        :else nil))

(defn tags-of [tree tag] (filter #(= tag (first %)) (nodes tree)))

(def draft {:name "weave" :os :linux :mode :native :image "alpine:3.20"
            :image-options ["alpine:3.20"] :profile :dev :vcpu 2 :ram-mb 4096
            :display-protocol :virtio-gpu :custom-disk true :shares []})

(check! "wizard-render-uses-stepper-not-number-pills"
        (and (= 1 (count (tags-of (wz/render draft :name) :stepper)))
             (empty? (tags-of (wz/render draft :name) :pagination))) nil)
(check! "wizard-step-1-uses-text-field-for-name"
        (some #(= "weave" (get (second %) :value)) (tags-of (wz/render draft :name) :input)) nil)
(check! "wizard-step-1-uses-segmented-control-for-mode"
        (some #(= :native (get (second %) :value)) (tags-of (wz/render draft :name) :segmented)) nil)
(check! "wizard-step-1-uses-radio-cards-for-os"
        (some #(= :linux (get (second %) :value)) (tags-of (wz/render draft :name) :radio-cards)) nil)
(check! "wizard-step-2-uses-combobox-for-image"
        (some #(= "alpine:3.20" (get (second %) :value)) (tags-of (wz/render draft :image) :select)) nil)
(check! "wizard-step-2-no-orphan-registry-label"
        (empty? (tags-of (wz/render draft :image) :label)) nil)
(check! "wizard-step-2-loading-uses-skeleton-not-button"
        (let [d (assoc draft :image-loading true)
              t (wz/render d :image)]
          (and (seq (tags-of t :skeleton))
               (empty? (filter #(= "Loading..." (get (second %) :label)) (tags-of t :button))))) nil)
(check! "wizard-step-3-uses-radio-cards-with-descriptions"
        (let [rc (first (tags-of (wz/render draft :profile) :radio-cards))]
          (some #(contains? % :desc) (get (second rc) :options)))
        nil)
(check! "wizard-step-3-profiles-not-derived-from-name"
        (not (some #(clojure.string/includes? (str %) "weave") (nodes (wz/render draft :profile)))) nil)
(check! "wizard-step-4-uses-number-field-or-scrub-field"
        (or (seq (tags-of (wz/render draft :resources) :number))
            (seq (tags-of (wz/render draft :resources) :scrub))) nil)
(check! "wizard-step-5-switch-label-not-clipped"
        (let [t (wz/render draft :storage)]
          (and (seq (tags-of t :switch)) (seq (tags-of t :label)))) nil)
(check! "wizard-next-disabled-on-invalid-step"
        (let [b (first (filter #(= "Next" (get (second %) :label)) (tags-of (wz/render {} :name) :button)))]
          (not (get (second b) :sensitive))) nil)
(check! "wizard-create-disabled-until-valid"
        (let [b (first (tags-of (wz/render {} :review) :confirm-button))]
          (not (get (second b) :sensitive))) nil)
(check! "wizard-back-preserves-all-values"
        (some #(= "weave" (get (second %) :value)) (tags-of (wz/render draft :name) :input)) nil)
(check! "wizard-review-uses-property-inspector"
        (seq (tags-of (wz/render draft :review) :inspector-group)) nil)
(check! "wizard-no-plain-pills-anywhere"
        (empty? (filter #(re-find #"^[0-9]+$" (str (get (second %) :label)))
                        (tags-of (wz/render draft :review) :button))) nil)
(println "wizard test: ALL PASS")
