;; jolt.hyperjay.ui.palette — Ctrl+K command palette.
(ns jolt.hyperjay.ui.palette)
(def commands [:new-vm :start :stop :snapshot :fullscreen])
(defn render [] [:command-palette {:commands commands :hotkey "ctrl-k"}])
