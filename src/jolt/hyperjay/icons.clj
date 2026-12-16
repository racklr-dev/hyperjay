;; jolt.hyperjay.icons — the OS icon pack. The CUI font is ASCII-only, so each
;; OS gets a coloured tile + letter; cui_image can swap in real icons later.
(ns jolt.hyperjay.icons)

(def os-tile
  {:windows "#0078d4" :linux "#33cc44" :macos "#555555" :other "#6366f1"})

(defn tile [os] (get os-tile os "#6366f1"))
