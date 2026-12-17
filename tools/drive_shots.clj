;; drive_shots — drive the hyperjay CUI bench headless, screenshot every action.
;; bench is re-mounted each shot so reactive atoms are re-read (hiccup freezes at mount).
(ns drive-shots
  (:require [glimmer-cui.headless :as h]
            [jolt.hyperjay.cui :as cui]
            [jolt.hyperjay.surface-cui :as sc]
            [jolt.hyperjay.ui :as bench]
            [jolt.hyperjay.pages :as pages]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.wizard :as wizard]
            [jolt.hyperjay.detail :as detail]
            [glimmer.core :as g]
            [clojure.java.io :as io]))
(def out-dir "/tmp/shots")
(def s (h/open {:width 1080 :height 680}))
(defn shot! [name] (.mkdirs (io/file out-dir)) (when-let [m @(:mounted s)] (g/unmount! m (:root s) :cui/root)) (h/mount! s (bench/bench)) (h/frame! s) (h/screenshot! s (str out-dir "/" name ".png")) (prn :shot name))
(cui/install!) (sc/install!)
(reset! loom/vms {:vm-alpine {:id :vm-alpine :card-id :c1 :name "alpine" :state :running
                               :recipe {:image "docker.io/library/alpine:3.20"}
                               :card {:opts {:cpus 2 :memory-mib 2048}} :display :fb0 :error nil :task nil}})
(shot! "01-home-empty")
(reset! wizard/open? true) (shot! "02-new-vm-wizard") (reset! wizard/open? false)
(when-let [id (first (keys @loom/vms))]
  (reset! loom/focus id) (shot! "03-detail")
  (reset! detail/display-mode :terminal) (shot! "04-terminal-mode")
  (reset! detail/display-mode :headless) (shot! "05-headless-mode")
  (reset! detail/display-mode :gui)
  (reset! detail/inspector-tab :recipe) (shot! "06-inspector-recipe")
  (reset! detail/inspector-tab :diagnostics) (shot! "07-inspector-diagnostics")
  (reset! detail/inspector-tab :overview)
  (reset! detail/show-snapshots true) (shot! "08-snapshots") (reset! detail/show-snapshots false)
  (reset! detail/confirm-delete id) (shot! "09-confirm-delete") (reset! detail/confirm-delete nil)
  (reset! loom/focus nil))
(reset! pages/current-page :settings) (shot! "10-settings")
(reset! pages/current-page :usb) (shot! "11-usb")
(reset! pages/current-page :home)
(prn :done)
