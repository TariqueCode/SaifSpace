# SaifSpace host rules. Engine consumer rules come from :Bcore.
-keep class bd.info.saif.space.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod
-dontwarn top.niunaijun.blackbox.**
-keep class black.** { *; }
-keep class top.niunaijun.** { *; }
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-keep class top.niunaijun.blackbox.fake.delegate.ServiceConnectionDelegate { *; }
-keep class top.niunaijun.blackbox.fake.delegate.ServiceConnectionDelegate { *; }
