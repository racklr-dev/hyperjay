(ns drive-xfce
  "Boot the XFCE4 card and drive it with xdotool as a user would: open a
  terminal, type, close it. Run under xvfb-run so DISPLAY exists."
  (:require [jolt.hyperjay.vm :as v]
            [jolt.hyperjay.cards :as c]
            [clojure.java.shell :as sh]))

(defn -main [& [cmd]]
  (let [id (v/start! :xfce)]
    (prn :vm id)
    ;; wait for ssh + the xfce session to be up
    (Thread/sleep 20000)
    (doseq [k ["ctrl+alt+t"]]
      (sh/sh "xdotool" "key" k))
    (Thread/sleep 3000)
    (sh/sh "xdotool" "type" "--delay" "80" "echo hello-from-vm")
    (Thread/sleep 1500)
    (sh/sh "xdotool" "key" "Return")
    (Thread/sleep 1500)
    (prn :window (-> (sh/sh "xdotool" "getactivewindow" "getwindowname") :out))
    (sh/sh "xdotool" "key" "alt+F4")
    (prn :done)))
