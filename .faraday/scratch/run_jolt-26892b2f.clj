(require '[glimmer.ratom :as r])
(println (try (do (require '[hyperjay.wire-frames.screens]) :ok) (catch Throwable e (str "ERR: " (.getMessage e)))))
(println (try (do (require '[hyperjay.wire-frames.stub-vm]) :stub-ok) (catch Throwable e (str "STUB-ERR: " (.getMessage e)))))