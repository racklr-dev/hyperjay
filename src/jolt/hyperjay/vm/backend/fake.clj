;; jolt.hyperjay.vm.backend.fake — deterministic in-process backend for UI tests.
(ns jolt.hyperjay.vm.backend.fake
  (:require [jolt.hyperjay.vm.protocol :as p]))

(defn new-fake [& {:keys [fail?]}]
  (atom {:state :stopped :keys [] :pointers [] :frames [] :snapshots [] :fail? fail?}))

(extend-type clojure.lang.Atom
  p/IVmBackend
  (start! [b spec]
    (if (:fail? @b)
      (swap! b assoc :state :error :error "fake boot failure")
      (swap! b assoc :state :booting :spec spec))
    {:ok true :state (:state @b)})
  (stop! [b] (swap! b assoc :state :stopped) {:ok true})
  (pause! [b] (swap! b assoc :state :paused) {:ok true})
  (resume! [b] (swap! b assoc :state :running) {:ok true})
  (scanout! [b ch]
    (swap! b update :frames conj [:frame 0 :pattern])
    (when ch (ch [:frame 0 :pattern]))
    {:ok true})
  (send-key! [b k] (swap! b update :keys conj k) {:ok true})
  (send-pointer! [b pt] (swap! b update :pointers conj pt) {:ok true})
  (snapshot! [b name] (swap! b update :snapshots conj name) {:ok true :id name})
  (state! [b] (:state @b)))

(defn advance! [b] (swap! b assoc :state :running) {:ok true})
