;; surface-cui — the glimmer-cui backend for jolt.hyperjay.surface. The framebuffer
;; is EMBEDDED (CUI has no per-vm windows): :framebuffer returns a :cui/immediate
;; pane that polls the frame file, uploads the RGBA as a cui_texture, draws it,
;; and forwards CUI keyboard/mouse to the guest (absolute mouse + edge-detected
;; keys). Input is gated on cui_wants_keyboard/cui_wants_mouse (CUI's global
;; focus/hover), so typing in the sidebar doesn't leak into the guest.
(ns jolt.hyperjay.surface-cui
  (:require [jolt.cuitty.caps :as caps]
            [jolt.cuitty.surface :as csurf]
            [clojure.string :as str]
            [jolt.hyperjay.surface :as surface]
            [jolt.hyperjay.vm :as loom]
            [jolt.hyperjay.wizard :as wizard]
            [jolt.framebuffer :as fb]
            [jolt.fs :as fs]
            [cui.raw :as raw]
            [jolt.ffi :as ffi]))

;; CUI key code -> Linux evdev keycode (CUI's enum is alphabetical A..Z; Linux
;; keycodes are QWERTY positions).
(def ^:private key-map
  {1 15 2 28 3 1 4 14 5 111 6 57          ; tab enter esc backspace delete space
   7 105 8 106 9 103 10 108               ; left right up down
   11 102 12 107 13 104 14 109            ; home end pgup pgdn
   15 30 16 48 17 46 18 32 19 18 20 33 21 34 22 35 23 23 24 36 25 37 26 38 27 50 28 49 29 24 30 25
   31 16 32 19 33 31 34 20 35 22 36 47 37 17 38 45 39 21 40 44
   41 11 42 2 43 3 44 4 45 5 46 6 47 7 48 8 49 9 50 10
   51 12 52 13 53 51 54 52 55 53
   56 59 57 60 58 61 59 62 60 63 61 64})  ; F1..F6

(def ^:private btn-map {0 0x110 1 0x111 2 0x112})  ; CUI left/right/middle -> BTN_*

;; per-vm input state for edge detection (press vs release, button vs no)
(defonce ^:private input-state (atom {}))

;; Escape (CUI key 3) press-edge: close the wizard modal and clear a pending
;; delete confirm, so ui.md's "Escape closes dialogs" rule holds without a Cancel
;; click. Runs every frame regardless of console focus.
(defonce ^:private esc-down? (atom false))
(defonce ^:private escape-handlers (atom []))
(defn add-escape-handler! [f] (swap! escape-handlers conj f))
(defn- poll-escape! [ui]
  (let [down (raw/cui_key_down ui 3)]
    (when (and down (not @esc-down?))
      (when @wizard/open? (wizard/close-modal!))
      (doseq [h @escape-handlers] (h)))
    (reset! esc-down? down)))

(defn- read-frame [vm-id]
  (when-let [path (get-in @loom/vms [vm-id :display :display-path])]
    (try (fb/frame-file-bytes->frame (fs/read-all-bytes path))
         (catch Exception _ nil))))

(defn- poll-keys! [ui vm-id]
  (let [st (get @input-state vm-id {:down #{}})
        down (into #{} (for [[cui-k linux-k] key-map
                             :when (raw/cui_key_down ui cui-k)]
                         linux-k))]
    (doseq [k down :when (not (contains? (:down st) k))]        ; press edge
      (loom/send-key! vm-id k true))
    (doseq [k (:down st) :when (not (contains? down k))]         ; release edge
      (loom/send-key! vm-id k false))
    (swap! input-state assoc-in [vm-id :down] down)))

(defn- poll-mouse! [ui vm-id]
  (let [st (get @input-state vm-id {:btn #{}})
        pos (raw/cui_mouse_pos ui)]
    (loom/send-mouse-event! vm-id {:type 3 :code 0 :value (int (:x pos))})  ; ABS_X
    (loom/send-mouse-event! vm-id {:type 3 :code 1 :value (int (:y pos))})  ; ABS_Y
    (loom/send-mouse-event! vm-id {:type 0 :code 0 :value 0})               ; SYN
    (let [btns (into #{} (for [[cui-b linux-b] btn-map
                               :when (raw/cui_mouse_down ui cui-b)]
                           linux-b))]
      (doseq [b btns :when (not (contains? (:btn st) b))]
        (loom/send-mouse-event! vm-id {:type 1 :code b :value 1}))
      (doseq [b (:btn st) :when (not (contains? btns b))]
        (loom/send-mouse-event! vm-id {:type 1 :code b :value 0}))
      (swap! input-state assoc-in [vm-id :btn] btns))))

(def ^:private ramp " .:-=+*#%@@")

(defn- frame->ascii [width height bytes]
  "Downsample an RGBA frame to a luminance ramp string so the OS screen is
  visible as text where textures don't composite."
  (let [cols (max 1 (min 56 (int (/ width 12))))
        rows (max 1 (min 24 (int (/ height 24))))
        n-ramp (count ramp)]
    (str/join "\n"
      (for [y (range rows)]
        (apply str
          (for [x (range cols)]
            (let [px (+ (* y 24 4 width) (* x 12 4))
                  r (bit-and (aget bytes px) 0xff)
                  g (bit-and (aget bytes (inc px)) 0xff)
                  b (bit-and (aget bytes (+ px 2)) 0xff)
                  lum (int (+ (* 0.3 r) (* 0.59 g) (* 0.11 b)))
                  idx (min (dec n-ramp) (max 0 (int (/ (* lum n-ramp) 256))))]
              (nth ramp idx))))))))

(defn ascii-for
  "The latest frame of vm-id as a luminance-ramp string, for :label widgets
  that headless captures. nil when no frame yet."
  [vm-id]
  (when-let [{:keys [width height bytes]} (read-frame vm-id)]
    (frame->ascii width height bytes)))

(defn- framebuffer-render [vm-id]
  "The :cui/immediate render fn: draw the latest frame as a texture, then poll
  and forward CUI input to the guest. Re-created per frame — CUI copies on
  create and has no update path."
  (fn [ui]
    ;; Draw the latest frame FIRST so a bad input poll can never blank the screen.
    (when-let [{:keys [width height bytes]} (read-frame vm-id)]
      (if (caps/kitty?)
        (print (csurf/blit! vm-id bytes width height [0 0] 10))
        (raw/cui_label ui (frame->ascii width height bytes)))
      (let [n (alength bytes)
            ptr (ffi/alloc n)]
        (ffi/write-array ptr bytes)
        (let [tex (raw/cui_image_create ui (int width) (int height) ptr)]
          (when-not (ffi/null? tex)
            (raw/cui_image_ex ui tex ffi/null)
            (raw/cui_image_destroy ui tex)))
        (ffi/free ptr)))
    ;; Guest input flows when the detail console is focused (loom/focus) and no
    ;; sidebar editor grabbed the keyboard; a throwing poll must not blank the screen.
    (poll-escape! ui)
    (let [console? (= vm-id @loom/focus)]
      (when (or console? (raw/cui_wants_keyboard ui))
        (try (poll-keys! ui vm-id) (catch Exception _ nil)))
      (when (or console? (raw/cui_wants_mouse ui))
        (try (poll-mouse! ui vm-id) (catch Exception _ nil))))))

(defn install! []
  (surface/install!
    {:window-open?    (fn [_id] false)
     :raise!          (fn [_id] nil)
     :ensure-syncing! (fn [] nil)
     :close-all!      (fn [] nil)
     :copy!           (fn [_s] nil)
     :silence!        (fn [] nil)
     :modal-open!     (fn [_opts] nil)
     :modal-close!    (fn [_h] nil)
     :mount-fb!       (fn [_vm-id] nil)
     :close-fb!       (fn [_vm-id] nil)
     :send-input!     (fn [_vm-id _ev] nil)
     :framebuffer     (fn [vm-id _entry]
                        [:cui/immediate {:render (framebuffer-render vm-id)}])}))