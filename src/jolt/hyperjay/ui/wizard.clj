;; jolt.hyperjay.ui.wizard — rebuilt on kit controls; no plain pills.
(ns jolt.hyperjay.ui.wizard
  (:require [jolt.hyperjay.ui.components.layout :as lay]
            [jolt.hyperjay.ui.components.controls :as ctl]
            [jolt.hyperjay.ui.components.feedback :as fb]
            [jolt.hyperjay.ui.components.data :as data]))

(declare valid?)

(def steps [:name :image :profile :resources :storage :sharing :review])

(def os-cards
  [{:id :windows :icon "win" :desc "NT kernel, WSL interop"}
   {:id :linux   :icon "lin" :desc "Linux 6.x, virtio-fs"}
   {:id :macos   :icon "mac" :desc "Apple virtualization"}])

(def profile-catalog
  [{:id :dev    :label "Developer" :desc "2 vCPU, 4G, shared dir"}
   {:id :server :label "Server"    :desc "4 vCPU, 8G, headless"}
   {:id :gaming :label "Gaming"    :desc "GPU passthrough"}])

(defn step-1 [draft]
  [:vbox {:gap 8}
   (ctl/text-field (:name draft) [:set-name] "VM name")
   (ctl/segmented (:mode draft) [:native :emulate] [:set-mode])
   (ctl/radio-cards (:os draft) os-cards [:set-os])])

(defn step-2 [draft]
  [:vbox {:gap 8}
   (ctl/combobox (:image draft) (:image-options draft) [:set-image]
                 :loading (:image-loading draft) :error (:image-error draft))])

(defn step-3 [draft]
  [:vbox {:gap 8}
   (ctl/radio-cards (:profile draft) profile-catalog [:set-profile])])

(defn step-4 [draft]
  [:vbox {:gap 8}
   (ctl/number-field (:vcpu draft) [:set-vcpu] 1 64)
   (ctl/number-field (:ram-mb draft) [:set-ram] 512 65536)
   (ctl/combobox (:display-protocol draft) [:virtio-gpu :vnc] [:set-display])])

(defn step-5 [draft]
  [:vbox {:gap 8}
   [:row {:gap 8} (ctl/switch (:custom-disk draft) [:set-custom-disk])
    [:label {:label "Custom disk size/format"}]]
   (fb/dropzone-here (:existing-disk draft))])

(defn step-6 [draft]
  [:vbox {:gap 8}
   (data/reorderable-here (:shares draft))
   (fb/filepicker-here)])

(defn step-7 [draft]
  [:vbox {:gap 8}
   (data/property-inspector {:name (:name draft) :os (:os draft)
                             :profile (:profile draft) :vcpu (:vcpu draft)})
   (ctl/confirm-button "Create" (valid? draft) [:create])])

(defn valid? [draft]
  (and (seq (:name draft)) (:os draft) (:image draft) (:profile draft)))

(defn render [draft step]
  [:vbox {:gap 8}
   (lay/stepper steps step)
   ((case step
      :name step-1 :image step-2 :profile step-3
      :resources step-4 :storage step-5 :sharing step-6 :review step-7) draft)
   [:row {:gap 8}
    (ctl/button "Back" [:back] :sensitive (not= step :name))
    (ctl/button "Next" [:next] :sensitive (valid? draft))]])
