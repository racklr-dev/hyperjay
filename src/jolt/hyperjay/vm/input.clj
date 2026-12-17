;; jolt.hyperjay.vm.input — key/pointer events, capture gating, release chord.
(ns jolt.hyperjay.vm.input)

(def scancodes {:a 30 :b 48 :c 46 :enter 28 :esc 1 :f1 59})

(defn key-down [key] (get scancodes key 0))

(defn mod-state [mods]
  {:shift (boolean (mods :shift)) :ctrl (boolean (mods :ctrl)) :alt (boolean (mods :alt))})

(defn pointer [x y w h]
  (when (and (> w 0) (> h 0))
    {:x (min 1.0 (max 0.0 (float (/ x w)))) :y (min 1.0 (max 0.0 (float (/ y h))))}))

(defn send-input! [state ev]
  (if (:input-capture state)
    (conj (:queue state []) ev)
    (:queue state [])))

(defn release? [ev]
  (and (= :ctrl-alt (first ev)) true))

(defn release-focus! [state]
  (assoc state :input-capture false :focus :shell))
