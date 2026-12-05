;; jolt.hyperjay.discover.pure — the pure parsing of the discovery: extract a
;; tap from a runner config, and an IP from a dnsmasq lease line. Kept separate
;; from jolt.hyperjay.discover so writ can check it (the parent does I/O).
(ns jolt.hyperjay.discover.pure
  (:require [clojure.string :as str]))

(defn tap-from-config
  "The tap name (e.g. \"jolt73\") from a runner config JSON, or nil."
  [config]
  (second (re-find #"\"tap\":\"([^\"]+)\"" (or config ""))))

(defn ip-from-lease-line
  "The IP (3rd field) from a dnsmasq lease line, or nil."
  [line]
  (nth (str/split (str/trim line) #" ") 2 nil))
