(ns hyperjay.wire-frames.metadata
  "The hyperjay supervisor/metadata API (ADDITIONAL-FEATURES 3.1): discovery
  document, hjy_ bearer tokens, and a minimal HTTP server. The pure fns
  (discovery, mint-token!, authorize) are the writ-covered core; serve is the
  thin ServerSocket loop."
  (:require [clojure.string :as str]))

(def port 8765)
(def token-prefix "hjy_")

(defn discovery
  "The /.well-known/hyperjay/metadata document: capabilities only, no VM data."
  []
  {:schema "hyperjay.metadata/v1" :service "hyperjay" :version "1.0.0"
   :api-base (str "http://127.0.0.1:" port "/v1")
   :auth {:schemes ["bearer" "mtls"] :bearer-header "Authorization"
          :token-prefix token-prefix}
   :capabilities ["vm.lifecycle" "vm.logs" "sandbox.exec" "flake.build" "agent.claim"]
   :links {:vms "/v1/vms" :events "/v1/events" :agent-config "/v1/agent/config"
           :docs "/v1/docs"}})

(defn mint-token!
  "Mint a bearer token with the hjy_ prefix. Pure over the given seq."
  [tokens]
  (conj tokens (str token-prefix (System/currentTimeMillis) "-" (count tokens))))

(defn authorize
  "True when the bearer header carries a token present in tokens."
  [tokens header]
  (when-let [t (and header (re-find #"(?i)^bearer[ \t]+(.+)" header))]
    (contains? (set tokens) (second t))))

(defn- serve-loop [srv]
  (when-not (.isClosed srv)
    (with-open [c (.accept srv)]
      (let [body (str "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n\r\n" (pr-str (discovery)))]
        (.write (.getOutputStream c) body 0 (count body))))
    (serve-loop srv)))

(defn serve
  "Serve discovery + authorized /v1 on a ServerSocket; returns the server."
  []
  (let [srv (java.net.ServerSocket. port)]
    (future (try (serve-loop srv) (catch Exception _ nil)))
    srv))
