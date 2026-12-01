;; Small GTK4 extensions glimmer-gtk doesn't ship, needed by the bench:
;;
;;   :selectable-label  a text label whose text can be mouse-selected and
;;                      copied with Ctrl+C (gtk_label_set_selectable)
;;   copy!              write a string to the default display's clipboard
;;
;; Both bind straight into libgtk-4 with jolt.ffi and register through
;; glimmer-gtk.widget's public extension points, so hyperjay never has to fork
;; glimmer-gtk.
;;
;; GTK4 docs for the bits bound here, if you want to poke at them:
;;   gtk_label_set_selectable  https://docs.gtk.org/gtk4/method.Label.set_selectable.html
;;   gdk_clipboard_set_text    https://docs.gtk.org/gdk4/method.Clipboard.set_text.html
(ns jolt.hyperjay.gtkx
  (:require [glimmer-gtk.widget :as w]
            [glimmer-gtk.ffi :as g]
            [glimmer.core :as ui]
            [jolt.ffi :as ffi]))

;; --- selectable label --------------------------------------------------------
(ffi/defcfn gtk-label-set-selectable "gtk_label_set_selectable" [:pointer :int] :void)

(defn- selectable-label-spec []
  {:ctor (fn [p] (g/gtk-label-new (or (:label p) (:text p) "")))
   :apply (fn [widget p]
            (gtk-label-set-selectable widget 1)
            (when (contains? p :label)  (g/gtk-label-set-label widget (:label p)))
            (when (contains? p :text)   (g/gtk-label-set-text widget (:text p)))
            (when (contains? p :xalign) (g/gtk-label-set-xalign widget (:xalign p)))
            (when (contains? p :wrap)   (g/gtk-label-set-wrap widget (if (:wrap p) 1 0))))
   :container :none})

(w/register-widget! :selectable-label (selectable-label-spec))

;; --- primary (suggested-action) button --------------------------------------
;; GTK4's "suggested action" is the visually-primary button. glimmer-gtk's
;; :button is a plain button; :primary-button adds the suggested-action CSS
;; class so the terminal action (Weave, Save) reads as primary. :on-click wires
;; through the generic signals table exactly like :button; :sensitive disables it.
(ffi/defcfn gtk-widget-add-css-class "gtk_widget_add_css_class" [:pointer :string] :void)

(defn- primary-button-spec []
  {:ctor    (fn [p] (if (:label p) (g/gtk-button-new-with-label (:label p)) (g/gtk-button-new)))
   :apply   (fn [w p]
              (gtk-widget-add-css-class w "suggested-action")
              (when (contains? p :label)     (g/gtk-button-set-label w (:label p)))
              (when (:tooltip p)             (g/gtk-widget-set-tooltip-text w (:tooltip p)))
              (when (contains? p :sensitive) (g/gtk-widget-set-sensitive w (if (:sensitive p) 1 0))))
   :container :none})

(w/register-widget! :primary-button (primary-button-spec))

;; --- a11y silence ------------------------------------------------------------
(ffi/defcfn g-setenv "g_setenv" [:string :string :int] :int)

(defn silence-a11y!
  "Turn off the accessibility bus before GTK initialises; on hosts without an
  AT-SPI/a11y bus this silences the Gtk-WARNING/dbind-WARNING noise."
  []
  (g-setenv "GTK_A11Y" "none" 1)
  (g-setenv "NO_AT_BRIDGE" "1" 1))

;; --- clipboard ---------------------------------------------------------------
(ffi/defcfn gdk-display-get-default   "gdk_display_get_default"   [] :pointer)
(ffi/defcfn gdk-display-get-clipboard "gdk_display_get_clipboard" [:pointer] :pointer)
(ffi/defcfn gdk-clipboard-set-text    "gdk_clipboard_set_text"    [:pointer :string] :void)

(defn copy!
  "Put s on the default display's clipboard. Call from the GTK main loop (a
  signal handler) — that is where a default display exists."
  [s]
  (when (and s (seq (str s)))
    (let [d (gdk-display-get-default)]
      (when-not (ffi/null? d)
        (let [cb (gdk-display-get-clipboard d)]
          (when-not (ffi/null? cb)
            (gdk-clipboard-set-text cb (str s))))))))

;; --- modal windows -----------------------------------------------------------
;; The bench opens its guided-creation wizard as a real GtkWindow modal to (and
;; transient for) the application's active window, instead of a sidebar-embedded
;; pane. Window modality is two GTK4 calls glimmer-gtk does not ship —
;; gtk_window_set_modal + gtk_window_set_transient_for — so they are bound here,
;; exactly like the :selectable-label widget above. modal-open! mounts a hiccup
;; tree into the new window through glimmer's public mount, so the dialog stays
;; reactive (re-renders marshal onto the GTK loop like any other mounted tree).
;;
;; The parent comes from `active-window` (the GApplication's active GtkWindow),
;; NOT from a value-bearing :on-click signal. glimmer-gtk's register-signal!
;; keys a handler's value-fn by the GTK signal NAME, so registering a second
;; event on "clicked" would make every plain :on-click handler receive an
;; argument (a value-fn meant for one event leaks to all that share the signal) —
;; the arity crash this avoids.
(ffi/defcfn gtk-window-set-modal "gtk_window_set_modal" [:pointer :int] :void)
(ffi/defcfn gtk-window-set-transient-for "gtk_window_set_transient_for" [:pointer :pointer] :void)
(ffi/defcfn gtk-window-destroy "gtk_window_destroy" [:pointer] :void)
(ffi/defcfn g-application-get-default "g_application_get_default" [] :pointer)
(ffi/defcfn gtk-application-get-active-window "gtk_application_get_active_window" [:pointer] :pointer)

(defn active-window
  "The application's currently active GtkWindow (the one a clicked button lives
  in), or nil when there is none. Used as a modal's transient parent so the
  dialog stacks above the window that opened it."
  []
  (let [app (g-application-get-default)]
    (when-not (ffi/null? app)
      (let [win (gtk-application-get-active-window app)]
        (when-not (ffi/null? win) win)))))

(defn modal-open!
  "Open a modal GtkWindow showing `hiccup` (a component invocation [f] or a native
  element), transient for `parent` (a GtkWindow*). Returns {:window w :root inst}
  for modal-close!. title/width/height shape the dialog; a nil parent leaves it
  modal to the whole application."
  [{:keys [parent title width height hiccup]}]
  (let [win (g/g-object-ref-sink (g/gtk-window-new))]
    (g/gtk-window-set-title win (or title "dialog"))
    (when (or width height)
      (g/gtk-window-set-default-size win (or width -1) (or height -1)))
    (gtk-window-set-modal win 1)
    (when (and parent (not (ffi/null? parent)))
      (gtk-window-set-transient-for win parent))
    (let [root (ui/mount win :window hiccup)]
      (g/gtk-window-present win)
      {:window win :root root})))

(defn modal-close!
  "Close a modal opened by modal-open!: unmount the tree (detaching its reactive
  subscriptions and clearing the window child), then destroy the window."
  [{:keys [window root]}]
  (when root
    (try (ui/unmount! root window :window)
         (catch Throwable _ nil)))
  (gtk-window-destroy window))
