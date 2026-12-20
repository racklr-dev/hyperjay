(ns hyperjay.wire-frames.uittest
  "Register hyperjay's headless views with ui_test so the generic adapter
  stays app-agnostic. Require this ns (CLI --register) before running a
  manifest that uses :hyperjay/* views."
  (:require [ui_test.adapters.headless :as h]
            [hyperjay.wire-frames.app :as app]))

(defn register! []
  (h/register-view! :hyperjay/bench [app/app])
  (h/register-view! :hyperjay/display [app/app])
  (h/register-state! :hyperjay/display (fn [path] (get-in @app/test-state path)))
  (h/register-state! :hyperjay/bench (fn [path] (get-in @app/test-state path)))
  nil)

(register!)
