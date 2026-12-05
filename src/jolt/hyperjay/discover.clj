;; jolt.hyperjay.discover — find the running jolt-microvm VMs on this host
;; (the runners faraday or anyone else spawned) and shape them as warp entries,
;; so the fleet view shows them alongside hyperjay's own woven warps.
(ns jolt.hyperjay.discover
  (:require [clojure.string :as str]
            [clojure.java.io :as io]
            [jolt.hyperjay.discover.pure :as pure]))

(def ^:private cache-dir "/home/jm/.cache/jolt-microvm")

(defn- sh-str [& cmd]
  (let [p (.start (java.lang.ProcessBuilder. (into-array String cmd)))]
    (try
      (let [out (slurp (.getInputStream p))]
        (.waitFor p)
        out)
      (finally
        (try (.close (.getInputStream p)) (catch Throwable _))
        (try (.close (.getErrorStream p)) (catch Throwable _))
        (try (.close (.getOutputStream p)) (catch Throwable _))
        (.destroy p)))))

;; re-export the pure parsing (writ checks it in its own namespace)
(def tap-from-config pure/tap-from-config)
(def ip-from-lease-line pure/ip-from-lease-line)

(defn- ip [tap]
  ;; tap "jolt73" -> the VM's IP from dnsmasq-73.leases
  (when-let [n (second (re-find #"jolt(\d+)" tap))]
    (let [lease (str cache-dir "/dnsmasq-" n ".leases")]
      (when (.isFile (io/file lease))
        (ip-from-lease-line (first (str/split-lines (slurp lease))))))))

(defn discover
  "A warp map (id -> entry) of the running jolt.microvm runners on this host."
  []
  (let [ps (sh-str "ps" "-eo" "args=")]
    (into {}
      (keep (fn [line]
              (when (str/includes? line "jolt.microvm.runner")
                (let [config (second (re-find #"jolt\.microvm\.runner (\{.*)$" line))
                      tap (tap-from-config config)]
                  (when tap
                    [(keyword tap) {:state :running :name tap :card nil :ip (ip tap)}])))))
      (str/split-lines ps))))
