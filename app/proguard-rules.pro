# DustSpeak release rules. The notification listener service and boot
# receiver are referenced from the manifest, so R8 keeps them.
-keep class com.dustan.speak.SpeakService { *; }
-keep class com.dustan.speak.BootReceiver { *; }
-keep class com.dustan.speak.ToggleMasterReceiver { *; }
