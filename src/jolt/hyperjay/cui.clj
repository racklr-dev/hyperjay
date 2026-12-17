;; hyperjay.cui — register hyperjay's GTK4 tag vocabulary on glimmer-cui, so the
;; bench renders on CUI unchanged. Layer 1 of the GTK4->glimmer-cui swap.
;;
;; opts-ptr is strict (errors on any key CUI's option struct lacks), so every
;; GTK-tagged spec filters the props: :spacing/:margin -> :gap/:pad on boxes,
;; and GTK-only keys (:hexpand/:halign/:valign/:tooltip/:wrap/:xalign/:orientation)
;; are dropped. Layout is approximate — correct, not pixel-identical.
(ns jolt.hyperjay.cui
  (:require [clojure.string :as str]
            [cui.raw :as raw]
            [cui.impl :as impl]
            [glimmer-cui.node :as n]
            [glimmer-cui.widgets :as w]))

(defn- markup->text
  "Flatten glimmer-gtk's :markup hiccup to its plain text (drop Pango tags/attrs)."
  [m]
  (cond
    (string? m) m
    (vector? m) (str/join (map markup->text (cond-> (rest m) (map? (second m)) rest)))
    :else ""))

(defn- str-ptr [x] (impl/str-ptr x))

(defn- box-props
  "GTK :spacing/:margin -> CUI :gap/:pad; pass colour/radius/alignment through."
  [p]
  (cond-> {}
    (contains? p :spacing) (assoc :gap (:spacing p))
    (contains? p :margin)  (assoc :pad (:margin p))
    (contains? p :width)   (assoc :width (:width p))
    (contains? p :height)  (assoc :height (:height p))
    (contains? p :bg)      (assoc :bg (:bg p))
    (contains? p :radius)  (assoc :radius (:radius p))
    (contains? p :align)   (assoc :align (:align p))
    (contains? p :justify) (assoc :justify (:justify p))
    (contains? p :wrap)    (assoc :wrap (:wrap p))))

(defn- box-spec [begin-fn]
  {:kind :container
   :compile (fn [_ p]
              (let [o (w/opts-ptr :cui_box (box-props p) #{})]
                {:begin (fn [ui] (begin-fn ui o)) :end raw/cui_box_end}))})

(defn- button-spec []
  {:kind :leaf
   :compile (fn [node p]
              (let [l (str-ptr (or (:label p) "")) o (w/opts-ptr :cui_button_opts {} #{})]
                (fn [ui] (when (raw/cui_button_ex ui l o) (n/fire! node :on-click)))))})

(defn- text-spec []
  {:kind :leaf
   :compile (fn [_ p]
              (let [txt (markup->text (or (:markup p) (:label p) (:text p) ""))
                    a (str-ptr txt)
                    o (w/opts-ptr :cui_text_opts {} #{})]
                (fn [ui] (raw/cui_text_ex ui a o))))})

(defn install!
  "Register hyperjay's GTK tags on glimmer-cui (idempotent)."
  []
  (w/register!
    {:vbox       (box-spec raw/cui_column_begin)
     :column     (box-spec raw/cui_column_begin)
     :hbox       (box-spec raw/cui_row_begin)
     :row        (box-spec raw/cui_row_begin)
     :scrolled   {:kind :container
                  :compile (fn [_ _]
                             (let [o (w/opts-ptr :cui_scroll_opts {} #{})]
                               {:begin (fn [ui] (raw/cui_scroll_begin ui o))
                                :end raw/cui_scroll_end}))}
     :separator  (w/spec-for :separator)
     :spacer     (w/spec-for :spacer)
     :badge      (w/spec-for :badge)
     :progress   (w/spec-for :progress)
     :slider     (w/spec-for :slider)
     :checkbox   (w/spec-for :checkbox)
     :switch     (w/spec-for :switch)
     :dialog-footer (w/spec-for :dialog-footer)
     :button     (button-spec)
     :primary-button (button-spec)
     :label      (text-spec)
     :selectable-label (text-spec)
     :entry      {:kind :leaf
                  :cells [{:prop :value :kind [:text]}]
                  :compile (fn [node p]
                             (let [id (str-ptr (or (:id p) "entry"))
                                   o (w/opts-ptr :cui_input_opts {} #{})
                                   c (n/cell-ptr node :value)
                                   cap (n/cell-cap node :value)]
                               (fn [ui]
                                 (let [r (raw/cui_input_ex ui id c cap o)]
                                   (when-not (zero? r)
                                     (let [v (n/read-cell node :value)]
                                       (when-not (zero? (bit-and r raw/CUI_CHANGED))
                                         (n/note-cell-val! node :value v)
                                         (n/fire! node :on-change v))
                                       (when-not (zero? (bit-and r raw/CUI_SUBMITTED))
                                         (n/fire! node :on-submit v))))))))}
     :frame      {:kind :container
                  :compile (fn [_ p]
                             (let [o (w/opts-ptr :cui_card_opts (box-props p) #{})
                                   lbl (:label p)
                                   h (when lbl (str-ptr lbl))]
                               {:begin (fn [ui]
                                         (let [shown (raw/cui_card_begin ui o)]
                                           (when (and shown h) (raw/cui_heading ui h 3))
                                           shown))
                                :end raw/cui_card_end}))}}))