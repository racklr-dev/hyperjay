;; The display canvas — the guest framebuffer drawn natively in a top-level
;; window, one per warp thread (see display-window.clj for the window lifecycle).
;;
;; A desktop thread's :display holds {:ip :display-path :width :height}. The
;; runner rewrites the P6 PPM at :display-path on every presented frame (atomic
;; tmp+rename), and this namespace turns it into a GL texture inside one
;; GtkGLArea. No VNC server, no gvncviewer, no RFB decode.
;;
;; The GL plumbing is deliberately tiny: one textured quad + one sampler. Each
;; GL area owns a GL state keyed by its widget pointer; realize! builds the
;; program/VAO/VBO/texture, tick! re-reads the PPM when the file changes,
;; render! uploads it and draws. GTK guarantees the GL context is current in
;; GtkGLArea's realize and render signals, so GL calls belong only there.
;;
;; Every handler here is parameterized by warp-id (the loom thread it serves),
;; captured in the closures display-window builds, so a canvas reads exactly its
;; own thread's frame and routes input to it — independent of the bench's
;; loom/focus selection.
(ns jolt.hyperjay.display
  (:require [jolt.framebuffer :as fb]
            [jolt.fs :as fs]
            [jolt.hyperjay.vm :as loom]
            [glimmer-gl.gtk :as gtk]
            [glimmer-gl.gl :as gl]
            [glimmer-gtk.ffi :as g]
            [glimmer-gtk.widget :as w]
            [jolt.ffi :as ffi]
            [clojure.string :as str]))

;; --- GTK4 focus bindings (not shipped by glimmer-gtk) -----------------------
;; GtkGLArea defaults to can-focus=FALSE, so the display window could never take
;; keyboard focus and the toplevel's key controller never fired. set-focusable
;; makes the area able to hold focus; set-focus-on-click moves focus into it on
;; a click (so keys reach the window); grab-focus does it eagerly (returns FALSE
;; until the widget is mapped, which is harmless — focus-on-click covers that).
(ffi/defcfn gtk-widget-set-focusable      "gtk_widget_set_focusable"      [:pointer :int] :void)
(ffi/defcfn gtk-widget-set-focus-on-click "gtk_widget_set_focus_on_click" [:pointer :int] :void)
(ffi/defcfn gtk-widget-grab-focus         "gtk_widget_grab_focus"         [:pointer] :int)
(ffi/defcfn gtk-gesture-single-get-current-button "gtk_gesture_single_get_current_button" [:pointer] :uint)
(ffi/defcfn gtk-gesture-single-set-button "gtk_gesture_single_set_button" [:pointer :uint] :void)
(ffi/defcfn gl-tex-sub-image-2d "glTexSubImage2D" [:uint :int :int :int :int :int :uint :uint :pointer] :void)
(def ^:private GL-BGRA 0x80E1)

;; The host GL context may be desktop GL or GLES (GtkGLArea on this Xorg/NVIDIA
;; box gives OpenGL ES 3.2). Detect it and pick the matching GLSL: 330 core for
;; desktop, 300 es for GLES (the fragment stage must declare its precisions).
(def ^:private vs-core
  "#version 330 core
in vec2 a_pos;
in vec2 a_uv;
out vec2 v_uv;
void main(){ v_uv = a_uv; gl_Position = vec4(a_pos, 0.0, 1.0); }")

(def ^:private fs-core
  "#version 330 core
in vec2 v_uv;
out vec4 frag;
uniform sampler2D u_tex;
void main(){ frag = texture(u_tex, v_uv); }")

(def ^:private vs-es
  "#version 300 es
in vec2 a_pos;
in vec2 a_uv;
out vec2 v_uv;
void main(){ v_uv = a_uv; gl_Position = vec4(a_pos, 0.0, 1.0); }")

(def ^:private fs-es
  "#version 300 es
precision highp float;
precision highp sampler2D;
in vec2 v_uv;
out vec4 frag;
uniform sampler2D u_tex;
void main(){ frag = texture(u_tex, v_uv); }")

(defn- glsl
  "The (vs, fs) source pair for the current GL profile."
  []
  (let [v (gl/gl-get-string* gl/GL-VERSION)]
    (if (and v (str/includes? v "ES"))
      [vs-es fs-es]
      [vs-core fs-core])))

;; One quad as a triangle strip: 4 vertices x (x y u v). glTexImage2D places data
;; row 0 at texture v=0 (OpenGL's origin is bottom-left), so to draw the PPM's
;; top row (data row 0) at the top of the screen (clip y=+1) the top vertices
;; sample v=0 and the bottom vertices v=1.
(def ^:private quad-floats
  [-1.0  1.0  0.0 0.0
    1.0  1.0  1.0 0.0
   -1.0 -1.0  0.0 1.0
    1.0 -1.0  1.0 1.0])

(defonce ^:private states
  "area pointer -> {:prog :vao :vbo :tex
                    :frame (atom rgba-frame-or-nil)
                    :gen (atom N) :drawn (atom N) :sig (atom file-sig-or-nil)}.

  :sig is [mtime-ms size] of the last PPM read; tick! re-reads only when it
  changes. :gen bumps each newly decoded frame; render! uploads when :gen and
  :drawn differ. Entries are keyed by widget pointer and stay after unmount — a
  few-KB leak per woven display thread, fine for the bench."
  (atom {}))

(defn- frame-signature [path]
  (try
    (when (fs/exists? path)
      [(fs/file-time->millis (fs/last-modified-time path)) (fs/size path)])
    (catch Exception _ nil)))

(defn- read-frame [path]
  (try
    (fb/frame-file-bytes->frame (fs/read-all-bytes path))
    (catch Exception _ nil)))

(defn- upload! [st {:keys [width height fmt bytes] {:keys [x y w h]} :damage}]
  (gl/gl-bind-texture gl/GL-TEXTURE-2D (:tex st))
  (let [gfmt gl/GL-RGBA
        full? (or (not @(:tex-inited st)) (not (pos? w)))]
    (if full?
      (let [n (alength bytes)
            ptr (ffi/alloc n)]
        (ffi/write-array ptr bytes)
        (gl/gl-tex-image-2d gl/GL-TEXTURE-2D 0 gl/GL-RGBA width height 0
                            gfmt gl/GL-UNSIGNED-BYTE ptr)
        (ffi/free ptr)
        (reset! (:tex-inited st) true))
      ;; damage tracking: upload only the changed rect (row-copy into a sub-buffer)
      (let [stride (* 4 width)
            sub (byte-array (* 4 w h))]
        (dotimes [row h]
          (System/arraycopy bytes (+ (* 4 x) (* (+ y row) stride))
                            sub (* 4 row w) (* 4 w)))
        (let [ptr (ffi/alloc (alength sub))]
          (ffi/write-array ptr sub)
          (gl-tex-sub-image-2d gl/GL-TEXTURE-2D 0 x y w h gfmt gl/GL-UNSIGNED-BYTE ptr)
          (ffi/free ptr))))))

(defn realize!
  "Build the display's GL objects. Context is current (GtkGLArea realize)."
  [area]
  (gtk/make-current area)
  (let [[vs fs] (glsl)
        prog (gl/make-program vs fs)]
    (when-not prog
      (throw (ex-info "display: shader link failed" {})))
    (let [vao   (gl/gen-one gl/gl-gen-vertex-arrays)
          vbo   (gl/gen-one gl/gl-gen-buffers)
          tex   (gl/gen-one gl/gl-gen-textures)
          a-pos (gl/gl-get-attrib-location prog "a_pos")
          a-uv  (gl/gl-get-attrib-location prog "a_uv")
          stride (* 4 (ffi/sizeof :float))]
      (gl/gl-bind-vertex-array vao)
      (gl/gl-bind-buffer gl/GL-ARRAY-BUFFER vbo)
      (let [ptr (gl/write-floats quad-floats)]
        (gl/gl-buffer-data gl/GL-ARRAY-BUFFER (* 16 (ffi/sizeof :float)) ptr gl/GL-STATIC-DRAW)
        (ffi/free ptr))
      (gl/gl-enable-vertex-attrib-array a-pos)
      (gl/gl-vertex-attrib-pointer a-pos 2 gl/GL-FLOAT gl/GL-FALSE stride 0)
      (gl/gl-enable-vertex-attrib-array a-uv)
      (gl/gl-vertex-attrib-pointer a-uv 2 gl/GL-FLOAT gl/GL-FALSE stride (* 2 (ffi/sizeof :float)))
      (gl/gl-bind-texture gl/GL-TEXTURE-2D tex)
      (gl/gl-tex-parameter-i gl/GL-TEXTURE-2D gl/GL-TEXTURE-MIN-FILTER gl/GL-LINEAR)
      (gl/gl-tex-parameter-i gl/GL-TEXTURE-2D gl/GL-TEXTURE-MAG-FILTER gl/GL-LINEAR)
      (gl/gl-tex-parameter-i gl/GL-TEXTURE-2D gl/GL-TEXTURE-WRAP-S gl/GL-CLAMP-TO-EDGE)
      (gl/gl-tex-parameter-i gl/GL-TEXTURE-2D gl/GL-TEXTURE-WRAP-T gl/GL-CLAMP-TO-EDGE)
      (gl/gl-use-program prog)
      (gl/gl-uniform-1i (gl/gl-get-uniform-location prog "u_tex") 0)
      (gl/gl-bind-vertex-array 0)
      (swap! states assoc area {:prog prog :vao vao :vbo vbo :tex tex
                                :frame (atom nil)
                                :gen (atom 0)
                                :drawn (atom 0)
                                :sig (atom nil)
                                :tex-inited (atom false)}))))

(defn realized-count
  "Number of GL canvases that have realized (built their GL objects). A test
  hook: realize! is what builds the program/VAO/VBO/texture under a live GL
  context, so a display window that realizes pushes this to 1."
  []
  (count @states))

(defn ensure-keyboard!
  "Attach a GTK4 EventControllerKey to THIS area's toplevel root window and
  forward key press/release to warp-id. The GL area is made focusable and
  focus-on-click, so a click into the display window moves keyboard focus there;
  without that the window never holds focus (GtkGLArea defaults to
  can-focus=FALSE) and the root's key controller never fires. Linux keycode =
  GTK hardware keycode - 8 (X keycodes sit eight above the evdev keycodes). One
  controller per display window; GTK realizes each area once, so this attaches
  exactly once per window."
  [area warp-id]
  (let [root (gtk/gtk-widget-get-root area)]
    (when-not (ffi/null? root)
      ;; Make the GL area able to hold keyboard focus, and move focus into it on
      ;; click, so the display window receives key events (see docstring).
      (gtk-widget-set-focusable area 1)
      (gtk-widget-set-focus-on-click area 1)
      (gtk-widget-grab-focus area)
      (let [ctl (gtk/gtk-event-controller-key-new)
            kp (ffi/foreign-callable
                 (fn [_ _keyval kc _state _]
                   (let [code (- (long kc) 8)]
                     (when (pos? code) (loom/send-key! warp-id code true)))
                   0)
                 [:pointer :uint :uint :uint :pointer] :int :collect-safe)
            kr (ffi/foreign-callable
                 (fn [_ _keyval kc _state _]
                   (let [code (- (long kc) 8)]
                     (when (pos? code) (loom/send-key! warp-id code false))))
                 [:pointer :uint :uint :uint :pointer] :void :collect-safe)]
        (gtk/gtk-widget-add-controller root ctl)
        (w/retain-callable! kp)
        (w/retain-callable! kr)
        (g/g-signal-connect-data ctl "key-pressed" kp ffi/null ffi/null g/CONNECT-DEFAULT)
        (g/g-signal-connect-data ctl "key-released" kr ffi/null ffi/null g/CONNECT-DEFAULT)))))

(declare button!)

(defn ensure-mouse!
  "Attach three GestureClicks to the GL area — one per button — each pinned to
  its own button with gtk_gesture_single_set_button, and forward press/release
  to warp-id. Per-button gestures are used because gtk_gesture_single_get_
  current_button returned the primary button for secondary clicks, so a single
  gesture hardcoded the wrong button. GTK realizes each area once, so this
  attaches once."
  [area warp-id]
  (doseq [[btn code] [[1 0x110] [2 0x112] [3 0x111]]]  ; GTK left/middle/right -> BTN_*
    (let [g (gtk/gtk-gesture-click-new)]
      (gtk-gesture-single-set-button g btn)
      (gtk/gtk-widget-add-controller area g)
      (let [pressed (ffi/foreign-callable
                      (fn [_gesture _n x y _]
                        (button! area warp-id code true (double x) (double y)))
                      [:pointer :int :double :double :pointer] :void :collect-safe)
            released (ffi/foreign-callable
                       (fn [_gesture _n x y _]
                         (button! area warp-id code false (double x) (double y)))
                       [:pointer :int :double :double :pointer] :void :collect-safe)]
        (w/retain-callable! pressed)
        (w/retain-callable! released)
        (g/g-signal-connect-data g "pressed" pressed ffi/null ffi/null g/CONNECT-DEFAULT)
        (g/g-signal-connect-data g "released" released ffi/null ffi/null g/CONNECT-DEFAULT)))))

(defn tick!
  "Poll warp-id's PPM; when it changes, decode it and queue a re-render. Runs
  on the GTK frame clock — cheap until the file changes."
  [area warp-id]
  (let [st (get @states area)]
    (when st
      (when-let [path (get-in @loom/warp [warp-id :display :display-path])]
        (let [sig (frame-signature path)]
          (when (and sig (not= sig @(:sig st)))
            (reset! (:sig st) sig)
            (when-let [frame (read-frame path)]
              (reset! (:frame st) frame)
              (swap! (:gen st) inc)
              (gtk/queue-render area))))))))

(defn fit-viewport
  "Largest centered viewport that holds a fw x fh frame at its native aspect
  inside an aw x ah widget allocation. Returns [x y vw vh]; pillarboxes when
  the window is wider than the frame, letterboxes when taller. nil when any
  dimension is non-positive. Ported from jolt-libretro's GL window sink."
  [fw fh aw ah]
  (when (and (pos? fw) (pos? fh) (pos? aw) (pos? ah))
    (let [ar (/ (double fw) (double fh))
          win-ar (/ (double aw) (double ah))]
      (if (>= win-ar ar)
        (let [vh ah
              vw (max 1 (Math/round (* ah ar)))]
          [(quot (- aw vw) 2) 0 vw vh])
        (let [vw aw
              vh (max 1 (Math/round (/ aw ar)))]
          [0 (quot (- ah vh) 2) vw vh])))))

;; ---- mouse (a relative mouse) ----------------------------------------------
;; The guest pointer is a relative mouse (see jolt.libkrun.input/mouse-device):
;; GTK button press/release maps to BTN_LEFT/BTN_MIDDLE/BTN_RIGHT, and pointer
;; motion to REL_X/REL_Y deltas (tracked per GL area in states), forwarded
;; through the loom to the VM's .mouse file.
(def ^:private ev-key 1)
(def ^:private ev-abs 3)
(def ^:private ev-syn 0)
(def ^:private syn-report 0)
(def ^:private btn-left 0x110)
(def ^:private btn-right 0x111)
(def ^:private btn-middle 0x112)
(def ^:private abs-x 0)
(def ^:private abs-y 1)

(defn- frame-size [warp-id]
  (when-let [d (get-in @loom/warp [warp-id :display])]
    [(:width d) (:height d)]))

(defn unmap-pointer
  "Map a widget-relative pointer (wx,wy) to frame coordinates for a fw x fh
  frame letterboxed into an aw x ah widget (the inverse of fit-viewport).
  Clamped to the frame; nil when the pointer is outside the letterboxed
  viewport (the black bars are not part of the guest screen)."
  [fw fh aw ah wx wy]
  (when-let [[vx vy vw vh] (fit-viewport fw fh aw ah)]
    (when (and (<= vx wx (+ vx vw)) (<= vy wy (+ vy vh)))
      (let [fx (Math/round (* (/ (- wx vx) (double vw)) (double fw)))
            fy (Math/round (* (/ (- wy vy) (double vh)) (double fh)))]
        [(max 0 (min (dec fw) (long fx)))
         (max 0 (min (dec fh) (long fy)))]))))

(defn- emit-mouse! [warp-id type code value]
  (loom/send-mouse-event! warp-id {:type type :code code :value value}))

(defn button!
  "Forward a mouse button press (pressed? -> value 1) or release (value 0) as
  EV_KEY for `code` (BTN_LEFT/BTN_MIDDLE/BTN_RIGHT) + SYN_REPORT."
  [_area warp-id code pressed? _x _y]
  (emit-mouse! warp-id ev-key code (if pressed? 1 0))
  (emit-mouse! warp-id ev-syn syn-report 0))

(defn motion!
  "GTK pointer motion -> ABS_X/ABS_Y + SYN (absolute position). Maps the
  widget-relative pointer to frame coords via unmap-pointer, so the guest's
  absolute-mouse cursor sits exactly under the host pointer — no drift, no
  capture."
  [area warp-id x y]
  (when-let [[fw fh] (frame-size warp-id)]
    (when-let [[fx fy] (unmap-pointer fw fh
                                     (gtk/widget-width area) (gtk/widget-height area)
                                     x y)]
      (emit-mouse! warp-id ev-abs abs-x fx)
      (emit-mouse! warp-id ev-abs abs-y fy)
      (emit-mouse! warp-id ev-syn syn-report 0))))

(defn render!
  "Upload the latest decoded frame (when new) and draw the textured quad into
  the largest centered viewport that preserves the frame's aspect; the rest of
  the widget stays black (letterbox/pillarbox). Context is current (GtkGLArea
  render)."
  [area]
  (let [st (get @states area)]
    (when st
      (let [w (max (long (gtk/widget-width area)) 1)
            h (max (long (gtk/widget-height area)) 1)
            frame @(:frame st)]
        (gl/gl-viewport 0 0 w h)
        (gl/gl-clear-color 0.0 0.0 0.0 1.0)
        (gl/gl-clear gl/GL-COLOR-BUFFER-BIT)
        (when frame
          (when (not= @(:drawn st) @(:gen st))
            (upload! st frame)
            (reset! (:drawn st) @(:gen st)))
          (let [[x y vw vh] (or (fit-viewport (:width frame) (:height frame) w h)
                                [0 0 w h])]
            (gl/gl-viewport x y vw vh)
            (gl/gl-active-texture gl/GL-TEXTURE0)
            (gl/gl-bind-texture gl/GL-TEXTURE-2D (:tex st))
            (gl/gl-use-program (:prog st))
            (gl/gl-bind-vertex-array (:vao st))
            (gl/gl-draw-arrays gl/GL-TRIANGLE-STRIP 0 4)
            (gl/gl-bind-vertex-array 0)))))))

(defn canvas-handlers
  "The :gl-area props for ONE warp's display window: the GL version plus the
  realize/render/tick/motion/button handlers, each capturing warp-id so this
  canvas reads that thread's frame and routes input to it, independent of the
  bench's loom/focus selection."
  [warp-id]
  {:version [3 2]
   :depth-buffer false
   :on-realize (fn [area] (realize! area) (ensure-keyboard! area warp-id) (ensure-mouse! area warp-id))
   :on-render  (fn [area] (render! area))
   ;; resize: re-fit the letterbox/pillarbox to the new allocation. render!
   ;; re-derives the viewport from the widget size every frame, so all this
   ;; handler must do is force a render when the window is resized.
   :on-resize  (fn [area _w _h] (gtk/queue-render area))
   :on-tick    (fn [area] (tick! area warp-id))
   :on-motion  (fn [area x y] (motion! area warp-id x y))})
