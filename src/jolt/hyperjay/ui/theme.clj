;; jolt.hyperjay.ui.theme — dark tokens, spacing and type scales.
(ns jolt.hyperjay.ui.theme)

(def tokens
  {:bg        "#101014"
   :bg-raise  "#1a1a22"
   :bg-sunken "#0a0a0e"
   :fg        "#e6e6ee"
   :fg-muted  "#9a9aa8"
   :accent    "#5aa0ff"
   :accent-fg "#0b1220"
   :ok        "#3fbf6f"
   :warn      "#e0b34d"
   :err       "#e05a5a"
   :radius    6})

(def spacing {:xs 4 :s 8 :m 12 :l 16 :xl 24})

(def type-scale {:body 13 :caption 11 :title 15 :display 20})

(def sidebar-width 240)
