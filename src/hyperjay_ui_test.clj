(ns hyperjay-ui-test
  "Registers hyperjay's CUI views + state with the ui_test headless adapter."
  (:require [ui_test.adapters.headless :as h]
            [hyperjay.wire-frames.app :as app]))

(defn- with-shell [body] [app/app-shell body])
(doseq [[k f] [[:hyperjay/app #(with-shell [app/fleet-home])]
               [:hyperjay/fleet #(with-shell [app/fleet-home])]
               [:hyperjay/create-vm #(with-shell [app/create-vm])]
               [:hyperjay/display #(with-shell [app/display-tab])]
               [:hyperjay/console #(with-shell [app/console-tab])]
               [:hyperjay/settings #(with-shell [app/settings])]]]
  (h/register-view! k f))

(defn- hyperjay-state [path]
  (let [n @app/nav w @app/wizard]
    (case (first path)
      :nav (get-in n (rest path))
      :wizard (get-in w (rest path))
      :screen (:screen n)
      :step (:step w)
      :name (:name w)
      :image (:image w)
      :profile (:profile w)
      nil)))
(doseq [k [:hyperjay/app :hyperjay/fleet :hyperjay/create-vm :hyperjay/display]]
  (h/register-state! k hyperjay-state))

(defn reset!
  [] (reset! app/nav {:screen :fleet-home :selected-vm nil :wizard-step 0 :palette-open? false :settings-section :general :toast nil})
     (reset! app/wizard {:name "" :os :linux :mem-mib 2048 :cpus 2 :image "alpine:latest" :storage? true :share? false :step 0}))
