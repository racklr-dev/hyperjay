(require '[glimmer.ratom :as r])
(println (try (require '[hyperjay.wire-frames.screens]) :ok (catch Throwable e (str "ERR: " (.getMessage e)))))