(ns jolt.hyperjay.bdd.wire-frames-steps
  "tbd step definitions for spec/wire-frames.feature — the render tier.
   Renders hyperjay.wire-frames.app directly and walks the hiccup tree."
  (:require [tbd :as g]
            [hyperjay.wire-frames.app :as app]
            [hyperjay.wire-frames.backend :as vm]
            [hyperjay.wire-frames.stub-vm :as stub]
            [clojure.string :as str]))

(def assert! g/assert!)

(defn- nodes
  "All hiccup node vectors in a rendered tree."
  [t]
  (filterv #(and (vector? %) (keyword? (first %))) (tree-seq coll? seq t)))

(defn- node-props [n] (when (map? (second n)) (second n)))

(defn- node-text
  "Visible text of a node: its :text/:label, else its string children."
  [n]
  (let [p (node-props n)]
    (or (:text p) (:label p) (:title p) (:description p)
        (when-let [cs (seq (drop-while map? (rest n)))]
          (apply str (keep (fn [c] (cond (string? c) c
                                         (vector? c) (node-text c)
                                         :else nil)) cs))))))

(defonce last-tree (atom nil))
(defn- rendered [] (app/app))
(defn- remember! [t] (reset! last-tree t) t)

(def wire-frames-step-defs
  [;; ─── navigation / rendering ──────────────────────────────────────────
   [#"^(?:Given|When|Then|And) (?:the wire-frame app is on|I render) the ([a-z-]+) screen$"
    (fn [screen]
      (reset! vm/force-stub true)
      (stub/reset-fixture!)
      (swap! app/nav assoc :screen (keyword screen))
      (when (= screen "create-vm")
        (swap! app/wizard assoc :step 0))
      (when (#{"snapshots" "devices"} screen)
        (swap! app/nav assoc :selected-vm (:id (first (vm/list-vms)))))
      (when (= screen "command-palette")
        (swap! app/nav assoc :palette-open? true))
      (remember! (rendered))
      true)]

   [#"^(?:Given|When|Then|And) the fleet and display screens$"
    (fn [] (swap! app/nav assoc :screen :fleet-home) true)]

   [#"^(?:Given|When|Then|And) the app is on the ([a-z-]+) screen$"
    (fn [screen]
      (assert! (= (keyword screen) (:screen @app/nav))
               (str "screen " (:screen @app/nav)))
      true)]

   [#"^(?:Given|When|Then|And) I render the app shell with body \"([^\"]+)\"$"
    (fn [body]
      (remember! (app/app-shell [:text {:text body}])))
    (fn [body]
      (assert! (some #(= body (node-text %)) (nodes (app/app-shell [:text {:text body}])))
               (str "shell body missing " body))
      true)]

   [#"^(?:Given|When|Then|And) the app navigates to settings and back$"
    (fn []
      (app/go! :settings)
      (app/go! :fleet-home)
      true)]

   ;; ─── content assertions ──────────────────────────────────────────────
   [#"^(?:Given|When|Then|And) the rendered screen contains \"([^\"]+)\"$"
    (fn [s]
      (let [texts (map node-text (nodes (or @last-tree (rendered))))]
        (assert! (some #(and (string? %) (str/includes? % s)) texts)
                 (str "rendered screen missing " (pr-str s))))
      true)]

   [#"^(?:Given|When|Then|And) the fleet table shows (\\d+) vm rows$"
    (fn [n]
      (let [c (count (filter #(= :table-row (first %)) (nodes (rendered))))]
        (assert! (= (parse-long n) c) (str "fleet rows " c)))
      true)]

   [#"^(?:Given|When|Then|And) every button, switch, icon-button, number and slider has a non-blank label$"
    (fn []
      (let [bad (filter (fn [n] (str/blank? (:label (node-props n))))
                        (filter #(contains? #{:button :switch :icon-button :number :slider}
                                            (first %))
                                (nodes (rendered))))]
        (assert! (empty? bad) (str "unlabeled controls " (count bad))))
      true)]

   [#"^(?:Given|When|Then|And) the scanout surface is drawn$"
    (fn [] (g/pending! "scanout needs the GL backend; covered by geometry_test"))]])

(def defs
  "Render-tier step defs — combine in jolt.hyperjay.bdd.run."
  wire-frames-step-defs)
