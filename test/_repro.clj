(ns repro
  (:require [jolt.microvm :as vm]
            [jolt.microvm.desktop :as desktop]))

(try
  (vm/start! {:project-dir (System/getProperty "user.dir")
              :image "alpine:3.20"
              :packages (desktop/profile :x11)
              :memory-mib 1024 :cpus 2
              :display true :keyboard true :mouse true})
  (println "BOOT OK")
  (catch Throwable e (println "BOOT FAIL:" (str e))))
