(require '[glimmer.ratom :as r])
(println (try (do (require '[hyperjay.wire-frames.screens]) :ok) (catch Throwable e (str "ERR: " (.getMessage e)))))
(println (try (do (in-ns 'hyperjay.wire-frames.screens) :ns-ok) (catch Throwable e (str "NS-ERR: " (.getMessage e)))))