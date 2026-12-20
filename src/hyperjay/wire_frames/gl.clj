(ns hyperjay.wire-frames.gl
  "A jolt/ffi cui_renderer_iface over host GL, with a software fallback.
  glimmer-cui ships no built-in renderer in this build, so the iface is ours:
  texture_create/update/destroy as foreign-callables over a handle map, the
  struct built in an arena. No C file. Also hosts the guest-frame texture
  cache and a cui_image_opts builder for the imperative gl-area draw."
  (:require [jolt.ffi :as ffi]))

(def ^:private gl-texture-2d 0x0DE1)
(def ^:private gl-rgba 0x1908)
(def ^:private gl-unsigned-byte 0x1401)

(def gl
  (try (ffi/load-library {:linux "libGL.so.1" :darwin "libGL.dylib" :windows "opengl32.dll"})
       (catch Exception _ nil)))

(when gl
  (ffi/defcfn gl-gen-textures "glGenTextures" [:int :pointer] :void)
  (ffi/defcfn gl-bind-texture "glBindTexture" [:int :int] :void)
  (ffi/defcfn gl-tex-image-2d "glTexImage2D" [:int :int :int :int :int :int :int :int :pointer] :void)
  (ffi/defcfn gl-tex-sub-image-2d "glTexSubImage2D" [:int :int :int :int :int :int :int :int :int :pointer] :void)
  (ffi/defcfn gl-delete-textures "glDeleteTextures" [:int :pointer] :void))

(def handles (atom {}))          ; texture id -> {:w h}
(def ^:private next-id (atom 1))
(def tex-id (atom nil))          ; the guest-frame texture handle

(defn gl? [] (some? gl))

(defn available? [] (gl?))

(defn texture-create [_user w h _fmt pixels]
  (let [id @next-id]
    (swap! next-id inc)
    (when (gl?)
      (let [cell (ffi/alloc 4)]
        (gl-gen-textures 1 cell)
        (gl-bind-texture gl-texture-2d id)
        (gl-tex-image-2d gl-texture-2d 0 0 w h 0 gl-rgba gl-unsigned-byte (or pixels ffi/null))))
    (swap! handles assoc id {:w w :h h})
    id))

(defn texture-update [_user tex _x _y w h pixels _stride]
  (when (gl?)
    (gl-tex-sub-image-2d gl-texture-2d 0 0 0 w h 0 gl-rgba gl-unsigned-byte (or pixels ffi/null)))
  (swap! handles assoc tex {:w w :h h})
  tex)

(defn texture-destroy [_user tex]
  (when (gl?)
    (let [cell (ffi/alloc 4)]
      (ffi/write cell :int tex)
      (gl-delete-textures 1 cell)))
  (swap! handles dissoc tex)
  nil)

(defn renderer-iface
  "Build a cui_renderer_iface struct pointer in the global arena. The three
  function pointers are foreign-callables over the fns above."
  []
  (let [a (ffi/global-arena)
        layout (ffi/layout [:struct [[:user :pointer] [:create :pointer]
                                     [:update :pointer] [:destroy :pointer]]])
        p (ffi/alloc a (ffi/layout-size layout))
        mk (fn [f] (ffi/foreign-callable f [:pointer :int :int :int :pointer] :pointer))]
    (ffi/write-field p layout :user 0)
    (ffi/write-field p layout :create (mk texture-create))
    (ffi/write-field p layout :update (mk texture-update))
    (ffi/write-field p layout :destroy (mk texture-destroy))
    p))

(defn ensure-tex
  "The guest-frame texture handle, created once. w/h seed the first upload."
  [w h]
  (or @tex-id (reset! tex-id (texture-create nil w h 4 nil))))

(defn- b64 [^bytes b]
  (.encodeToString (java.util.Base64/getEncoder) b))

(defn kitty-blit!
  "Emit the kitty graphics-protocol escape that displays `pixels` (RGBA) as a
  w x h image on the terminal. q=2 suppresses the ack so a non-kitty terminal
  just sees the escape as noise."
  [w h pixels & [stream]]
  (let [s (or stream *out*)
        data (b64 pixels)
        esc (char 27)]
    (binding [*out* s]
      (print (str esc "_Gf=80;r=" w ";c=" h ";a=T;q=2;" data esc "\\"))
      (.flush s))))

(defn ansi-blit!
  "Fallback when the terminal has no graphics protocol: two-half-block rows so
  a w x h frame reads as a solid block of the dominant colour."
  [w h & [stream]]
  (let [s (or stream *out*)]
    (binding [*out* s]
      (dotimes [j h]
        (print (str (char 27) "[48;2;0;255;0m  " (char 27) "[0m"))
        (when (zero? (mod j 2)) (print "\n")))
      (.flush s))))

(defn blit-frame!
  "Blit a guest frame to a terminal: kitty graphics when `kitty?`, else the
  ANSI block fallback. `pixels` is RGBA; w/h the frame size."
  [w h pixels & {:keys [kitty? stream]}]
  (if kitty?
    (kitty-blit! w h pixels stream)
    (ansi-blit! w h stream)))

(defn test-pattern
  "An RGBA byte array of vertical color bars, for smokes and first upload."
  [w h]
  (let [bars [[255 0 0] [0 255 0] [0 0 255] [255 255 0] [255 0 255] [0 255 255]]
        n (* w h 4)
        px (ffi/alloc n)]
    (dotimes [i w]
      (let [c (nth bars (mod i (count bars)))]
        (dotimes [j h]
          (let [o (+ (* j w) i)]
            (ffi/write px :uint8 (nth c 0) (* 4 o))
            (ffi/write px :uint8 (nth c 1) (+ 1 (* 4 o)))
            (ffi/write px :uint8 (nth c 2) (+ 2 (* 4 o)))
            (ffi/write px :uint8 255 (+ 3 (* 4 o)))))))
    px))

(defn image-opts
  "A cui_image_opts struct pointer {width height} in pixels, for cui_image_ex."
  [w h]
  (let [a (ffi/global-arena)
        size (ffi/layout [:struct [[:kind :int] [:value :float]]])
        layout (ffi/layout [:struct [[:_ :int] [:width :pointer]
                                     [:height :pointer]
                                     [:radius :float] [:tint :int]]])
        p (ffi/alloc a (ffi/layout-size layout))]
    (ffi/write-field p layout :width (ffi/alloc a (ffi/layout-size size)))
    (ffi/write-field p layout :height (ffi/alloc a (ffi/layout-size size)))
    (let [wp (ffi/read-field p layout :width) hp (ffi/read-field p layout :height)]
      (ffi/write-field wp size :kind 1) (ffi/write-field wp size :value (float w))
      (ffi/write-field hp size :kind 1) (ffi/write-field hp size :value (float h)))
    p))
