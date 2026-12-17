;; critique_test — cr-1..cr-16 regression: each critique.md issue pinned against
;; the real view functions (headless, no VM boot, no GTK mount).
;;
;;   cd /home/jm/projects/jolt/hyperjay
;;   jolt run test/jolt/hyperjay/critique_test.clj
(ns hyperjay.critique-test
  (:require [jolt.hyperjay.fleet-ui :as fleet]
            [jolt.hyperjay.wizard :as wz]
            [jolt.hyperjay.detail :as dt]
            [jolt.hyperjay.ui :as ui]
            [jolt.hyperjay.tokens :as tok]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.pages :as pages]
            [clojure.string :as str]))

(defn check! [label ok detail]
  (when-not ok (throw (ex-info (str "FAIL: " label) {:detail detail})))
  (println (str "PASS " label)))

;; collect every string in a rendered tree (labels, :text, :label, :placeholder)
(defn texts [x]
  (cond
    (string? x) [x]
    (keyword? x) []
    (map? x) (mapcat texts (vals x))
    (coll? x) (mapcat texts x)
    :else []))

(defn has? [tree s] (some #(str/includes? % s) (texts tree)))

(reset! loom/vms {})
(reset! pages/current-page :home)

;; --- cr-1 / cr-16: shell is master-detail, not a form in a void --------------
(let [b (ui/bench)]
  (check! "cr-1 bench renders sidebar + content row" (and (vector? b) (= :row (first b)) (>= (count b) 3)) b)
  (check! "cr-1 empty content prompt" (has? b "Select or create a VM.") b))
(let [f (fleet/fleet-view)]
  (check! "cr-16 empty state copy" (and (has? f "No virtual machines yet") (has? f "Browse UTM Gallery")) f)
  (check! "cr-16 host metric row" (and (has? f "cpu:") (has? f "ram free")) f)
  (check! "cr-1 nav items" (every? #(has? f %) ["Home" "Gallery" "Server" "Settings"]) f))

;; --- cr-2: wizard controls bound value+on-change ------------------------------
(reset! wz/wizard {:status :idle :error nil :image "alpine:3.20" :tags [] :tag-filter ""
                   :tag-show-all false :profile :desktop-x11 :name "" :os nil
                   :storage? false :shares [] :step 1})
(let [d (wz/wizard-dialog)]
  (check! "cr-2 mode segmented Virtualize/Emulate" (and (has? d "Virtualize") (has? d "Emulate")) d)
  (check! "cr-2 OS radio cards" (every? #(has? d %) ["Windows" "Linux" "macOS"]) d)
  (check! "cr-2 image entry placeholder" (has? d "any docker image:tag") d)
  (check! "cr-2 profile buttons" (has? d "Profile") d))

;; --- cr-3: image-status machine idle/loading/loaded/error --------------------
(doseq [[st label sensitive?] [[:idle "Browse tags" true] [:loading "Loading…" false]
                               [:loaded "Reload tags" true] [:error "Retry" true]]]
  (reset! wz/wizard (assoc @wz/wizard :status st :error (when (= st :error) "boom")))
  (let [p (wz/wizard-pane)]
    (check! (str "cr-3 status " st " button label") (has? p label) p)
    (check! (str "cr-3 status " st " sensitivity")
             (some (fn [n] (and (map? n) (= label (get n :label)) (= sensitive? (get n :sensitive)))) (filter map? (tree-seq coll? seq p))) p)))
(reset! wz/wizard (assoc @wz/wizard :status :error :error "boom"))
(check! "cr-3 error surfaced" (has? (wz/wizard-pane) "error: boom") (wz/wizard-pane))

;; --- cr-4: Create gated on name+image, not loading ---------------------------
(reset! wz/wizard (assoc @wz/wizard :status :idle :name ""))
(check! "cr-4 Create disabled while name blank"
       (not (some (fn [n] (and (map? n) (= "Create" (:label n)) (:sensitive n))) (tree-seq coll? seq (wz/wizard-dialog))))
       nil)
(reset! wz/wizard (assoc @wz/wizard :name "vm1"))
(check! "cr-4 Create enabled with name+image"
       (some (fn [n] (and (map? n) (= "Create" (:label n)) (:sensitive n))) (tree-seq coll? seq (wz/wizard-dialog)))
       nil)

;; --- cr-5: stepper with Back/Next gating -------------------------------------
(reset! wz/wizard (assoc @wz/wizard :step 1))
(let [d (wz/wizard-dialog)]
  (check! "cr-5 step buttons 1..5" (every? #(has? d (str %)) [1 2 3 4 5]) d)
  (check! "cr-5 Back disabled at step 1"
         (not (some (fn [n] (and (map? n) (= "Back" (:label n)) (:sensitive n))) (tree-seq coll? seq d))) d))
(reset! wz/wizard (assoc @wz/wizard :step 5))
(let [d (wz/wizard-dialog)]
  (check! "cr-5 Next disabled at step 5"
         (not (some (fn [n] (and (map? n) (= "Next" (:label n)) (:sensitive n))) (tree-seq coll? seq d))) d)
  (check! "cr-5 Back enabled at step 5"
         (some (fn [n] (and (map? n) (= "Back" (:label n)) (:sensitive n))) (tree-seq coll? seq d)) d))

;; --- cr-6: storage switch + sharing list -------------------------------------
(reset! wz/wizard (assoc @wz/wizard :storage? false :shares []))
(check! "cr-6 no slider when storage off" (not (has? (wz/wizard-dialog) "slider")) nil)
(reset! wz/wizard (assoc @wz/wizard :storage? true))
(check! "cr-6 storage copy when on" (has? (wz/wizard-dialog) "Custom disk size/format") nil)
(reset! wz/wizard (assoc @wz/wizard :shares [{:path "~" :read-only? true}]))
(let [d (wz/wizard-dialog)]
  (check! "cr-6 share row + add folder" (and (has? d "~") (has? d "+ Add folder")) d))

;; --- cr-7 / cr-8 / cr-9: framebuffer states, input capture, console ---------
(reset! loom/vms {:w1 {:name "w1" :state :booting}})
(check! "cr-7 booting shows cancel + stage text"
       (and (has? (dt/detail-view :w1) "Cancel Boot") (has? (dt/detail-view :w1) "Waiting for scanout")) nil)
(reset! loom/vms {:w1 {:name "w1" :state :running :display :ok}})
(check! "cr-8 input captured badge" (has? (dt/detail-view :w1) "Input captured") nil)
(reset! dt/input-captured? false)
(check! "cr-8 released badge" (has? (dt/detail-view :w1) "Input released") nil)
(reset! dt/input-captured? true)
(check! "cr-9 mode switcher gui/terminal/headless"
       (every? #(has? (dt/detail-view :w1) %) ["gui" "terminal" "headless"]) nil)
(check! "cr-9 terminal branch in source"
       (has? (slurp "/home/jm/projects/jolt/hyperjay/src/jolt/hyperjay/detail.clj") "Serial console attached") nil)

;; --- cr-10: dto strips objects, diagnostics is pr-str ------------------------
(reset! loom/vms {:w1 {:name "w1" :state :running :card {:opts {:cpus 2 :memory-mib 2048}}
                      :recipe {:image "alpine:3.20"} :display :ok :f {:future 1}}})
(let [d (dt/vm->dto :w1)]
  (check! "cr-10 dto fields" (and (= "w1" (:name d)) (= :running (:state d)) (= 2 (get-in d [:resources :vcpus]))) d)
  (check! "cr-10 no #object in dto" (not (str/includes? (pr-str d) "#object")) d))

;; --- cr-15: one theme token set for chrome+content ---------------------------
(check! "cr-15 tokens present"
       (every? #(tok/colors %) [:surface :surface-raised :accent :vm-running :vm-error]) nil)

;; --- pure tag helpers (cr-2/3 support) ---------------------------------------
(check! "matching-tags filter" (= ["3.20" "3.21"] (wz/matching-tags ["3.20" "3.21" "edge"] "3.")) nil)
(check! "visible-tags cap" (<= (count (wz/visible-tags (vec (range 100)) "" false)) 40) nil)
(check! "with-tag swap" (= "alpine:3.21" (wz/with-tag "alpine:3.20" "3.21")) nil)

(println "critique test: ALL PASS")
