;; jolt.hyperjay.vm.lifecycle — pure transition table; total over state x event.
(ns jolt.hyperjay.vm.lifecycle)

(def transitions
  {:stopped {:start :booting :stop :stopped :ready :stopped :fail :stopped :cancel :stopped
             :pause :stopped :resume :stopped :reboot :stopped :retry :stopped}
   :booting {:start :booting :stop :stopped :ready :running :fail :error :cancel :stopped
             :pause :booting :resume :booting :reboot :stopped :retry :booting}
   :running {:start :running :stop :stopped :ready :running :fail :running :cancel :running
             :pause :paused :resume :running :reboot :stopped :retry :running}
   :paused  {:start :paused :stop :stopped :ready :paused :fail :paused :cancel :paused
             :pause :paused :resume :running :reboot :stopped :retry :paused}
   :error   {:start :error :stop :stopped :ready :error :fail :error :cancel :error
             :pause :error :resume :error :reboot :stopped :retry :booting}})

(def events [:start :ready :fail :cancel :pause :resume :stop :reboot :retry])

(defn step [s e] (get-in transitions [s e]))

(defn total? [] (every? (fn [s] (every? (fn [e] (get-in transitions [s e])) events)) (keys transitions)))
