;; jolt.hyperjay.vm.backend.jolt — adapter onto jolt-microvm; spawn is pluggable
;; so tests record process calls instead of booting a guest.
(ns jolt.hyperjay.vm.backend.jolt
  (:require [jolt.hyperjay.vm.protocol :as p]))

(def ^:dynamic *spawn* (fn [spec] {:proc :real :spec spec}))
(def ^:dynamic *kill* (fn [proc] {:killed proc}))

(defn spec->args [spec]
  {:image (:image spec) :cpus (:cpus spec) :memory-mib (:memory-mib spec)
   :display (:display spec) :rootfs (:rootfs spec)})

(defn parse-boot-log [txt]
  (->> (clojure.string/split-lines txt)
       (keep (fn [l]
               (cond
                 (clojure.string/includes? l "allocating") :allocating
                 (clojure.string/includes? l "xorg") :xorg
                 (clojure.string/includes? l "scanout") :scanout
                 (clojure.string/includes? l "ready") :ready
                 :else nil)))
       vec))

(defn crash-excerpt [log]
  (->> (clojure.string/split-lines log) (take-last 5) (clojure.string/join "\n")))

(defn start [spec]
  (if (empty? (:image spec))
    {:ok false :error "missing image"}
    (let [proc (*spawn* spec)]
      {:ok true :proc proc})))

(defn stop [proc] (*kill* proc))

(defn forward-key [proc k] {:ok true :proc proc :key k})
(defn forward-pointer [proc pt] {:ok true :proc proc :pointer pt})
(defn forward-frame [ch frame] (when ch (ch frame)) {:ok true})
