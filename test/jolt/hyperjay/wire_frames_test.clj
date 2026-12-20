;; hyperjay.wire-frames-test — the BDD examples named by spec/wire-frames.feature
;; (@covered-by-test). Each var asserts one screen's rendered surface or the
;; stub-VM data contract, so a regression in either fails the tag's example.
(ns jolt.hyperjay.wire-frames-test
  (:require [clojure.test :refer [deftest is]]
            [clojure.string :as str]
            [hyperjay.wire-frames.app :as app]
            [hyperjay.wire-frames.backend :as backend]
            [hyperjay.wire-frames.stub-vm :as vm]))

(reset! backend/force-stub true)  ; tests render the stub backend, not the live guest

(defn- strs [x] (cond (string? x) [x] (coll? x) (mapcat strs x) :else []))
(defn- rendered [f] (str/join " " (strs (f))))

(deftest app-shell-title
  (let [s (str/join " " (strs (app/app-shell [:text {:text "shell-body"}])))]
    (is (str/includes? s "shell-body"))))

(deftest fleet-home-rows
  (is (= 3 (count (vm/list-vms))))
  (let [r (rendered app/fleet-home)]
    (is (str/includes? r "alpine-dev"))
    (is (str/includes? r "10.0.2.15"))))

(deftest create-vm-validation
  (is (str/includes? (rendered app/create-vm) "Name is required")))

(deftest toolbar-actions
  (let [r (rendered app/vm-toolbar)]
    (is (every? #(str/includes? r %) ["Start" "Stop" "Delete" "Restart" "Duplicate" "Rename"]))))

(deftest display-scanout
  (let [t (app/display-tab)
        r (rendered app/display-tab)]
    (is (str/includes? r "Display — alpine-dev"))
    (is (or (str/includes? r "[stub framebuffer 1920x1080]")
            (some (fn [x] (and (coll? x) (= :image (first x))))
                  (tree-seq coll? seq t))))))

(deftest console-stub
  (is (str/includes? (rendered app/console-tab) "[stub console]")))

(deftest inspector-edn
  (let [r (rendered app/inspector-tab)]
    (is (str/includes? r "os linux  arch x86_64"))
    (is (str/includes? r ":id \"stub-vm-01\""))))

(deftest snapshots-delete-confirm
  (let [r (rendered app/snapshots-tab)]
    (is (str/includes? r "before-upgrade"))
    (is (str/includes? r "Delete snapshot?"))))

(deftest devices-attached
  (let [r (rendered app/devices-tab)]
    (is (str/includes? r "virtio-nic"))
    (is (str/includes? r "virtio-gpu"))))

(deftest logs-tail
  (let [r (rendered app/logs-tab)]
    (is (str/includes? r "modeset ok 1920x1080"))
    (is (str/includes? r "Follow"))))

(deftest palette-commands
  (let [r (rendered app/command-palette)]
    (is (str/includes? r "Go: Fleet"))
    (is (str/includes? r "Toggle theme"))))

(deftest settings-toggles
  (let [r (rendered app/settings)]
    (is (str/includes? r "kitty blit"))
    (is (str/includes? r "Refresh (ms)"))))

(deftest feedback-patterns
  (let [r (rendered app/feedback-patterns)]
    (is (str/includes? r "Disk nearly full"))
    (is (str/includes? r "modeset failed"))))

(deftest nav-roundtrip
  (app/go! :settings)
  (is (= :settings (:screen @app/nav)))
  (app/go! :fleet-home)
  (is (= :fleet-home (:screen @app/nav))))

(defn- walk-hiccup [x]
  (when (seq? x) (mapcat walk-hiccup x))
  (when (vector? x) (cons x (mapcat walk-hiccup (rest x)))))

;; @covered-by-test a11y-interactive-names
(deftest ^{:covered-by-test true} a11y-interactive-names
  (doseq [tree [(app/fleet-home) (app/display-tab)]]
    (doseq [n (walk-hiccup tree)]
      (when (and (vector? n) (#{:button :switch :icon-button :number :slider} (first n)))
        (is (not (clojure.string/blank? (:label (second n))))
            (str "interactive widget needs a label: " (first n)))))))
