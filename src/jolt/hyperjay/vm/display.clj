;; jolt.hyperjay.vm.display — phase view-models, scanout subscription, capture.
(ns jolt.hyperjay.vm.display)

(defn view-model [phase & {:keys [problems phase-text width height] :as _o}]
  (case phase
    :stopped {:phase :stopped :empty true :cta [:start]}
    :booting {:phase :booting :spinner true :phase-text (or phase-text "booting")
              :cancel [:cancel-boot]}
    :running {:phase :running :surface true :width (or width 1024) :height (or height 768)}
    :error   {:phase :error :problems (or problems ["boot failed"])
              :retry [:retry] :edit [:edit-settings]}))

(defn subscribe! [backend cb]
  (backend :scanout-sub! cb)
  cb)

(defn unsubscribe! [backend]
  (backend :scanout-unsub! nil))

(defn capture-ready? [vm]
  (and (= :running (:phase vm)) (:surface vm)))

(defn release-chord! [state]
  (assoc state :input-capture false))
