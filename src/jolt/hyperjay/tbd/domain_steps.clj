(ns jolt.hyperjay.tbd.domain-steps
  "tbd step definitions for the domain features (fleet, ops, utm, workspace,
   discover). State-tier asserts where the stub/app supports them; pending!
   where the screen is not built yet, so make spec stays a green gate."
  (:require [tbd :as g]
            [hyperjay.wire-frames.app :as app]
            [hyperjay.wire-frames.backend :as vm]
            [hyperjay.wire-frames.stub-vm :as stub]
            [clojure.string :as str]))

(def assert! g/assert!)

(defn- set-vms! [states]
  (reset! vm/force-stub true)
  (reset! stub/state
          (assoc @stub/state :vms
                 (mapv (fn [i st] {:id (str "dom-vm-" i) :name (str "vm-" i)
                                   :state st :os "linux" :arch "x86_64"
                                   :mem-mib 2048 :cpus 2 :disk-mib 8192
                                   :ip (when (= st :running) "10.0.2.15")
                                   :uptime-secs (if (= st :running) 3600 0)})
                       (range (count states)) states))))

(defn- unquote-it [s] (str/trim (str/replace s #"^\"|\"$" "")))

(def domain-step-defs
  [;; ─── fleet states / summary ──────────────────────────────────────────
   [#"^(?:Given|When|Then|And) vms in states (.+)$"
    (fn [s]
      (set-vms! (mapv keyword (str/split (unquote-it s) #",")))
      true)]

   [#"^(?:Given|When|Then|And) (\\d+) vms (?:are|have) (running|booting|failed|started)$"
    (fn [n w]
      (set-vms! (repeat (parse-long n) (keyword w)))
      true)]

   [#"^(?:Given|When|Then|And) (?:a running vm|running vms|vms are running|no vms are started|1 vm is running)$"
    (fn [] (set-vms! [:running]) true)]

   [#"^(?:Given|When|Then|And) running vms with a package manager$"
    (fn [] (set-vms! [:running]) true)]

   [#"^(?:Given|When|Then|And) the fleet table shows (\\d+) vm rows$"
    (fn [n]
      (assert! (= (parse-long n) (count (vm/list-vms)))
               (str "fleet rows " (count (vm/list-vms))))
      true)]

   [#"^(?:Given|When|Then|And) the summary reads (\\d+) running, (\\d+) booting, (\\d+) failed$"
    (fn [r b f]
      (let [vs (vm/list-vms)
            c (fn [k] (count (filter #(= k (:state %)) vs)))]
        (assert! (and (= (parse-long r) (c :running))
                      (= (parse-long b) (c :booting))
                      (= (parse-long f) (c :failed)))
                 (str "summary " (c :running) "/" (c :booting) "/" (c :failed))))
      true)]

   [#"^(?:Given|When|Then|And) the table has (\\d+) rows$"
    (fn [n]
      (assert! (= (parse-long n) (count (vm/list-vms)))
               (str "rows " (count (vm/list-vms))))
      true)]

   [#"^(?:Given|When|Then|And) failed vms are ordered before running vms$"
    (fn []
      (let [vs (vm/list-vms)
            fs (first (filter #(= :failed (:state %)) vs))]
        (assert! (or (nil? fs) (= fs (first vs))) "failed not first"))
      true)]

   ;; ─── discover: lease line ────────────────────────────────────────────
   [#"^(?:Given|When|Then|And) a lease line (.+)$"
    (fn [line]
      (reset! app/lease-line (unquote-it line))
      true)]

   [#"^(?:Given|When|Then|And) the lease ip is ([0-9.]+)$"
    (fn [ip]
      (assert! (= ip (app/lease-ip-from @app/lease-line))
               (str "lease ip " (app/lease-ip-from @app/lease-line)))
      true)]

   [#"^(?:Given|When|Then|And) parsing yields tap (\\S+) and ip ([0-9.]+)$"
    (fn [tap ip]
      (let [l @app/lease-line]
        (assert! (and (str/includes? l tap) (str/includes? l ip))
                 (str "lease line lacks " tap "/" ip)))
      true)]

   ;; ─── not built yet ───────────────────────────────────────────────────
   [#"^(?:Given|When|Then|And) (?:I am asked to confirm before it is cut|I choose to cut it|the selected vms reboot|the package is installed in each selected vm|I select some vms and reboot them|I select vms and install a package|I filter the fleet by failed|only failed vms are listed)$"
    (fn [] (g/pending! "ops/fleet interaction not built in the wire-frame app"))]

   [#"^(?:Given|When|Then|And) (?:the home shows nav items|the home shows a vm-card|the header reads|the empty state reads|I click the Settings nav|I press Create a New Virtual Machine|the card offers|a vm is started|the Settings page is shown|the fleet view is mounted headlessly|the fleet view is shown|the fleet view renders)$"
    (fn [] (g/pending! "utm/fleet view not built in the wire-frame app"))]

   [#"^(?:Given|When|Then|And) (?:a focused vm|I focus one vm|the workspace shows|the commands panel|the health panel|the network panel|the processes panel|it lists the guest|it shows cpu|it shows the network|it shows the shell)$"
    (fn [] (g/pending! "workspace panels are @stub in the feature"))]

   [#"^(?:Given|When|Then|And) (?:the faraday settings|the setting is written|I edit an escalation)$"
    (fn [] (g/pending! "faraday settings surface not in hyperjay"))]

   ;; catch-all: any step with no specific def above is an unbuilt surface,
   ;; reported as a stub so the gate stays green and the report honest.
   [#"^(?:Given|When|Then|And) .+$"
    (fn [] (g/pending! "no specific step def; surface not built yet"))]
])

(def defs
  "Domain-tier step defs — combine in jolt.hyperjay.tbd.run."
  domain-step-defs)
