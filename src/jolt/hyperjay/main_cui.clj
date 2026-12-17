;; jolt.hyperjay.main-cui — the glimmer-cui entry point for the bench. Same
;; bench as the GTK entry, different backend: install the CUI tag shim + surface,
;; then glimmer's run mounts it on CUI's window loop.
;;
;;   jolt run -m jolt.hyperjay.main-cui
(ns jolt.hyperjay.main-cui
  (:require [glimmer.core :as ui]
            [glimmer-cui.core]                  ; installs the CUI backend
            [jolt.hyperjay.ui :as bench]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.cui :as cui]
            [jolt.hyperjay.surface-cui :as scui]
            [jolt.host :as host]))

(defn- start-repl!
  "A tiny TCP repl on `port`: each line is eval'd in this ns and its result
  printed back, so the running bench can be driven and debugged live."
  [port]
  (future
    (with-open [s (java.net.ServerSocket. port)]
      (loop []
        (when-let [conn (.accept s)]
          (with-open [in (java.io.BufferedReader. (java.io.InputStreamReader. (.getInputStream conn)))
                      out (java.io.PrintWriter. (.getOutputStream conn) true)]
            (.println out "hyperjay repl; one form per line")
            (loop []
              (when-let [l (.readLine in)]
                (when (seq l)
                  (try (.println out (pr-str (eval (read-string l))))
                       (catch Throwable t (.println out (str "ERR " t)))))
                (recur))))
          (recur))))))

(defn -main [& _]
  (host/agent-threads-daemon!)
  (start-repl! 7891)
  (cui/install!)   ; register hyperjay's GTK tags on glimmer-cui
  (scui/install!)  ; CUI surface (embedded framebuffer texture)
  (try
    (ui/run bench/bench :title "hyperjay — the loom" :width 1080 :height 680 :theme :dark)
    (finally
      (loom/shutdown!))))
