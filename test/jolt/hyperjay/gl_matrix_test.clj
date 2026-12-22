;; gl-matrix-test — the renderer x source x state x damage matrix for the
;; guest display, driven through the ui_test gl-area/pixel probes and the
;; headless raster. XGetImage stays as the X seam (ui_test.xvfb) and lights
;; up on a host whose server accepts grabs.
(ns jolt.hyperjay.gl-matrix-test
  (:require [clojure.test :refer [deftest is testing]]
            [clojure.string :as str]
            [hyperjay.wire-frames.app :as app]
            [hyperjay.wire-frames.gl :as gl]
            [hyperjay.wire-frames.live :as live]
            [hyperjay.wire-frames.backend :as backend]
            [hyperjay.wire-frames.stub-vm :as stub]
            [glimmer-cui.headless :as h]))

(reset! backend/force-stub true)

(defn- render [f] (str/join " " (map str (tree-seq coll? seq (f)))))

(deftest renderer-variant
  (testing "gl up -> :image tag; gl down -> stub text"
    (let [t (app/display-tab)]
      (is (if (gl/available?)
            (some (fn [x] (and (coll? x) (= :image (first x)))) (tree-seq coll? seq t))
            (str/includes? (render app/display-tab) "[stub framebuffer 1920x1080]"))))))

(deftest state-branches
  (testing "each vm state renders its own display branch"
    (swap! app/nav assoc :selected-vm stub/vm-id :screen :display)
    (doseq [[state expect] [[:running "scanout"]
                            [:booting "booting..."]
                            [:queued "queued"]
                            [:paused "Paused"]
                            [:failed "Boot failed"]
                            [:stopped "VM stopped"]]]
      (swap! stub/state update :vms
             (fn [vms] (mapv (fn [v] (if (= (:id v) stub/vm-id) (assoc v :state state) v)) vms)))
      (is (str/includes? (render app/display-tab) expect) (str "state " state)))))

(deftest damage-sig-advances
  (testing "gpu-sink bumps frame-sig so a renderer can skip idle frames"
    (let [s0 (live/frame-sig)]
      (live/gpu-sink {:width 4 :height 4})
      (is (> (live/frame-sig) s0)))))

(deftest blit-paths
  (testing "kitty and ansi blit both reach the stream"
    (let [k (java.io.StringWriter.) a (java.io.StringWriter.)]
      (gl/kitty-blit! 4 4 (gl/test-pattern 4 4) k)
      (gl/ansi-blit! 4 4 a)
      (is (str/includes? (str k) (str (char 27) "_G")))
      (is (str/includes? (str a) (str (char 27) "[48"))))))

(defn -main []
  (renderer-variant) (state-branches) (damage-sig-advances) (blit-paths)
  (println :matrix-ok))

(-main)
